#!/usr/bin/env python3
"""Renders the gallery pictures: a short seamless loop (app/res/raw) and its first frame as the still
(app/res/drawable-nodpi), in the shape of a phone screen.

Grain looks are drawn with the app's own shaders and Scene.java (render.py) at full phone size, so a picture
matches the wallpaper. The living scenes are painted on the CPU in Java, so theirs come from the desktop
port (all but the duck swamp, see render_pond.py). Needs moderngl, Pillow, Playwright and ffmpeg. "gen_thumbs.py 0 2" renders every second look,
starting at the first, so two can run side by side."""
import pathlib, io, sys, http.server, threading, functools, subprocess
from PIL import Image

ROOT = pathlib.Path(__file__).resolve().parent.parent
OUT = ROOT / 'app' / 'res' / 'drawable-nodpi'
sys.path.insert(0, str(ROOT / 'tools'))
from render import Sim
import render_pond
from playwright.sync_api import sync_playwright

PHONE, CARD = (1080, 2340), (360, 780)


RAW = ROOT / 'app' / 'res' / 'raw'
RAW.mkdir(exist_ok=True)
FPS, LENGTH, FADE = 15, 60, 15          # four seconds; the last second is blended into the start


def save(frames, name):
    """The frames just past the end fade into the opening ones, so the loop has no jump."""
    LENGTH = len(frames) - FADE
    loop = [Image.blend(frames[LENGTH + i], frames[i], i / FADE) if i < FADE else frames[i] for i in range(LENGTH)]
    loop[0].save(OUT / f'{name}.webp', quality=80, method=6)
    ff = subprocess.Popen(['ffmpeg', '-y', '-loglevel', 'error', '-f', 'rawvideo', '-pix_fmt', 'rgb24',
                           '-s', f'{CARD[0]}x{CARD[1]}', '-r', str(FPS), '-i', '-', '-an', '-c:v', 'libx264',
                           '-profile:v', 'main', '-preset', 'veryslow', '-crf', '30', '-pix_fmt', 'yuv420p',
                           '-movflags', '+faststart', str(RAW / f'{name}.mp4')], stdin=subprocess.PIPE)
    for f in loop:
        ff.stdin.write(f.tobytes())
    ff.stdin.close()
    assert ff.wait() == 0
    print(name, flush=True)


def grain(name, **opts):
    sim = Sim(size=PHONE, **opts)

    def step(i):
        if name == 'look_ink':          # one stroke to set the ink moving
            if i == 40: sim.send('down 200 1900')
            if 40 < i < 70: sim.send(f'move {200 + (i - 40) * 23} {1900 - (i - 40) * 45}')
            if i == 70: sim.send('up')
        sim.step(1 / 30)
        if sim.u['uSim'][0]:            # grains that keep their own positions must be drawn every step
            sim.render()

    for i in range(150):                # five seconds, so everything has settled
        step(i)
    frames = []
    length = 112 if name == 'look_mural_11' else LENGTH      # the fan: one whole stroke-and-rest
    for i in range(length + FADE):
        step(150 + i); step(150 + i)
        frames.append(sim.image().resize(CARD, Image.LANCZOS))
    save(frames, name)
    sim.p.kill()


class Quiet(http.server.SimpleHTTPRequestHandler):
    def log_message(self, *a): pass


def scene(browser, port, name, kind):
    page = browser.new_page(viewport={'width': CARD[0], 'height': CARD[1]})
    page.clock.install()                # time moves only when we say, so frames are evenly spaced
    page.goto(f'http://127.0.0.1:{port}/index.html?ui=0&style=4&pond=1&pondKind={kind}')
    page.clock.run_for(6000)
    frames = []
    for i in range(LENGTH + FADE):
        page.clock.run_for(round(1000 / FPS))
        frames.append(Image.open(io.BytesIO(page.screenshot())).convert('RGB'))
    save(frames, name)
    page.close()


GRAIN = [(f'look_shape_{i}', dict(style=0, shape=i)) for i in range(7)] + [('look_ink', dict(style=1))] \
    + [(f'look_mural_{i}', dict(style=2, mural=i)) for i in range(12)] \
    + [(f'look_haze_{i}', dict(style=3, haze=i)) for i in range(6)]
SCENES = [('look_pond', 0), ('look_yinyang', 1), ('look_lake', 2), ('look_jelly', 4)]



def ducks():
    """The duck swamp has no desktop version yet, so it is drawn by the app's own painter."""
    got = list(render_pond.frames(seconds=3 + (LENGTH + FADE) / FPS, fps=FPS))
    save([f.resize(CARD, Image.LANCZOS) for f in got[3 * FPS:][:LENGTH + FADE]], 'look_ducks')


if sys.argv[1:] == ['ducks']:
    ducks()
    sys.exit()

start, every = (int(v) for v in sys.argv[1:3]) if len(sys.argv) > 2 else (0, 1)
for name, opts in GRAIN[start::every]:
    grain(name, **opts)
server = http.server.ThreadingHTTPServer(('127.0.0.1', 0), functools.partial(Quiet, directory=str(ROOT / 'desktop' / 'web')))
threading.Thread(target=server.serve_forever, daemon=True).start()
with sync_playwright() as p:
    browser = p.chromium.launch(args=['--use-gl=angle', '--use-angle=swiftshader', '--enable-unsafe-swiftshader',
                                      '--ignore-gpu-blocklist'])
    for name, kind in SCENES[start::every]:
        scene(browser, server.server_port, name, kind)
    browser.close()
if start == 0:
    ducks()
