#!/usr/bin/env python3
"""Offline preview of the touch feel, using the exact app shaders.

  preview.py still STYLE TIME out.png [--overlay]
  preview.py video STYLE out.mp4 [--overlay]
"""
import argparse, math, pathlib, subprocess, sys
import numpy as np
import moderngl
from PIL import Image, ImageDraw

ROOT = pathlib.Path(__file__).resolve().parent.parent
ASSETS = ROOT / 'app' / 'assets'
W, H = 1080, 2400
FPS = 60
DURATION = 3.1
LOOP = 15.0
PHASE0 = 0.2
MAX_T = 12
CADENCE = 0.040
PALETTE = [(1.00,.95,.82),(.97,.80,.48),(.98,.60,.13),(.80,.32,.07),(.52,.37,.19),(.48,.72,.65)]
STYLE_NAMES = ['silk', 'ink', 'stardust']


def shader_source(name, style):
    src = (ASSETS / name).read_text()
    if name.endswith('.vert'):
        src = src.replace('#version 300 es', f'#version 300 es\n#define STYLE {style}', 1)
    return src


class Renderer:
    def __init__(self, style, w=W, h=H):
        self.w, self.h = w, h
        self.ctx = moderngl.create_standalone_context(backend='egl', require=330)
        self.prog = self.ctx.program(
            vertex_shader=shader_source('particles.vert', style),
            fragment_shader=(ASSETS / 'particles.frag').read_text())
        self.fbo = self.ctx.simple_framebuffer((w, h), components=4)
        self.fbo.use()
        self.vao = self.ctx.vertex_array(self.prog, [])
        self.ctx.enable(moderngl.BLEND | moderngl.PROGRAM_POINT_SIZE)
        self.ctx.blend_func = moderngl.ONE, moderngl.ONE_MINUS_SRC_ALPHA
        self.prog['uPal'].value = PALETTE
        self.tA = np.zeros((MAX_T, 4), dtype='f4')
        self.tV = np.zeros((MAX_T, 2), dtype='f4')

    def draw(self, phase, samples, count=240000, glow=1.0):
        self.fbo.clear(0, 0, 0, 1)
        for k, v in (('uPhase', phase), ('uRes', (float(self.w), float(self.h))),
                     ('uCount', float(count)), ('uGlow', glow)):
            self.prog[k].value = v
        self.tA[:] = 0; self.tV[:] = 0
        for i, s in enumerate(samples[:MAX_T]):
            self.tA[i] = (s['x'], s['y'], s['age'], s['w'])
            self.tV[i] = (s['vx'], s['vy'])
        self.prog['uTouchN'].value = min(len(samples), MAX_T)
        if len(samples):
            self.prog['uTouchA'].write(self.tA.tobytes())
            self.prog['uTouchV'].write(self.tV.tobytes())
        self.vao.render(moderngl.POINTS, vertices=count)
        return self.fbo.read(components=3)


def finger_pos(t):
    """A diagonal caress across all the ribbons. Returns ref-space x, y or None."""
    t0, move, hold = 0.35, 1.05, 0.15
    if t < t0 or t > t0 + move + hold:
        return None
    u = min(1.0, max(0.0, (t - t0) / move))
    # Slightly eased stroke so it starts and lifts off naturally.
    e = u * u * (3 - 2 * u)
    x0, y0, x1, y1 = 170.0, 1660.0, 830.0, 760.0
    x = x0 + (x1 - x0) * e + 34.0 * math.sin(math.pi * e) * (1 - e)
    y = y0 + (y1 - y0) * e - 24.0 * math.sin(math.pi * e)
    return x, y


class Trail:
    """Mirrors TouchTrail.java, which feeds the shader on the phone."""
    def __init__(self):
        self.samples = []  # oldest -> newest; last one is the live head
        self.active = False
        self.last_add = -1.0
        self.fvx = self.fvy = 0.0
        self.has_last = False
        self.last_pos = None
        self.last_event_t = 0.0

    def update(self, t, pos):
        if pos is None:
            if self.active:
                self.active = False
                head = self.samples[-1]
                head['t'] = t
                head['vx'] *= 0.65
                head['vy'] *= 0.65
            self.last_pos = None
            self.has_last = False
            return
        x, y = pos
        if not self.active:
            self.active = True
            self.last_add = t
            self.fvx = self.fvy = 0.0
            self.samples = [dict(x=x, y=y, t=t, vx=0.0, vy=0.0, moved=t)]
            self.last_pos = (x, y)
            self.last_event_t = t
            self.has_last = True
            return
        px, py = self.last_pos
        dx, dy = x - px, y - py
        dist = math.hypot(dx, dy)
        self.last_pos = (x, y)
        if dist > 0.35:
            dt = max(0.004, t - self.last_event_t)
            vx, vy = dx / dt, dy / dt
            sp = math.hypot(vx, vy)
            if sp > 1700.0:
                vx *= 1700.0 / sp; vy *= 1700.0 / sp
            if self.has_last:
                self.fvx = self.fvx * 0.45 + vx * 0.55
                self.fvy = self.fvy * 0.45 + vy * 0.55
            else:
                self.fvx, self.fvy = vx, vy
        self.last_event_t = t
        self.has_last = True
        head = self.samples[-1]
        step_due = t - self.last_add >= CADENCE
        moved_from_head = math.hypot(x - head['x'], y - head['y'])
        if step_due and moved_from_head >= 8.0:
            self.samples.append(dict(x=x, y=y, t=t, vx=self.fvx, vy=self.fvy, moved=t))
            self.samples = self.samples[-6:]
            head = self.samples[-1]
            self.last_add = t
        else:
            if dist > 0.35:
                head['vx'], head['vy'] = self.fvx, self.fvy
                head['moved'] = t
        head['x'], head['y'] = x, y
        head['t'] = t

    def snapshot(self, t):
        out = []
        for idx, s in enumerate(reversed(self.samples)):
            live = self.active and idx == 0
            age = 0.0 if live else max(0.0, t - s['t'])
            if age > 1.1:
                continue
            idle = t - s['moved']
            still = 1.0 if idle <= 0.045 else max(0.0, 1.0 - (idle - 0.045) / 0.14)
            vx = max(-1500.0, min(1500.0, s['vx'] * still))
            vy = max(-1500.0, min(1500.0, s['vy'] * still))
            speed = math.hypot(vx, vy)
            w = 0.78 + 0.22 * min(speed / 900.0, 1.0)
            out.append(dict(x=s['x'], y=s['y'], age=age, w=w, vx=vx, vy=vy))
        out.sort(key=lambda s: s['age'])
        return out[:MAX_T]


def overlay_finger(img, pos, w=W, h=H):
    if pos is None:
        return img
    scale = max(w / 1080.0, h / 2400.0)
    sx = (pos[0] - 540.0) * scale + w / 2.0
    sy = (pos[1] - 1200.0) * scale + h / 2.0
    base = img.convert('RGBA')
    ov = Image.new('RGBA', base.size, (0, 0, 0, 0))
    d = ImageDraw.Draw(ov)
    r = 44 * scale
    # soft two-tone ring so it reads on both black and glowing areas
    d.ellipse((sx-r, sy-r, sx+r, sy+r), outline=(0, 0, 0, 90), width=9)
    d.ellipse((sx-r, sy-r, sx+r, sy+r), outline=(255, 255, 255, 115), width=4)
    d.ellipse((sx-4, sy-4, sx+4, sy+4), fill=(255, 255, 255, 135))
    return Image.alpha_composite(base, ov).convert('RGB')


def run(style, times, overlay=False, w=W, h=H):
    """Render frames up to each requested time; yields (time, image)."""
    r = Renderer(style, w, h)
    trail = Trail()
    dt = 1.0 / FPS
    frames = int(round(max(times) * FPS))
    wanted = sorted(times)
    out = []
    img = None
    for i in range(frames + 1):
        t = i * dt
        pos = finger_pos(t)
        trail.update(t, pos)
        if any(abs(t - wt) < dt / 2 for wt in wanted):
            phase = (PHASE0 + t / LOOP) % 1.0
            raw = r.draw(phase, trail.snapshot(t))
            img = Image.frombytes('RGB', (w, h), raw).transpose(Image.FLIP_TOP_BOTTOM)
            if overlay:
                img = overlay_finger(img, pos, w, h)
            out.append((t, img.copy()))
    return out


def video(style, out_path, overlay=False, w=W, h=H):
    r = Renderer(style, w, h)
    trail = Trail()
    n = int(round(DURATION * FPS))
    ff = subprocess.Popen([
        'ffmpeg', '-y', '-loglevel', 'error', '-f', 'rawvideo', '-pix_fmt', 'rgb24',
        '-s', f'{w}x{h}', '-r', str(FPS), '-i', '-',
        '-vf', 'vflip,scale=out_color_matrix=bt709:out_range=tv,format=yuv420p',
        '-c:v', 'libx264', '-preset', 'slow', '-crf', '19', '-pix_fmt', 'yuv420p',
        '-colorspace', 'bt709', '-color_primaries', 'bt709', '-color_trc', 'bt709',
        '-movflags', '+faststart', '-an', out_path], stdin=subprocess.PIPE)
    for i in range(n):
        t = i / FPS
        pos = finger_pos(t)
        trail.update(t, pos)
        phase = (PHASE0 + t / LOOP) % 1.0
        raw = r.draw(phase, trail.snapshot(t))
        if overlay:
            img = Image.frombytes('RGB', (w, h), raw).transpose(Image.FLIP_TOP_BOTTOM)
            img = overlay_finger(img, pos, w, h)
            ff.stdin.write(img.tobytes())
        else:
            ff.stdin.write(raw)
    ff.stdin.close()
    return ff.wait()


if __name__ == '__main__':
    ap = argparse.ArgumentParser()
    ap.add_argument('mode', choices=['still', 'video'])
    ap.add_argument('style', type=int, choices=[0, 1, 2])
    ap.add_argument('time_or_out')
    ap.add_argument('out', nargs='?')
    ap.add_argument('--overlay', action='store_true')
    ap.add_argument('--width', type=int, default=W)
    ap.add_argument('--height', type=int, default=H)
    a = ap.parse_args()
    if a.mode == 'still':
        res = run(a.style, [float(a.time_or_out)], a.overlay, a.width, a.height)
        res[0][1].save(a.out)
        print('wrote', a.out)
    else:
        sys.exit(video(a.style, a.time_or_out, a.overlay, a.width, a.height))
