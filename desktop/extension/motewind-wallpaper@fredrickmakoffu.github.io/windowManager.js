import GLib from 'gi://GLib';
import Meta from 'gi://Meta';

import * as Main from 'resource:///org/gnome/shell/ui/main.js';

import {APP_ID, WINDOW_TITLE} from './constants.js';

// Delay before verifying that a keep-minimized window actually got hidden (ms).
const MINIMIZE_RESYNC_DELAY_MS = 250;

class ManagedWindow {
    constructor(manager, window) {
        this._manager = manager;
        this._window = window;
        this._signals = [];
        this._disposed = false;
        this._resyncTimeoutId = 0;
        this._moving = false;

        // The renderer window is only a source for a Clutter.Clone in the
        // background. Keep it minimized and out of the way at all times.
        this._connect('shown', () => {
            if (!this._disposed) {
                this._window.minimize();
                this._scheduleMinimizeResync();
            }
        });

        this._connect('raised', () => {
            if (!this._disposed)
                this._keepAtBottom();
        });

        this._connect('notify::above', () => {
            if (!this._disposed && this._window.above)
                this._window.unmake_above();
        });

        this._connect('notify::minimized', () => {
            if (!this._disposed && !this._window.minimized)
                this._window.minimize();
        });

        this._connect('notify::fullscreen', () => {
            if (!this._disposed && this._window.fullscreen)
                this._window.unfullscreen();
        });

        this._connect('position-changed', () => {
            if (!this._disposed)
                this._enforcePosition();
        });

        this._apply();
    }

    _connect(signal, callback) {
        const id = this._window.connect(signal, callback);
        this._signals.push(id);
    }

    // After wake from suspend a window can stay visible even though Mutter
    // already considers it minimized. Minimize() alone then does nothing, so
    // unminimize and minimize again shortly after if it is still mapped.
    _scheduleMinimizeResync() {
        if (this._resyncTimeoutId || this._disposed)
            return;

        this._resyncTimeoutId = GLib.timeout_add(
            GLib.PRIORITY_DEFAULT,
            MINIMIZE_RESYNC_DELAY_MS,
            () => {
                this._resyncTimeoutId = 0;
                if (this._disposed)
                    return GLib.SOURCE_REMOVE;

                const actor = this._window.get_compositor_private();
                if (this._window.minimized && actor?.visible) {
                    this._window.unminimize();
                    this._window.minimize();
                }
                return GLib.SOURCE_REMOVE;
            }
        );
    }

    _keepAtBottom() {
        if (this._window.above)
            this._window.unmake_above();
        this._window.lower();
    }

    _enforcePosition() {
        if (this._moving)
            return;

        const monitor = Main.layoutManager.primaryMonitor;
        if (!monitor)
            return;

        const rect = this._window.get_frame_rect();
        if (rect.x === monitor.x && rect.y === monitor.y)
            return;

        this._moving = true;
        this._window.move_frame(true, monitor.x, monitor.y);
        GLib.idle_add(GLib.PRIORITY_DEFAULT, () => {
            this._moving = false;
            return GLib.SOURCE_REMOVE;
        });
    }

    _apply() {
        this._keepAtBottom();
        this._enforcePosition();
        this._window.minimize();
        this._scheduleMinimizeResync();
    }

    disconnect() {
        if (this._disposed)
            return;

        this._disposed = true;
        if (this._resyncTimeoutId) {
            GLib.source_remove(this._resyncTimeoutId);
            this._resyncTimeoutId = 0;
        }

        for (const id of this._signals) {
            try {
                this._window.disconnect(id);
            } catch {
                // Window is already gone.
            }
        }
        this._signals = [];
    }
}

/**
 * Finds the Motewind wallpaper window and holds it minimized, at the bottom
 * and positioned on the primary monitor. The background clone supplies the
 * visible pixels; the real window is only the live texture source.
 */
export class WindowManager {
    constructor() {
        this._renderer = null;
        this._rendererWindows = new Set();
        this._unmanagedIds = new Map();
        this._managed = new Map();
        this._mapId = 0;
        this._createId = 0;
        this._onRendererMapped = null;
    }

    setRenderer(renderer) {
        this._renderer = renderer;
    }

    setRendererMappedCallback(callback) {
        this._onRendererMapped = callback;
    }

    enable() {
        this._mapId = global.window_manager.connect_after(
            'map',
            (_wm, actor) => {
                const window = actor.get_meta_window();
                if (window && this.isRendererWindow(window)) {
                    this._manage(window);
                    this._onRendererMapped?.();
                }
            }
        );

        this._createId = global.display.connect(
            'window-created',
            (_display, window) => {
                if (this.isRendererWindow(window))
                    this._rememberWindow(window);
            }
        );
    }

    disable() {
        if (this._mapId) {
            global.window_manager.disconnect(this._mapId);
            this._mapId = 0;
        }
        if (this._createId) {
            global.display.disconnect(this._createId);
            this._createId = 0;
        }

        for (const window of [...this._managed.keys()])
            this._release(window);

        for (const window of [...this._rendererWindows]) {
            const id = this._unmanagedIds.get(window);
            if (id) {
                try {
                    window.disconnect(id);
                } catch {
                    // Window is already gone.
                }
            }
            this._unmanagedIds.delete(window);
        }

        this._rendererWindows.clear();
        this._managed.clear();
        this._renderer = null;
        this._onRendererMapped = null;
    }

    _matches(window) {
        if (!window || window.is_override_redirect?.())
            return false;
        if (window.title !== WINDOW_TITLE)
            return false;

        try {
            if (this._renderer?.ownsWindow(window))
                return true;
        } catch {
            // Fall through to client metadata matching.
        }

        try {
            if (window.get_gtk_application_id?.() === APP_ID)
                return true;
        } catch {
            // Not a GTK window or no application id on this compositor.
        }

        const wmClass = window.get_wm_class?.()?.toLowerCase();
        return wmClass === 'motewind';
    }

    _rememberWindow(window) {
        if (this._rendererWindows.has(window))
            return;

        this._rendererWindows.add(window);
        const id = window.connect('unmanaged', () => {
            this._unmanagedIds.delete(window);
            this._rendererWindows.delete(window);
            this._release(window);
        });
        this._unmanagedIds.set(window, id);
    }

    isRendererWindow(window) {
        if (!window)
            return false;
        if (this._rendererWindows.has(window))
            return true;
        if (!this._matches(window))
            return false;

        this._rememberWindow(window);
        return true;
    }

    _manage(window) {
        if (this._managed.has(window))
            return;
        this._managed.set(window, new ManagedWindow(this, window));
    }

    _release(window) {
        const managed = this._managed.get(window);
        if (managed) {
            managed.disconnect();
            this._managed.delete(window);
        }
    }
}
