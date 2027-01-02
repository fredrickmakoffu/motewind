#!/usr/bin/env python3
"""Offline renderer: the app's shaders driven by the app's Scene.java.
   render.py video out.mp4 renders the 15 s lock screen fallback."""
import sys, json, pathlib, subprocess, tempfile, struct, moderngl
from PIL import Image
ROOT = pathlib.Path(__file__).resolve().parent.parent
A = ROOT/'app'/'assets'
DAY = 1_800_000_000 // 86400 * 86400
ctx = moderngl.create_standalone_context(backend='egl', require=330)
prog = ctx.program(vertex_shader=(A/'particles.vert').read_text(), fragment_shader=(A/'particles.frag').read_text(), varyings=['vState'])
ctx.enable(moderngl.BLEND | moderngl.PROGRAM_POINT_SIZE)
ctx.blend_func = moderngl.ONE, moderngl.ONE_MINUS_SRC_ALPHA
vao = ctx.vertex_array(prog, [])
gprog = ctx.program(vertex_shader=(A/'glow.vert').read_text(), fragment_shader=(A/'glow.frag').read_text())
gvao = ctx.vertex_array(gprog, [])
_tex = {}
_fbo = {}
_classes = tempfile.mkdtemp()
subprocess.run(['javac','-nowarn','-d',_classes, *[str(ROOT/'app/java/com/motewind/wallpaper'/f) for f in ('Options.java','Flow.java','Murals.java','Hazes.java','Pond.java','Lake.java','Jelly.java','Swamp.java','Scene.java','ClipScript.java')],
                str(ROOT/'tools/sim/com/motewind/wallpaper/Sim.java')], check=True, capture_output=True)

class Sim:
    def __init__(self, size=(1080,2400), hour=17.0, level=1.0, charging=False, **opts):
        self.size, self.wall, self.level, self.charging = size, DAY+int(hour*3600), level, charging
        self.p = subprocess.Popen(['java','-cp',_classes,'com.motewind.wallpaper.Sim'], stdin=subprocess.PIPE,
                                  stdout=subprocess.PIPE, stderr=subprocess.DEVNULL, text=True, bufsize=1)
        shapes = json.loads((A/'shapes.json').read_text())
        self.send(str(len(shapes)))
        for s in shapes:
            self.send(' '.join(str(v) for pt in s['points'] for v in pt))
            self.send(' '.join(map(str, s['widths'])))
        self.send(f'size {size[0]} {size[1]}')
        self.set(**opts)
        self.bufs = None
    def send(self, line): self.p.stdin.write(line+'\n')
    def set(self, **opts):
        for k,v in opts.items(): self.send(f'set {k} {v}')
    def step(self, dt=1/30):
        self.send(f'step {dt} {self.wall} {self.level} {int(self.charging)}')
        out = dict(x.split('=') for x in self.p.stdout.readline().strip().split(';') if x)
        self.u = {k:[float(v) for v in s.split(',')] for k,s in out.items()}
    def render(self):
        w,h = self.size
        if self.size not in _fbo: _fbo[self.size] = ctx.simple_framebuffer(self.size, components=4)
        f = _fbo[self.size]; f.use(); f.clear(0,0,0,1)
        if self.u['uHaze'][0] > 0:
            import numpy as np
            gprog['uRes'].value = self.size
            gprog['uPal'].write(struct.pack('18f', *self.u['uPal'])); gprog['uPhase'].value = self.u['uPhase'][0]
            gprog['uAmount'].value = 0; gprog['uBack'].value = 0; gprog['uBackAmt'].value = 0
            gprog['uHaze'].value = self.u['uHaze'][0]; gprog['uHazeGrain'].value = self.u['uHazeGrain'][0]; gprog['uHazeAmt'].value = self.u['uHazeAmt'][0]
            gprog['uRef'].value = tuple(self.u['uRef']); gprog['uFinger'].value = tuple(self.u['uFinger'])
            gprog['uSim'].value = int(self.u['uSim'][0]); gprog['uSettle'].value = self.u['uSettle'][0]
            gprog['uTilt'].value = tuple(self.u['uTilt']); gprog['uScatter'].value = self.u['uScatter'][0]
            grid = (int(self.size[0] > self.size[1]) and (80,36)) or (36,80)
            if grid not in _tex:
                _tex[grid] = ctx.texture(grid, 2, dtype='f2'); _tex[grid].repeat_x = _tex[grid].repeat_y = False
            if self.u['uSim'][0]: _tex[grid].write(np.array(self.u['flow'], dtype='f2').tobytes())
            _tex[grid].use(0); gprog['uFlow'].value = 0
            gvao.render(moderngl.TRIANGLES, vertices=3)
            return f.read(components=3)
        painted = round(self.u['ARC2'][11]) if self.u['uStyle'][0] == 2 else 0
        if self.u['uAmount'][0] > 0 or self.u['uBack'][0] > 0 or painted:
            gprog['uScene'].value = float(painted)
            if 'uFan' in gprog: gprog['uFan'].value = self.u['uFan'][0]
            if painted:
                gprog['uRef'].value = tuple(self.u['uRef']); gprog['uScatter'].value = self.u['uScatter'][0]
            gprog['uRes'].value = self.size
            gprog['uPal'].write(struct.pack('18f', *self.u['uPal'])); gprog['uPhase'].value = self.u['uPhase'][0]
            gprog['uAmount'].value = self.u['uAmount'][0]
            gprog['uHaze'].value = 0          # left over from a haze rendered earlier
            gprog['uBack'].value = self.u['uBack'][0]; gprog['uBackAmt'].value = self.u['uBackAmt'][0]
            gvao.render(moderngl.TRIANGLES, vertices=3)
        for name, v in self.u.items():
            if name not in prog or name == 'flow': continue
            u = prog[name]
            if name in ('uSim','uStyle'): u.value = int(v[0]); continue
            v = v[:u.array_length*u.dimension]          # the compiler may trim unused array tails
            u.write(struct.pack(f'{len(v)}f', *v))
        prog['uRes'].value = self.size
        n = int(self.u['uCount'][0])
        if not self.u['uSim'][0]:
            self.bufs = None
            vao.render(moderngl.POINTS, vertices=n)
            return f.read(components=3)
        grid = (int(self.size[0] > self.size[1]) and (80,36)) or (36,80)
        if grid not in _tex:
            _tex[grid] = ctx.texture(grid, 2, dtype='f2'); _tex[grid].repeat_x = _tex[grid].repeat_y = False
        import numpy as np
        _tex[grid].write(np.array(self.u['flow'], dtype='f2').tobytes()); _tex[grid].use(0)
        if self.bufs is None:
            self.bufs = [ctx.buffer(reserve=n*16) for _ in range(2)]
            for b in self.bufs: b.write(bytes(n*16))
        a, b = self.bufs
        va = ctx.vertex_array(prog, [(a, '4f', 'aState')])
        va.render(moderngl.POINTS, vertices=n)          # draws the new positions
        va.transform(b, moderngl.POINTS, vertices=n)    # and keeps the same new state
        va.release(); self.bufs = [b, a]
        return f.read(components=3)
    def image(self):
        return Image.frombytes('RGB', self.size, self.render()).transpose(Image.FLIP_TOP_BOTTOM)

def encoder(out, size, fps, bitrate):
    return subprocess.Popen(['ffmpeg','-y','-loglevel','error','-f','rawvideo','-pix_fmt','rgb24','-s',f'{size[0]}x{size[1]}',
        '-r',str(fps),'-i','-','-vf','vflip,format=yuv420p','-c:v','libx264','-preset','slow','-b:v',bitrate,
        '-maxrate',bitrate,'-bufsize',bitrate,'-movflags','+faststart','-an',str(out)], stdin=subprocess.PIPE)

if __name__ == '__main__' and sys.argv[1] == 'video':
    sim = Sim(palette=1, density=2); ff = encoder(sys.argv[2], sim.size, 30, '14M')
    sim.step(0)
    for i in range(450):
        ff.stdin.write(sim.render()); sim.step(1/30)
    ff.stdin.close(); sys.exit(ff.wait())
