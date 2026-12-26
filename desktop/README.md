# Motewind for Fedora

The same living-dust engine as the Android app, as a desktop app. The grain shaders are shared with the phone
(`../app/assets`); the scene logic is a JavaScript port. It runs on WebGL2.

## Install

    sudo dnf install webkitgtk6.0 python3-gobject gtk4     # once; check the name with: dnf search webkitgtk
    ./install.sh
    motewind                  # window
    motewind --settings       # settings window; changes update the live wallpaper immediately
    motewind --fullscreen     # full screen; press Esc inside the window to leave, F to toggle
    motewind --browser        # fallback: serve locally and open your default browser

To hold it behind your windows as a real GNOME wallpaper, enable the bundled extension
(`install.sh` copies it to `~/.local/share/gnome-shell/extensions/`):

    gnome-extensions enable motewind-wallpaper@fredrickmakoffu.github.io

GNOME 51, and log out and back in once. See `extension/README.md`.

Remove it with `./uninstall.sh`.

## Use

- Move the pointer to part the dust. Hold the button to gather it. It settles back in a few seconds.
- **S** opens the settings panel (or move the mouse and click the gear). **F** toggles full screen.
- Everything from the phone is here: Dust (seven shapes), Ink in water, and the twelve Murals, in the Scenes and
  Objects groups, with the colours, glow, grain, density and the shape schedule. Time-of-day colour uses your clock.
- Not on the desktop: tilt, charging fill, unlock gather and breathing.

## Haze

A fourth style: soft fields of colour with heavy film grain (Moss, Ember, Lagoon, Dusk, Ochre, Ash). The pointer pushes
the colour around and a hold gathers it. Grain size follows the Grain setting. Palettes other than Time of day recolour it.

## Backdrop

Instead of plain black, pick a slow colour field drawn from your palette: Mist, Horizon, Aurora or Glow (default),
with a strength setting under Fine tune. Black is still there. It follows the colour you choose, so it changes
with the time of day.

## Wide screens

Dust and Ink keep the grain size and re-route the paths for landscape. Mural scenes (Fire to Orrery, Maasai) are stretched
and slimmed for a wide canvas. The objects (Baobab, Lotus, Ink circle, Folding fan) sit centred at half size with a wide
ground line, rather than stretching. They are a first pass: tell me which deserve a properly composed wide version.

## Performance

Defaults: Rich density, 30 fps untouched, 60 fps while the pointer is stirring. It stops drawing when the window is
hidden or minimised. Lower Density or Frame rate in Fine tune on a laptop battery. Murals use 40% more grains than Dust.

## Change the wallpaper

Open **Motewind Settings** from the app grid, or run `motewind --settings`. Pick the style (Dust, Ink in
water or a Mural), mural/scene, colour, pointer feel, density, speed and frame rate. Changes are written
to `~/.config/motewind/settings.json` and apply live to the GNOME wallpaper within about a second; no
logout or restart is needed. You can also press **S** in a normal `motewind` window to use the same panel.

## As a true wallpaper

GNOME has no live wallpaper support, so `motewind --wallpaper` opens a borderless window for the
GNOME Shell extension to hold behind your windows. The extension lives in
`desktop/extension/motewind-wallpaper@fredrickmakoffu.github.io/`; `install.sh` copies it to
`~/.local/share/gnome-shell/extensions/`. Enable it once and log out and back in:

    gnome-extensions enable motewind-wallpaper@fredrickmakoffu.github.io

See `desktop/extension/README.md` for how it works and its known limits. GNOME 51 only.

## Files

    web/            the page (index.html, engine.js, app.js; data.js and murals.js are generated)
    motewind-desktop  the window launcher (GTK4 + WebKitGTK; settings file lives in ~/.config/motewind)
    extension/      GNOME Shell 51 extension that holds the wallpaper behind windows
    build_web.py    packs ../app/assets into web/data.js; ../tools/gen_murals.py writes web/murals.js

Tested by the original author: the page in headless Chromium (render, pointer stirring and gathering, all twelve
murals, no GL errors). The GTK window and the wallpaper extension were checked in a nested headless GNOME Shell 51.2
(see `extension/README.md`); a full log-out/log-in on a real desktop is still to be confirmed.
