# Motewind

Living dust for your screens: a particle wallpaper where every grain moves on its own.
One grain engine, two apps.

| Folder | What it is |
| --- | --- |
| `app/` | Android live wallpaper (OpenGL ES 3.0). Settings, screensaver, play screen. |
| `desktop/` | Desktop version for Linux (WebGL2 page, GTK4 + WebKitGTK launcher). |
| `tools/` | Offline renderer and test harness, and `gen_murals.py`, which generates the twelve murals. |

The grain shaders in `app/assets` are shared by both. Run `python3 tools/gen_murals.py` after changing a mural; it rewrites
`app/java/.../Murals.java` and `desktop/web/murals.js`. Run `python3 desktop/build_web.py` after changing a shader.

## Looks

Dust (seven shapes), Ink in water, and Mural: Fire, Tide, Canopy, Dusk, Bloom, Glacier, Orrery, Maasai beadwork, Baobab,
Lotus, Ink circle and Folding fan. Any colour with any look, plus time-of-day colour, edge light, and touch or pointer
physics: move to part the dust, hold to gather it.

## Android

Needs Debian or Ubuntu packages `aapt apksigner zipalign dalvik-exchange android-sdk-platform-23` and a JDK.

    ./build.sh          # writes dist/motewind.apk, signed with signing.keystore

If `signing.keystore` is missing, `build.sh` creates one. An APK signed with a different key will not install over one
signed with another, so keep your key. It is deliberately not in this repository.

Open the app, tap "Preview and set wallpaper". The lock screen is not guaranteed for third-party live wallpapers on
Samsung; the app has a screensaver (Daydream) as well.

## Desktop (Fedora and other Linux)

See `desktop/README.md`. In short: `sudo dnf install webkitgtk6.0 python3-gobject gtk4`, then `desktop/install.sh`.
A GNOME extension to hold it behind your windows is specified in `desktop/EXTENSION_BRIEF.md` and not built yet.

## Status

Built and checked offline (renders, physics and loop timing). The Android app has been used on a Galaxy S21 up to
version 10; later versions and the desktop launcher have not been run on real hardware by the author of this code.
