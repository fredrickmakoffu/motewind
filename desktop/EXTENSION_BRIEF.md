# Brief: GNOME Shell extension that holds Motewind behind your windows

## Goal
`motewind --wallpaper` opens a borderless, full-screen window titled **Motewind Wallpaper** (application id
`org.motewind.Wallpaper`) that draws live dust. Write a GNOME Shell extension that makes that window behave as the
desktop background on every monitor.

## Requirements
1. Start the renderer when the extension is enabled (spawn `~/.local/bin/motewind --wallpaper`) and stop it when
   disabled or when the session ends. Never leave an orphan process.
2. Keep its window below every other window, on all workspaces, on the primary monitor at least (one window per monitor
   is a later step), sized to the monitor, with no title bar, not in the Alt-Tab list, not in the Activities overview
   window list, not focusable, and never raised by clicking.
3. Pointer input: ideally pass hover position to the page so the dust parts under the cursor. Clicks on the desktop
   must still reach GNOME (right-click menu, etc.). Acceptable first version: no input at all.
4. Save power: pause drawing when the desktop is fully covered by windows (for example a maximised or full-screen app)
   or the screen is locked or off. Resume with the page's own wake animation. The page already stops when the
   document is hidden, so hiding or minimising the window is a valid pause signal.
5. Survive GNOME Shell restarts, monitor hot-plug and suspend/resume.
6. Target the GNOME Shell version on the machine (`gnome-shell --version`); use the current ESM extension format
   (`metadata.json`, `extension.js` exporting a class that extends `Extension`).

## Where to start
- Read how the existing [Hanabi](https://github.com/jeffshee/gnome-ext-hanabi) extension holds a separate renderer
  window at wallpaper level. It plays video rather than a live GL page, but the window-management part is the same
  problem. Reuse its approach; do not guess the Mutter API calls from memory.
- Tools for checking: `journalctl -f -o cat /usr/bin/gnome-shell`, Looking Glass (Alt+F2, `lg`), and
  `gnome-extensions` CLI. On Wayland, test in a nested session: `dbus-run-session gnome-shell --devkit` (or
  `--nested` on older versions).

## Acceptance tests
- Log out and in: the dust is the desktop, behind the dock and desktop icons, in front of nothing.
- Open and close windows: the dust never covers them and never takes focus.
- Maximise a window: CPU/GPU use of the renderer drops to near zero (check with `top` or `nvtop`).
- Lock and unlock: it pauses while locked and condenses back in after unlock.
- Disable the extension: the renderer process exits.
- `journalctl` shows no extension errors after one hour.

## Known risks
- GNOME Shell extension APIs change between releases; expect a fix each major GNOME update.
- Some GNOME versions place a full-screen window above the dock; the extension may need to reorder layers.
- WebKitGTK may throttle a window it believes is hidden; confirm the page keeps running when covered only partly.
