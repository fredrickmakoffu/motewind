import Gio from 'gi://Gio';
import GLib from 'gi://GLib';

import * as Main from 'resource:///org/gnome/shell/ui/main.js';
import {Extension} from 'resource:///org/gnome/shell/extensions/extension.js';

import {AutoPause} from './autoPause.js';
import {RendererControl, RendererProcess} from './renderer.js';
import {ShellOverride} from './shellOverride.js';
import {WindowManager} from './windowManager.js';

const MONITORS_CHANGED_DEBOUNCE_MS = 500;
const RELAUNCH_DELAY_MS = 100;
const RELAUNCH_DELAY_ON_ERROR_MS = 1000;
const MAX_RELAUNCH_DELAY_MS = 10000;
// A clean exit sooner than this is treated as a failure, not a normal quit.
const RENDERER_HEALTHY_UPTIME_MS = 5000;

export default class MotewindWallpaperExtension extends Extension {
    enable() {
        this._enabled = true;
        this._launchTimeoutId = 0;
        this._monitorsChangedTimeoutId = 0;
        this._relaunchDelay = RELAUNCH_DELAY_MS;
        this._rendererStartedAt = 0;
        this._rendererProcess = null;
        this._signals = [];

        this._launcherPath = GLib.build_filenamev([
            GLib.get_home_dir(),
            '.local',
            'bin',
            'motewind',
        ]);

        // Clean up a renderer orphaned by a previous session or crash.
        this._killOrphans();

        this._rendererControl = new RendererControl();
        this._windowManager = new WindowManager();
        this._shellOverride = new ShellOverride(
            this._windowManager,
            () => Main.layoutManager.primaryIndex
        );
        this._autoPause = new AutoPause(
            paused => this._onPauseChanged(paused),
            window => this._windowManager.isRendererWindow(window)
        );

        this._windowManager.enable();
        this._autoPause.enable();
        this._shellOverride.enable();

        const monitorsChangedId = Main.layoutManager.connect(
            'monitors-changed',
            () => this._onMonitorsChanged()
        );
        this._signals.push([Main.layoutManager, monitorsChangedId]);

        this._launchRenderer();
    }

    _onPauseChanged(paused) {
        this._rendererControl?.setPaused(paused);
    }

    _onMonitorsChanged() {
        if (this._monitorsChangedTimeoutId)
            GLib.source_remove(this._monitorsChangedTimeoutId);

        this._monitorsChangedTimeoutId = GLib.timeout_add(
            GLib.PRIORITY_DEFAULT,
            MONITORS_CHANGED_DEBOUNCE_MS,
            () => {
                this._monitorsChangedTimeoutId = 0;
                if (!this._enabled)
                    return GLib.SOURCE_REMOVE;

                // Restart so the page sizes itself to the new primary monitor.
                this._killCurrentProcess();
                return GLib.SOURCE_REMOVE;
            }
        );
    }

    _launchRenderer() {
        if (!this._enabled || this._rendererProcess)
            return;

        if (!GLib.file_test(this._launcherPath, GLib.FileTest.IS_EXECUTABLE)) {
            console.error(`Motewind Wallpaper: ${this._launcherPath} not found; run desktop/install.sh`);
            return;
        }

        let process;
        try {
            process = new RendererProcess(
                [this._launcherPath, '--wallpaper'],
                status => this._onRendererExit(process, status)
            );
        } catch (e) {
            console.error(`Motewind Wallpaper: could not start renderer: ${e.message}`);
            this._backoff();
            this._scheduleRelaunch(this._relaunchDelay);
            return;
        }

        this._rendererProcess = process;
        this._rendererStartedAt = GLib.get_monotonic_time();
        this._windowManager.setRenderer(process);

        // The renderer may have appeared before the control proxy noticed it.
        this._rendererControl.setPaused(this._autoPause.paused ?? false);
    }

    _backoff() {
        this._relaunchDelay = Math.min(
            Math.max(this._relaunchDelay * 2, RELAUNCH_DELAY_ON_ERROR_MS),
            MAX_RELAUNCH_DELAY_MS
        );
    }

    _onRendererExit(process, status) {
        if (process !== this._rendererProcess)
            return;

        const uptimeMs = this._rendererStartedAt > 0
            ? (GLib.get_monotonic_time() - this._rendererStartedAt) / 1000
            : 0;

        this._rendererProcess = null;
        this._rendererStartedAt = 0;
        this._windowManager.setRenderer(null);

        if (uptimeMs >= RENDERER_HEALTHY_UPTIME_MS) {
            this._relaunchDelay = status === 0
                ? RELAUNCH_DELAY_MS
                : RELAUNCH_DELAY_ON_ERROR_MS;
        } else {
            // Rapid clean exits (e.g. another instance swallowed activation)
            // must back off just like crashes instead of spinning.
            this._backoff();
        }

        if (this._enabled)
            this._scheduleRelaunch(this._relaunchDelay);
    }

    _scheduleRelaunch(delay) {
        if (!this._enabled || this._launchTimeoutId)
            return;

        this._launchTimeoutId = GLib.timeout_add(GLib.PRIORITY_DEFAULT, delay, () => {
            this._launchTimeoutId = 0;
            this._launchRenderer();
            return GLib.SOURCE_REMOVE;
        });
    }

    _killCurrentProcess() {
        const process = this._rendererProcess;
        if (!process)
            return;

        this._rendererProcess = null;
        this._rendererStartedAt = 0;
        this._windowManager.setRenderer(null);
        process.kill();

        // The wait callback sees that it is no longer current and will not
        // relaunch; schedule the fresh launch ourselves.
        if (this._enabled)
            this._scheduleRelaunch(RELAUNCH_DELAY_MS);
    }

    _killOrphans() {
        const procFolder = Gio.File.new_for_path('/proc');
        if (!procFolder.query_exists(null))
            return;

        let fileEnum;
        try {
            fileEnum = procFolder.enumerate_children(
                'standard::name',
                Gio.FileQueryInfoFlags.NONE,
                null
            );
        } catch {
            return;
        }

        let info;
        while ((info = fileEnum.next_file(null))) {
            const pid = info.get_name();
            if (!/^\d+$/.test(pid))
                continue;

            let cmdline;
            try {
                const file = Gio.File.new_for_path(`/proc/${pid}/cmdline`);
                const [, contents] = file.load_contents(null);
                cmdline = new TextDecoder().decode(contents).split('\0').filter(Boolean);
            } catch {
                continue;
            }

            const hasLauncher = cmdline.some(arg =>
                arg === this._launcherPath ||
                GLib.path_get_basename(arg) === 'motewind'
            );
            if (!hasLauncher || !cmdline.includes('--wallpaper'))
                continue;

            try {
                const kill = new Gio.Subprocess({
                    argv: ['/bin/kill', pid],
                });
                kill.init(null);
                kill.wait(null);
            } catch (e) {
                console.debug(`Motewind Wallpaper: could not kill orphan ${pid}: ${e.message}`);
            }
        }
    }

    disable() {
        this._enabled = false;

        for (const [emitter, id] of this._signals) {
            try {
                emitter.disconnect(id);
            } catch {
                // Emitter is gone.
            }
        }
        this._signals = [];

        if (this._monitorsChangedTimeoutId) {
            GLib.source_remove(this._monitorsChangedTimeoutId);
            this._monitorsChangedTimeoutId = 0;
        }
        if (this._launchTimeoutId) {
            GLib.source_remove(this._launchTimeoutId);
            this._launchTimeoutId = 0;
        }

        const process = this._rendererProcess;
        this._rendererProcess = null;
        this._rendererStartedAt = 0;
        if (process) {
            this._windowManager.setRenderer(null);
            process.kill();
        }

        this._windowManager.disable();
        this._autoPause.disable();
        this._shellOverride.disable();
        this._rendererControl.destroy();

        this._rendererControl = null;
        this._windowManager = null;
        this._autoPause = null;
        this._shellOverride = null;
    }
}
