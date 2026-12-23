# Motewind for Fedora

The same living-dust engine as the Android app, as a desktop app. The grain shaders are shared with the phone
(`../app/assets`); the scene logic is a JavaScript port. It runs on WebGL2.

## Install

    sudo dnf install webkitgtk6.0 python3-gobject gtk4     # once; check the name with: dnf search webkitgtk
    ./install.sh
    motewind                  # window
    motewind --fullscreen     # full screen; press Esc inside the window to leave, F to toggle
    motewind --browser        # fallback: serve locally and open your default browser

Remove it with `./uninstall.sh`.

## Use

- Move the pointer to part the dust. Hold the button to gather it. It settles back in a few seconds.
- **S** opens the settings panel (or move the mouse and click the gear). **F** toggles full screen.
- Everything from the phone is here: Dust (seven shapes), Ink in water, and the twelve Murals, in the Scenes and
  Objects groups, with the colours, glow, grain, density and the shape schedule. Time-of-day colour uses your clock.
- Not on the desktop: tilt, charging fill, unlock gather and breathing.

## Wide screens

Dust and Ink keep the grain size and re-route the paths for landscape. Mural scenes (Fire to Orrery, Maasai) are stretched
and slimmed for a wide canvas. The objects (Baobab, Lotus, Ink circle, Folding fan) sit centred at half size with a wide
ground line, rather than stretching. They are a first pass: tell me which deserve a properly composed wide version.

## Performance

Defaults: Rich density, 30 fps untouched, 60 fps while the pointer is stirring. It stops drawing when the window is
hidden or minimised. Lower Density or Frame rate in Fine tune on a laptop battery. Murals use 40% more grains than Dust.

## As a true wallpaper

GNOME has no live wallpaper support, so `motewind --wallpaper` only opens a borderless full-screen window titled
"Motewind Wallpaper". Holding it behind your windows needs a small GNOME Shell extension: see `EXTENSION_BRIEF.md`.

## Files

    web/            the page (index.html, engine.js, app.js; data.js and murals.js are generated)
    motewind-desktop  the window launcher (GTK4 + WebKitGTK; falls back to the browser)
    build_web.py    packs ../app/assets into web/data.js; ../tools/gen_murals.py writes web/murals.js

Tested here: the page in headless Chromium (render, pointer stirring and gathering, all twelve murals, no GL errors).
Not tested here: the GTK window, the installer, and anything on a real Fedora desktop.
