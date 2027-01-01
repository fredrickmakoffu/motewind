#!/usr/bin/env python3
"""Renders the gallery pictures in app/res/drawable-nodpi, in the shape of a phone screen.

Grain looks are drawn with the app's own shaders and Scene.java (render.py) at full phone size, so a picture
matches the wallpaper. The living scenes are painted on the CPU in Java, so their pictures come from the
desktop port. Needs moderngl, Pillow and Playwright."""
import pathlib, io, sys, http.server, threading, functools
from PIL import Image

ROOT = pathlib.Path(__file__).resolve().parent.parent
OUT = ROOT / 'app' / 'res' / 'drawable-nodpi'
sys.path.insert(0, str(ROOT / 'tools'))
from render import Sim
from playwright.sync_api import sync_playwright

PHONE, CARD = (1080, 2340), (360, 780)


def save(image, name):
    image.resize(CARD, Image.LANCZOS).save(OUT / f'{name}.webp', quality=78, method=6)
    print(name, flush=True)


def grain(name, **opts):
    sim = Sim(size=PHONE, **opts)
    for i in range(150):                # five seconds, so everything has settled
        if name == 'look_ink':          # one stroke to set the ink moving
            if i == 40: sim.send('down 200 1900')
            if 40 < i < 70: sim.send(f'move {200 + (i - 40) * 23} {1900 - (i - 40) * 45}')
            if i == 70: sim.send('up')
        sim.step(1 / 30)
        if sim.u['uSim'][0]:            # grains that keep their own positions must be drawn every step
            sim.render()
    save(sim.image(), name)
    sim.p.kill()


for i in range(7):
    grain(f'look_shape_{i}', style=0, shape=i)
grain('look_ink', style=1)
for i in range(12):
    grain(f'look_mural_{i}', style=2, mural=i)
for i in range(6):
    grain(f'look_haze_{i}', style=3, haze=i)


class Quiet(http.server.SimpleHTTPRequestHandler):
    def log_message(self, *a): pass


server = http.server.ThreadingHTTPServer(('127.0.0.1', 0), functools.partial(Quiet, directory=str(ROOT / 'desktop' / 'web')))
threading.Thread(target=server.serve_forever, daemon=True).start()
with sync_playwright() as p:
    browser = p.chromium.launch(args=['--use-gl=angle', '--use-angle=swiftshader', '--enable-unsafe-swiftshader',
                                      '--ignore-gpu-blocklist'])
    for kind, name in ((0, 'pond'), (1, 'yinyang'), (2, 'lake'), (4, 'jelly')):
        page = browser.new_page(viewport={'width': CARD[0], 'height': CARD[1]}, device_scale_factor=2)
        page.goto(f'http://127.0.0.1:{server.server_port}/index.html?ui=0&style=4&pond=1&pondKind={kind}')
        page.wait_for_timeout(7000)
        save(Image.open(io.BytesIO(page.screenshot())).convert('RGB'), f'look_{name}')
        page.close()
    browser.close()
