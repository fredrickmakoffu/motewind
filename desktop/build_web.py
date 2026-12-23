#!/usr/bin/env python3
"""Packs the shared shaders and dust shapes into web/data.js. Run after changing app/assets."""
import json, pathlib
root = pathlib.Path(__file__).resolve().parent.parent
a = root / 'app' / 'assets'
data = {
    'vert': (a / 'particles.vert').read_text(),
    'frag': (a / 'particles.frag').read_text(),
    'glowVert': (a / 'glow.vert').read_text(),
    'glowFrag': (a / 'glow.frag').read_text(),
}
shapes = json.loads((a / 'shapes.json').read_text())
out = 'const SHADERS = %s;\nconst SHAPES = %s;\n' % (json.dumps(data), json.dumps(shapes, separators=(',', ':')))
(root / 'desktop' / 'web' / 'data.js').write_text(out)
print('wrote data.js', len(out))
