import Gio from 'gi://Gio';
import GLib from 'gi://GLib';
import Meta from 'gi://Meta';

import {
    CONTROL_BUS_NAME,
    CONTROL_INTERFACE,
    CONTROL_OBJECT_PATH,
} from './constants.js';

const CONTROL_XML = `<node>
  <interface name="${CONTROL_INTERFACE}">
    <method name="SetPaused">
      <arg name="paused" type="b" direction="in"/>
    </method>
  </interface>
</node>`;

/**
 * The renderer subprocess. Spawning through Meta.WaylandClient lets us
 * reliably tell which windows belong to it, even on Wayland where client
 * PIDs are not always exposed the way they are on X11.
 */
export class RendererProcess {
    constructor(argv, onExit) {
        this._onExit = onExit;
        this._exited = false;
        this._exitStatus = null;
        this._killTimeoutId = 0;
        this._stdout = null;
        this._waylandClient = null;
        this._subprocess = null;

        const flags = Gio.SubprocessFlags.STDOUT_PIPE | Gio.SubprocessFlags.STDERR_MERGE;
        const launcher = new Gio.SubprocessLauncher({flags});
        try {
            this._waylandClient = Meta.WaylandClient.new_subprocess(global.context, launcher, argv);
            this._subprocess = this._waylandClient.get_subprocess();
        } finally {
            if (typeof launcher.close === 'function')
                launcher.close();
        }

        if (!this._subprocess)
            throw new Error('Motewind renderer did not start');

        const stdout = this._subprocess.get_stdout_pipe();
        if (stdout) {
            this._stdout = Gio.DataInputStream.new(stdout);
            this._readOutput();
        }

        this._subprocess.wait_async(null, (subprocess, res) => {
            try {
                subprocess.wait_finish(res);
            } catch (e) {
                console.debug(`Motewind Wallpaper: renderer wait failed: ${e.message}`);
            }

            if (this._killTimeoutId) {
                GLib.source_remove(this._killTimeoutId);
                this._killTimeoutId = 0;
            }

            try {
                if (subprocess.get_if_exited())
                    this._exitStatus = subprocess.get_exit_status();
                else if (subprocess.get_if_signaled())
                    this._exitStatus = -subprocess.get_term_sig();
            } catch {
                // Process status is only informative; the exit callback still runs.
            }

            this._exited = true;
            this._stdout = null;
            this._onExit?.(this._exitStatus);
        });
    }

    _readOutput() {
        if (!this._stdout)
            return;

        this._stdout.read_line_async(GLib.PRIORITY_DEFAULT, null, (stream, res) => {
            let line = null;
            let length = 0;
            try {
                [line, length] = stream.read_line_finish_utf8(res);
            } catch (e) {
                if (!e.matches?.(Gio.IOErrorEnum, Gio.IOErrorEnum.CANCELLED))
                    console.debug(`Motewind Wallpaper: renderer log read failed: ${e.message}`);
                return;
            }

            if (!length || line === null)
                return;

            console.debug(`[motewind] ${line}`);
            this._readOutput();
        });
    }

    ownsWindow(window) {
        if (!this._waylandClient || this._exited)
            return false;

        try {
            return this._waylandClient.owns_window(window);
        } catch {
            return false;
        }
    }

    get running() {
        return !this._exited;
    }

    kill() {
        if (!this._subprocess || this._exited)
            return;

        try {
            this._subprocess.send_signal(15);
        } catch {
            return;
        }

        // A hung WebKit process should not outlive the extension.
        if (!this._killTimeoutId) {
            this._killTimeoutId = GLib.timeout_add(GLib.PRIORITY_DEFAULT, 2000, () => {
                this._killTimeoutId = 0;
                if (this._exited)
                    return GLib.SOURCE_REMOVE;

                try {
                    this._subprocess?.force_exit();
                } catch {
                    // Already gone.
                }
                return GLib.SOURCE_REMOVE;
            });
        }
    }
}

/**
 * Sends pause/resume requests to the running Motewind renderer over D-Bus.
 * Calls made before the renderer owns its bus name are replayed when it
 * appears, and again whenever the renderer is restarted.
 */
export class RendererControl {
    constructor() {
        this._paused = false;
        this._proxy = null;
        this._pendingProxy = null;
        this._ownerChangedId = 0;
        this._destroyed = false;

        const Proxy = Gio.DBusProxy.makeProxyWrapper(CONTROL_XML);
        try {
            // Create asynchronously so a slow or missing renderer can never
            // block the shell's main thread during enable().
            this._pendingProxy = new Proxy(
                Gio.DBus.session,
                CONTROL_BUS_NAME,
                CONTROL_OBJECT_PATH,
                (proxy, error) => {
                    this._pendingProxy = null;
                    if (this._destroyed)
                        return;
                    if (error) {
                        console.debug(`Motewind Wallpaper: control proxy unavailable: ${error.message}`);
                        return;
                    }

                    this._proxy = proxy;
                    this._ownerChangedId = proxy.connect(
                        'notify::g-name-owner',
                        () => this._onOwnerChanged()
                    );
                    this._onOwnerChanged();
                }
            );
        } catch (e) {
            this._pendingProxy = null;
            console.debug(`Motewind Wallpaper: control proxy unavailable: ${e.message}`);
        }
    }

    _onOwnerChanged() {
        if (this._proxy?.g_name_owner)
            this._send();
    }

    setPaused(paused) {
        const value = Boolean(paused);
        if (this._paused === value)
            return;

        this._paused = value;
        this._send();
    }

    get paused() {
        return this._paused;
    }

    _send() {
        if (!this._proxy?.g_name_owner)
            return;

        this._proxy.SetPausedAsync(this._paused).catch(e => {
            console.debug(`Motewind Wallpaper: SetPaused failed: ${e.message}`);
        });
    }

    destroy() {
        this._destroyed = true;
        if (this._proxy && this._ownerChangedId) {
            try {
                this._proxy.disconnect(this._ownerChangedId);
            } catch {
                // Proxy already gone.
            }
        }
        this._ownerChangedId = 0;
        this._proxy = null;
        this._pendingProxy = null;
    }
}
