# Motewind Wallpaper (GNOME Shell extension)

Holds `motewind --wallpaper` behind your windows, desktop icons, dock and panel, on every
workspace. It is the implementation of `../EXTENSION_BRIEF.md` for GNOME Shell 51.

## Install

```bash
./install.sh          # builds the desktop app and copies the extension into ~/.local/share/gnome-shell/extensions
gnome-extensions enable motewind-wallpaper@fredrickmakoffu.github.io
```

On GNOME 51, enable the extension and log out and back in once so GNOME Shell picks it up.
Disable/remove it with:

```bash
gnome-extensions disable motewind-wallpaper@fredrickmakoffu.github.io
./uninstall.sh
```

## Changing the wallpaper

Open **Motewind Settings** from the app grid, or run `motewind --settings`, and pick a style, mural,
colour, density or speed. The settings window writes `~/.config/motewind/settings.json`; the wallpaper
renderer watches that file and applies changes live within about a second. No logout is needed.

## How it works

- `extension.js` starts `~/.local/bin/motewind --wallpaper` as a `Meta.WaylandClient` subprocess,
  cleans up stray wallpaper processes from a previous session, restarts the renderer after a
  crash or monitor change, and stops it on disable.
- `windowManager.js` finds the renderer window (title `Motewind Wallpaper`, app id
  `org.motewind.Wallpaper`), keeps it minimized, at the bottom, unfocusable and positioned on the
  primary monitor.
- `shellOverride.js` injects a `LiveWallpaper` into the primary monitor's background actors and
  hides the real renderer window from overview, Alt-Tab, app tracking and running-app lists.
  All prototype patches are made through GNOME Shell's `InjectionManager` and restored on disable.
- `wallpaper.js` mirrors the minimized renderer window with a `Clutter.Clone` inside the static
  background, so the dust sits in front of nothing and behind everything.
- `autoPause.js` sends pause/resume to the renderer when the primary monitor's work area is fully
  covered by windows, or when the screen is locked/off. Showing the overview resumes drawing.
  Resuming calls the page's own wake animation.
- `renderer.js` controls the renderer over D-Bus
  (`org.motewind.Wallpaper.Control.SetPaused`) and replaces `motewind --wallpaper`'s old
  fullscreen state with a borderless, monitor-sized window. The launcher sets
  `PR_SET_PDEATHSIG` in wallpaper mode so the renderer cannot outlive the shell.

## Known limits

- One wallpaper window on the primary monitor. Other monitors keep the normal static GNOME
  background (the brief's later step).
- No pointer input is forwarded to the wallpaper; clicks and hover on the desktop go to GNOME.
- A window with a translucent client-side background (for example a transparent terminal)
  is still treated as opaque for the coverage check, because Mutter does not expose client
  alpha to shell extensions. Compositor-level window opacity below full opacity is ignored.
- The extension targets GNOME Shell 51 (`shell-version` in `metadata.json`). GNOME Shell
  internals can change in future releases.
- Tested in a nested headless GNOME Shell 51.2 at 1280x720: render, overview/Alt-Tab hiding,
  focus preservation, maximize/full-screen pause, lock/unlock pause and resume, disable/enable
  cleanup, orphan cleanup, and SIGKILL of the shell leaving no renderer behind. Not yet tested
  on a physical multi-monitor setup or after a full log-out/log-in on the target machine.
  Watch the real session after login for a frozen wallpaper: a minimised window can lose
  frame callbacks on some setups.
