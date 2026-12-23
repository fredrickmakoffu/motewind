import Clutter from 'gi://Clutter';
import GLib from 'gi://GLib';
import GObject from 'gi://GObject';
import St from 'gi://St';

const FADE_ANIMATION_TIME = 1000;
const RENDERER_POLL_INTERVAL_MS = 200;
// Stop polling after ~15s if no renderer appears; a map event or refresh()
// restarts the search without keeping a timer alive forever.
const MAX_POLL_ATTEMPTS = 75;

/**
 * Lives inside a Meta.BackgroundActor. Once the renderer window exists on
 * this monitor, it mirrors that window with a Clutter.Clone and fades in.
 */
export const LiveWallpaper = GObject.registerClass(
class LiveWallpaper extends St.Widget {
    constructor(backgroundActor, getWindowActors, isRendererWindow) {
        super({
            layout_manager: new Clutter.BinLayout(),
            width: backgroundActor.width,
            height: backgroundActor.height,
            x_expand: true,
            y_expand: true,
            opacity: 0,
        });

        this._monitorIndex = backgroundActor.monitor;
        this._getWindowActors = getWindowActors;
        this._isRendererWindow = isRendererWindow;

        this._wallpaper = null;
        this._source = null;
        this._sourceDestroyId = 0;
        this._pollId = 0;
        this._pollAttempts = 0;
        this._disposed = false;

        // A Meta.BackgroundActor normally only paints its own background
        // content. Giving it a BinLayout lets us stack the clone on top.
        backgroundActor.layout_manager = new Clutter.BinLayout();
        backgroundActor.add_child(this);

        this.connect('destroy', () => this._onDestroy());
        this._applyWallpaper();
    }

    _onDestroy() {
        this._disposed = true;

        if (this._pollId) {
            GLib.source_remove(this._pollId);
            this._pollId = 0;
        }

        if (this._source && this._sourceDestroyId) {
            try {
                this._source.disconnect(this._sourceDestroyId);
            } catch {
                // Source actor is already being destroyed.
            }
        }
        this._source = null;
        this._sourceDestroyId = 0;

        if (this._wallpaper) {
            this._wallpaper.destroy();
            this._wallpaper = null;
        }
    }

    _findRenderer() {
        const actors = this._getWindowActors().filter(actor => {
            const window = actor.meta_window;
            return window &&
                this._isRendererWindow(window) &&
                window.get_monitor() === this._monitorIndex &&
                actor.width > 0 && actor.height > 0;
        });
        return actors[0] ?? null;
    }

    _applyWallpaper() {
        if (this._disposed || this._wallpaper || this._pollId)
            return;

        this._pollAttempts = 0;

        const operation = () => {
            if (this._disposed) {
                this._pollId = 0;
                return GLib.SOURCE_REMOVE;
            }

            const renderer = this._findRenderer();
            if (renderer) {
                this._attach(renderer);
                this._pollId = 0;
                return GLib.SOURCE_REMOVE;
            }

            this._pollAttempts++;
            if (this._pollAttempts >= MAX_POLL_ATTEMPTS) {
                this._pollId = 0;
                return GLib.SOURCE_REMOVE;
            }
            return GLib.SOURCE_CONTINUE;
        };

        if (operation() === GLib.SOURCE_CONTINUE) {
            this._pollId = GLib.timeout_add(
                GLib.PRIORITY_DEFAULT,
                RENDERER_POLL_INTERVAL_MS,
                operation
            );
        }
    }

    // Called when the renderer window is mapped, so a late/delayed renderer
    // is picked up immediately instead of relying on a long-lived timer.
    refresh() {
        if (this._disposed)
            return;

        if (this._pollId) {
            GLib.source_remove(this._pollId);
            this._pollId = 0;
        }
        this._applyWallpaper();
    }

    _attach(renderer) {
        const clone = new Clutter.Clone({source: renderer});
        this._wallpaper = clone;
        this._source = renderer;

        clone.connect('destroy', () => {
            if (this._wallpaper === clone)
                this._wallpaper = null;
        });

        this._sourceDestroyId = renderer.connect('destroy', () => {
            this._source = null;
            this._sourceDestroyId = 0;

            if (this._wallpaper) {
                this._wallpaper.destroy();
                this._wallpaper = null;
            }
            if (!this._disposed)
                this._applyWallpaper();
        });

        this.add_child(clone);
        this.ease({
            opacity: 255,
            duration: FADE_ANIMATION_TIME,
            mode: Clutter.AnimationMode.EASE_OUT_QUAD,
        });
    }
});
