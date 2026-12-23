import GLib from 'gi://GLib';

import * as Main from 'resource:///org/gnome/shell/ui/main.js';

const UPDATE_DEBOUNCE_MS = 80;
const EPSILON = 0.5;

/**
 * Returns true if the union of axis-aligned `rects` covers `area` completely.
 * Rectangles are intersected with `area` first.
 */
function rectsCoverArea(area, rects) {
    const x1 = area.x;
    const y1 = area.y;
    const x2 = area.x + area.width;
    const y2 = area.y + area.height;

    const clipped = [];
    for (const rect of rects) {
        const left = Math.max(x1, rect.x);
        const top = Math.max(y1, rect.y);
        const right = Math.min(x2, rect.x + rect.width);
        const bottom = Math.min(y2, rect.y + rect.height);
        if (right - left > EPSILON && bottom - top > EPSILON)
            clipped.push({left, top, right, bottom});
    }
    if (clipped.length === 0)
        return false;

    const xs = [...new Set(clipped.flatMap(r => [r.left, r.right]))]
        .sort((a, b) => a - b);

    for (let i = 0; i < xs.length - 1; i++) {
        const stripLeft = xs[i];
        const stripRight = xs[i + 1];
        if (stripRight - stripLeft <= EPSILON)
            continue;

        const mid = (stripLeft + stripRight) / 2;
        const intervals = clipped
            .filter(r => r.left <= mid && r.right >= mid)
            .map(r => [r.top, r.bottom])
            .sort((a, b) => a[0] - b[0]);

        if (intervals.length === 0)
            return false;

        let coveredTo = y1;
        for (const [top, bottom] of intervals) {
            if (top > coveredTo + EPSILON)
                return false;
            if (bottom > coveredTo)
                coveredTo = bottom;
            if (coveredTo >= y2 - EPSILON)
                break;
        }
        if (coveredTo < y2 - EPSILON)
            return false;
    }

    return true;
}

/**
 * Decides when the live renderer can stop drawing: when the desktop is fully
 * covered on the primary monitor, or the screen is locked/off. Overview is
 * treated as visible desktop and keeps the dust moving.
 */
export class AutoPause {
    constructor(onPauseChanged, isRendererWindow) {
        this._onPauseChanged = onPauseChanged;
        this._isRendererWindow = isRendererWindow;
        this._paused = false;
        this._updateId = 0;

        this._signals = [];
        this._windowSignals = [];
        this._workspace = null;
        this._workspaceSignals = [];
    }

    _connect(emitter, signal, callback) {
        const id = emitter.connect(signal, callback);
        this._signals.push([emitter, id]);
        return id;
    }

    enable() {
        this._connect(Main.overview, 'showing', () => this._scheduleUpdate());
        this._connect(Main.overview, 'hidden', () => this._scheduleUpdate());
        this._connect(Main.sessionMode, 'updated', () => this._scheduleUpdate());

        if (Main.screenShield) {
            this._connect(Main.screenShield, 'active-changed', () => this._scheduleUpdate());
            this._connect(Main.screenShield, 'locked-changed', () => this._scheduleUpdate());
            this._connect(Main.screenShield, 'wake-up-screen', () => this._scheduleUpdate());
        }

        const workspaceManager = global.workspace_manager;
        this._connect(workspaceManager, 'active-workspace-changed', () => {
            this._trackActiveWorkspace();
            this._scheduleUpdate();
        });
        this._connect(workspaceManager, 'showing-desktop-changed', () => this._scheduleUpdate());
        this._connect(global.display, 'window-entered-monitor', () => this._scheduleUpdate());
        this._connect(global.display, 'window-left-monitor', () => this._scheduleUpdate());
        this._connect(Main.layoutManager, 'monitors-changed', () => this._scheduleUpdate());

        this._trackActiveWorkspace();
        this._update();
    }

    _trackActiveWorkspace() {
        for (const [emitter, id] of this._workspaceSignals) {
            try {
                emitter.disconnect(id);
            } catch {
                // Workspace is gone.
            }
        }
        this._workspaceSignals = [];
        this._disconnectWindowSignals();

        this._workspace = global.workspace_manager.get_active_workspace();

        if (this._workspace) {
            const retrack = () => {
                this._disconnectWindowSignals();
                this._connectActiveWindows();
                this._scheduleUpdate();
            };
            for (const signal of ['window-added', 'window-removed']) {
                const id = this._workspace.connect(signal, retrack);
                this._workspaceSignals.push([this._workspace, id]);
            }
        }

        this._connectActiveWindows();
    }

    _disconnectWindowSignals() {
        for (const [window, id] of this._windowSignals) {
            try {
                window.disconnect(id);
            } catch {
                // Window is gone.
            }
        }
        this._windowSignals = [];
    }

    _connectActiveWindows() {
        if (!this._workspace)
            return;

        for (const window of this._workspace.list_windows()) {
            if (this._isRendererWindow(window))
                continue;

            const changed = () => this._scheduleUpdate();
            const signals = [
                'notify::maximized-horizontally',
                'notify::maximized-vertically',
                'notify::fullscreen',
                'notify::minimized',
                'notify::skip-taskbar',
                'position-changed',
                'size-changed',
                'workspace-changed',
            ];
            for (const signal of signals) {
                try {
                    const id = window.connect(signal, changed);
                    this._windowSignals.push([window, id]);
                } catch {
                    // Signal is unavailable on this shell version.
                }
            }
        }
    }

    _scheduleUpdate() {
        if (this._updateId)
            return;

        this._updateId = GLib.timeout_add(
            GLib.PRIORITY_DEFAULT,
            UPDATE_DEBOUNCE_MS,
            () => {
                this._updateId = 0;
                this._update();
                return GLib.SOURCE_REMOVE;
            }
        );
    }

    _isLockedOrOff() {
        if (Main.screenShield?.active || Main.screenShield?.locked)
            return true;
        return Main.sessionMode?.currentMode === 'unlock-dialog';
    }

    _desktopCovered() {
        const layoutManager = Main.layoutManager;
        const monitorIndex = layoutManager.primaryIndex;
        const workArea = layoutManager.getWorkAreaForMonitor(monitorIndex);
        if (!workArea || !this._workspace)
            return false;

        const rects = [];
        for (const window of this._workspace.list_windows()) {
            if (this._isRendererWindow(window))
                continue;
            if (window.skip_taskbar)
                continue;
            if (window.minimized)
                continue;
            if (!window.showing_on_its_workspace())
                continue;

            // Fully transparent/faded compositor windows do not hide the
            // desktop. Client-side alpha (e.g. a transparent terminal) is
            // not exposed by Mutter; that remains a documented limitation.
            const actor = window.get_compositor_private();
            if (actor && actor.opacity < 255)
                continue;

            rects.push(window.get_frame_rect());
        }

        return rectsCoverArea(workArea, rects);
    }

    _update() {
        let paused;
        if (this._isLockedOrOff()) {
            paused = true;
        } else if (Main.overview?.visible) {
            paused = false;
        } else {
            paused = this._desktopCovered();
        }

        if (paused === this._paused)
            return;

        this._paused = paused;
        this._onPauseChanged(paused);
    }

    get paused() {
        return this._paused;
    }

    disable() {
        if (this._updateId) {
            GLib.source_remove(this._updateId);
            this._updateId = 0;
        }

        for (const [emitter, id] of this._signals) {
            try {
                emitter.disconnect(id);
            } catch {
                // Emitter is gone.
            }
        }
        this._signals = [];

        for (const [emitter, id] of this._workspaceSignals) {
            try {
                emitter.disconnect(id);
            } catch {
                // Workspace is gone.
            }
        }
        this._workspaceSignals = [];
        this._disconnectWindowSignals();
        this._workspace = null;
    }
}
