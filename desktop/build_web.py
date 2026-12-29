#!/usr/bin/env python3
"""Packs the shared shaders and dust shapes into web/data.js. Run after changing app/assets."""
import json, pathlib, re
root = pathlib.Path(__file__).resolve().parent.parent
a = root / 'app' / 'assets'
data = {
    'vert': (a / 'particles.vert').read_text(),
    'frag': (a / 'particles.frag').read_text(),
    'glowVert': (a / 'glow.vert').read_text(),
    'glowFrag': (a / 'glow.frag').read_text(),
    'pondFrag': (a / 'pond.frag').read_text(),
}
shapes = json.loads((a / 'shapes.json').read_text())
hz = (root / 'app' / 'java' / 'com' / 'motewind' / 'wallpaper' / 'Hazes.java').read_text()
names = json.loads('[' + hz.split('NAMES = {')[1].split('}')[0] + ']')
rows = [[float(v) for v in re.findall(r'(-?[0-9.]+)f', r)] for r in hz.split('PAL = {')[1].split('\n') if re.search(r'\d+f', r)]
hazes = {'names': names, 'palettes': rows}
out = 'const SHADERS = %s;\nconst SHAPES = %s;\nconst HAZES = %s;\n' % (json.dumps(data), json.dumps(shapes, separators=(',', ':')), json.dumps(hazes))
(root / 'desktop' / 'web' / 'data.js').write_text(out)
print('wrote data.js', len(out))
