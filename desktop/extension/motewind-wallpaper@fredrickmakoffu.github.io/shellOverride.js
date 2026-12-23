import GLib from 'gi://GLib';
import Meta from 'gi://Meta';
import Shell from 'gi://Shell';

import {InjectionManager} from 'resource:///org/gnome/shell/extensions/extension.js';
import * as Background from 'resource:///org/gnome/shell/ui/background.js';
import * as Main from 'resource:///org/gnome/shell/ui/main.js';
import * as Workspace from 'resource:///org/gnome/shell/ui/workspace.js';
import * as WorkspaceThumbnail from 'resource:///org/gnome/shell/ui/workspaceThumbnail.js';

import {LiveWallpaper} from './wallpaper.js';

const BACKGROUND_RELOAD_REFRESH_DELAY_MS = 500;

/**
 * Hooks the few GNOME Shell internals that decide what is a background and
 * what is a normal window. Everything is restored by InjectionManager on
 * disable().
 */
export class ShellOverride {
    constructor(windowManager, getPrimaryMonitorIndex) {
        this._windowManager = windowManager;
        this._getPrimaryMonitorIndex = getPrimaryMonitorIndex;
        this._injectionManager = new InjectionManager();
        this._getAllWindowActors = () => global.get_window_actors();
        this._wallpaperActors = new Set();

        windowManager.setRendererMappedCallback(() => this.refreshWallpapers());
    }

    refreshWallpapers() {
        for (const actor of this._wallpaperActors)
            actor.refresh();
    }

    _isRenderer(window) {
        return this._windowManager.isRendererWindow(window);
    }

    _override(prototype, methodName, createOverrideFunc) {
        if (!prototype || typeof prototype[methodName] !== 'function') {
            console.warn(`Motewind Wallpaper: cannot override missing ${methodName}`);
            return;
        }
        this._injectionManager.overrideMethod(prototype, methodName, createOverrideFunc);
    }

    enable() {
        // Capture an unfiltered accessor before we start hiding renderer
        // windows from the rest of the shell.
        this._override(
            Shell.Global.prototype,
            'get_window_actors',
            originalMethod => {
                this._getAllWindowActors = () => originalMethod.call(global);
                const self = this;
                return function () {
                    return originalMethod
                        .call(this)
                        .filter(actor => !self._isRenderer(actor.meta_window));
                };
            }
        );

        // Replace the static desktop background on the primary monitor with
        // a clone of the live renderer window.
        this._override(
            Background.BackgroundManager.prototype,
            '_createBackgroundActor',
            originalMethod => {
                const self = this;
                return function () {
                    const backgroundActor = originalMethod.call(this);
                    try {
                        const monitorIndex = backgroundActor.monitor;
                        if (monitorIndex !== self._getPrimaryMonitorIndex() ||
                            Main.sessionMode?.isGreeter) {
                            return backgroundActor;
                        }

                        const live = new LiveWallpaper(
                            backgroundActor,
                            self._getAllWindowActors,
                            window => self._isRenderer(window)
                        );
                        self._wallpaperActors.add(live);
                        live.connect('destroy', () => self._wallpaperActors.delete(live));
                    } catch (e) {
                        console.error(`Motewind Wallpaper: could not attach background: ${e}`);
                    }
                    return backgroundActor;
                };
            }
        );

        // Hide the renderer window from overview, app switcher and app tracker.
        this._override(
            Workspace.Workspace.prototype,
            '_isOverviewWindow',
            originalMethod => {
                const self = this;
                return function (window) {
                    return self._isRenderer(window)
                        ? false
                        : originalMethod.apply(this, arguments);
                };
            }
        );

        this._override(
            WorkspaceThumbnail.WorkspaceThumbnail.prototype,
            '_isOverviewWindow',
            originalMethod => {
                const self = this;
                return function (window) {
                    const metaWindow = window?.get_meta_window?.() ?? window?.meta_window ?? window;
                    return self._isRenderer(metaWindow)
                        ? false
                        : originalMethod.apply(this, arguments);
                };
            }
        );

        this._override(
            Meta.Display.prototype,
            'get_tab_list',
            originalMethod => {
                const self = this;
                return function (type, workspace) {
                    return originalMethod
                        .call(this, type, workspace)
                        .filter(window => !self._isRenderer(window));
                };
            }
        );

        this._override(
            Shell.WindowTracker.prototype,
            'get_window_app',
            originalMethod => {
                const self = this;
                return function (window) {
                    return self._isRenderer(window)
                        ? null
                        : originalMethod.apply(this, arguments);
                };
            }
        );

        this._override(
            Shell.App.prototype,
            'get_windows',
            originalMethod => {
                const self = this;
                return function () {
                    return originalMethod
                        .call(this)
                        .filter(window => !self._isRenderer(window));
                };
            }
        );

        this._override(
            Shell.App.prototype,
            'get_n_windows',
            () => {
                return function () {
                    return this.get_windows().length;
                };
            }
        );

        this._override(
            Shell.AppSystem.prototype,
            'get_running',
            originalMethod => {
                return function () {
                    return originalMethod
                        .call(this)
                        .filter(app => app.get_n_windows() > 0);
                };
            }
        );

        this.reloadBackgrounds();
    }

    reloadBackgrounds() {
        for (const actor of [...this._wallpaperActors])
            actor.destroy();
        this._wallpaperActors.clear();

        global.compositor.get_laters().add(Meta.LaterType.BEFORE_REDRAW, () => {
            Main.layoutManager._updateBackgrounds();
            if (Main.screenShield?._dialog?._updateBackgrounds != null)
                Main.screenShield._dialog._updateBackgrounds();

            try {
                Main.overview._overview._controls._workspacesDisplay._updateWorkspacesViews();
            } catch {
                // Private overview path changed in this shell version.
            }
            return GLib.SOURCE_REMOVE;
        });

        GLib.timeout_add(
            GLib.PRIORITY_DEFAULT,
            BACKGROUND_RELOAD_REFRESH_DELAY_MS,
            () => {
                global.display.emit('workareas-changed');
                return GLib.SOURCE_REMOVE;
            }
        );
    }

    disable() {
        this._injectionManager.clear();

        for (const actor of [...this._wallpaperActors])
            actor.destroy();
        this._wallpaperActors.clear();

        global.compositor.get_laters().add(Meta.LaterType.BEFORE_REDRAW, () => {
            Main.layoutManager._updateBackgrounds();
            if (Main.screenShield?._dialog?._updateBackgrounds != null)
                Main.screenShield._dialog._updateBackgrounds();

            try {
                Main.overview._overview._controls._workspacesDisplay._updateWorkspacesViews();
            } catch {
                // Private overview path changed in this shell version.
            }
            return GLib.SOURCE_REMOVE;
        });
    }
}
