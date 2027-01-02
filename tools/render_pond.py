#!/usr/bin/env python3
"""Draws a living scene off the phone: the app's Java painter and its pond.frag.
   render_pond.py out.mp4 [kind hour seconds fps touch ...]  (see PondSim.java)"""
import sys, struct, pathlib, subprocess, tempfile, moderngl
from PIL import Image

ROOT = pathlib.Path(__file__).resolve().parent.parent
J = ROOT / 'app' / 'java' / 'com' / 'motewind' / 'wallpaper'


def frames(kind=5, hour=12.5, seconds=10, fps=15, touches=(), size=(1080, 2340)):
    classes = tempfile.mkdtemp()
    subprocess.run(['javac', '-nowarn', '-d', classes, str(J / 'Pond.java'), str(J / 'Lake.java'), str(J / 'Jelly.java'),
                    str(J / 'Swamp.java'), str(ROOT / 'tools/sim/com/motewind/wallpaper/PondSim.java')],
                   check=True, capture_output=True)
    ctx = moderngl.create_standalone_context(backend='egl', require=330)
    prog = ctx.program(vertex_shader=(ROOT / 'app/assets/glow.vert').read_text(),
                       fragment_shader=(ROOT / 'app/assets/pond.frag').read_text())
    vao = ctx.vertex_array(prog, [])
    p = subprocess.Popen(['java', '-cp', classes, 'com.motewind.wallpaper.PondSim', str(kind), str(hour),
                          str(seconds), str(fps), str(size[0]), str(size[1]), *touches], stdout=subprocess.PIPE)
    cols, rows, cell = struct.unpack('>3i', p.stdout.read(12))
    cells = ctx.texture((cols, rows), 4)
    cells.filter = (moderngl.NEAREST, moderngl.NEAREST)
    fbo = ctx.simple_framebuffer(size, components=4)
    prog['uRes'].value, prog['uCell'].value = size, cell
    if 'uBloom' in prog:
        prog['uBloom'].value = 0
    while True:
        data = p.stdout.read(cols * rows * 4)
        if len(data) < cols * rows * 4:
            break
        cells.write(data)
        cells.use(0)
        fbo.use()
        vao.render(moderngl.TRIANGLES, vertices=3)
        yield Image.frombytes('RGB', size, fbo.read(components=3)).transpose(Image.FLIP_TOP_BOTTOM)
    p.wait()
    assert p.returncode == 0


if __name__ == '__main__':
    a = sys.argv[2:]
    kind, hour, seconds, fps = (int(a[0]) if a else 5), (float(a[1]) if len(a) > 1 else 12.5), \
        (float(a[2]) if len(a) > 2 else 10), (int(a[3]) if len(a) > 3 else 15)
    ff = subprocess.Popen(['ffmpeg', '-y', '-loglevel', 'error', '-f', 'rawvideo', '-pix_fmt', 'rgb24', '-s', '540x1170',
                           '-r', str(fps), '-i', '-', '-c:v', 'libx264', '-crf', '23', '-pix_fmt', 'yuv420p',
                           '-movflags', '+faststart', sys.argv[1]], stdin=subprocess.PIPE)
    for f in frames(kind, hour, seconds, fps, a[4:]):
        ff.stdin.write(f.resize((540, 1170), Image.LANCZOS).tobytes())
    ff.stdin.close()
    sys.exit(ff.wait())
