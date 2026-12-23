#!/usr/bin/env python3
"""Compiles the shaders in an OpenGL ES 3.0 context and checks the loop seam."""
import numpy as np, moderngl, render
es = moderngl.create_standalone_context(backend='egl', require=300)
A = render.A
es.program(vertex_shader=(A/'particles.vert').read_text(), fragment_shader=(A/'particles.frag').read_text())
print('context', es.info['GL_VERSION'], '- shaders link')
render.ctx.__enter__()
N = 450
def f(i): return np.frombuffer(render.frame((i % N)/N, 240000), np.uint8).astype(np.int16)
diffs = []
prev = f(0)
for i in range(1, N+1):
    cur = f(i); diffs.append(np.abs(cur-prev).mean()); prev = cur
d = np.array(diffs)
print(f'frame-to-frame change: median {np.median(d):.2f} min {d.min():.2f} max {d.max():.2f}; seam {d[-1]:.2f}')
a = f(0).reshape(2400,1080,3); b = f(15).reshape(2400,1080,3)
print('lit pixels changed after 0.5 s: %.0f%%' % (100*(np.abs(a-b).max(2)[a.max(2)>40] > 25).mean()))
print('pure black pixels: %.0f%%' % (100*(a.max(2)==0).mean()))
