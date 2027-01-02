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

Pond (both apps), with Flamingo lake (`Lake.java`, `desktop/web/lake.js`: a soda lake where flamingos wade,
feed and march; tap once and they shake their wings, tap again and they fly up into the V or off one side) alongside the koi ponds,
and Jellyfish (`Jelly.java`, `desktop/web/jelly.js`, kept alike: glowing jellyfish in near-black
deep water, drawn on a finer grid with a soft bloom over it; tap one and the others answer with light, hold and
they swim to your finger): a dot-matrix pond with koi that swim, dive and surface in a trail of bubbles. Tap or click and
the nearest koi come over. Light follows the clock (warm day, night with fireflies) or can be fixed. Phones, tablets
and desktops each get their own number, size and speed of fish. A second pond, Yin and yang, has two koi (white with a black
spot, black with a white spot) that circle each other in open water among drifting lily pads and hopping toads.
The yin and yang pair also touch noses and follow one another when they wander apart. It is painted on the CPU in `Pond.java` and its port
`desktop/web/pond.js`; `app/assets/pond.frag` draws the marks.

Duck swamp (Android only, `Swamp.java`): a mother duck and five ducklings under trees, seen from a slight height.
Tap the water and a duckling comes to look at you, hold for crumbs, drag to scatter them, tap a hyacinth to spin it.
At night they sleep. `tools/render_pond.py` draws it off the phone.

Dust (seven shapes), Ink in water, Haze (soft fields of colour under film grain: Moss, Ember, Lagoon, Dusk, Ochre, Ash), and Mural: Fire, Tide, Canopy, Dusk, Bloom, Glacier, Orrery, Maasai beadwork, Baobab,
Lotus, Ink circle and Folding fan. Any colour with any look, plus time-of-day colour, edge light, and touch or pointer
physics: move to part the dust, hold to gather it. Haze is painted in one full-screen shader pass in `glow.frag`, not
drawn from grains; the pointer, tilt and wake still move it.

## Using the app (Android)

The gallery shows your wallpaper large at the top, then a shelf of pictures for each family. Tap one to see
it live. The bar at the bottom has **Adjust**, **Video**, **Screensaver** and **Set wallpaper**;
**Breathe** and **Full screen** sit at the top. Trying a look does not change your live wallpaper until you set it.

In the gallery, the two cards most in view on each shelf move; the rest hold still, and nothing moves in
battery saver. The moving pictures are short loops in `app/res/raw`. Run `python3 tools/gen_thumbs.py` after
changing how a look is drawn, to refresh them (needs moderngl, Pillow, Playwright and ffmpeg).

## Make a video (Android)

Open a wallpaper and tap "Video". It draws that look off-screen at a fixed 60 fps straight into the phone's
video encoder (1080p or 1440p), playing a scripted finger swipe, hold, tilt, wake or a showreel of all of them. It is not
a screen recording, so no frames are dropped and the grain is not smeared. Share it from the share sheet or save it to
the Gallery. The scripts live in `ClipScript.java`; `Recorder.java` does the encoding.

## Android

Needs Debian or Ubuntu packages `aapt apksigner zipalign dalvik-exchange android-sdk-platform-23` and a JDK.

    ./build.sh          # writes dist/motewind.apk, signed with signing.keystore

If `signing.keystore` is missing, `build.sh` creates one. An APK signed with a different key will not install over one
signed with another, so keep your key. It is deliberately not in this repository.

Open a wallpaper and tap "Set wallpaper". The lock screen is not guaranteed for third-party live wallpapers on
Samsung; the app has a screensaver (Daydream) as well.

## Desktop (Fedora and other Linux)

See `desktop/README.md`. In short: `sudo dnf install webkitgtk6.0 python3-gobject gtk4`, then `desktop/install.sh`.
Change the style, mural, colours or motion from **Motewind Settings** (or `motewind --settings`); changes apply
live to the wallpaper. The GNOME Shell extension that holds it behind your windows is in `desktop/extension/`
(GNOME 51); enable it with `gnome-extensions enable motewind-wallpaper@fredrickmakoffu.github.io` and see
`desktop/README.md` for the one-time logout. The specification it implements is `desktop/EXTENSION_BRIEF.md`.

## Status

Built and checked offline (renders, physics and loop timing). The Android app has been used on a Galaxy S21 up to
version 10. The desktop window and GNOME 51 wallpaper extension were tested in a nested headless GNOME Shell 51.2;
they have not yet been run by the author of the Android/desktop code, and the real GNOME desktop session was not
logged out and back in during that test.
