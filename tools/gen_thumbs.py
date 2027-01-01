#!/usr/bin/env python3
"""Renders the gallery thumbnails in app/res/drawable-nodpi from the desktop web page, which draws the same looks."""
import pathlib, io, http.server, threading, functools
from PIL import Image
from playwright.sync_api import sync_playwright

ROOT = pathlib.Path(__file__).resolve().parent.parent
OUT = ROOT / 'app' / 'res' / 'drawable-nodpi'
LOOKS = {}
for kind, name in ((0, 'pond'), (1, 'yinyang'), (2, 'lake'), (4, 'jelly')):
    LOOKS[f'look_{name}'] = f'style=4&pondKind={kind}&pond=1'
for i in range(7):
    LOOKS[f'look_shape_{i}'] = f'style=0&shape={i}'
LOOKS['look_ink'] = 'style=1'
for i in range(12):
    LOOKS[f'look_mural_{i}'] = f'style=2&mural={i}'
for i in range(6):
    LOOKS[f'look_haze_{i}'] = f'style=3&haze={i}'

class Quiet(http.server.SimpleHTTPRequestHandler):
    def log_message(self, *a): pass

handler = functools.partial(Quiet, directory=str(ROOT / 'desktop' / 'web'))
server = http.server.ThreadingHTTPServer(('127.0.0.1', 0), handler)
threading.Thread(target=server.serve_forever, daemon=True).start()
with sync_playwright() as p:
    browser = p.chromium.launch(args=['--use-gl=angle', '--use-angle=swiftshader', '--enable-unsafe-swiftshader',
                                      '--ignore-gpu-blocklist'])
    for name, query in LOOKS.items():
        page = browser.new_page(viewport={'width': 360, 'height': 480})
        page.goto(f'http://127.0.0.1:{server.server_port}/index.html?ui=0&palette={0 if name.startswith(('look_haze', 'look_mural')) else 1}&{query}')
        if name == 'look_ink':
            page.wait_for_timeout(1500)
            page.mouse.move(60, 380); page.mouse.move(300, 120, steps=30)
        page.wait_for_timeout(6000)
        Image.open(io.BytesIO(page.screenshot())).convert('RGB').resize((270, 360), Image.LANCZOS).save(
            OUT / f'{name}.webp', quality=80, method=6)
        page.close()
        print(name, flush=True)
    browser.close()
