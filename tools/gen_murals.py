import random, math, pathlib
def hexc(h): return [int(h[i:i+2],16)/255 for i in (1,3,5)]
NB = 9
PAINTED = {'Baobab': 1.0, 'Folding fan': 2.0}     # drawn by their own code in particles.vert
C = []
def enc(c1, c2=0, seg=0, mode=0): return c1 + 8*c2 + 64*seg + 4096*mode
def comp(name, pal, bodies, seed, orbR=(22,56), orbs=None, first=0, ob=0.0):
    C.append(dict(name=name, pal=pal, bodies=bodies, seed=seed, orbR=orbR, orbs=orbs, first=first, ob=ob))
def bez(P0, P1, k, T0, T1):  # not used directly
    pass
comp('Fire', ['#F2D699','#FA9414','#E62117','#1A616B','#730F11','#FF7510'], [
 ((1.10,0.12),(0.80,0.28),(0.50,0.40),(0.12,0.66), 1,120,0.9,270,0,.26),
 ((-0.10,0.32),(0.20,0.30),(0.35,0.18),(0.55,0.10),-1,110,1.3,210,1,.18),
 ((0.10,1.08),(0.20,0.74),(0.62,0.82),(0.62,0.52), 1,150,1.4,240,2,.26),
 ((1.10,0.64),(0.98,0.38),(0.82,0.48),(0.84,0.34),-1, 70,1.6,120,2,.08),
 ((1.10,0.96),(0.90,0.74),(0.75,0.88),(0.55,0.84), 1, 90,0.9,240,3,.15),
 ((0.10,-0.06),(0.35,0.08),(0.45,-0.02),(0.62,0.03),1, 60,0.6,150,3,.07)], 1)
comp('Tide', ['#EAF2E6','#33B8C2','#1473A0','#122E73','#0D1F4D','#FF8060'], [
 ((-0.10,0.95),(0.20,0.78),(0.50,0.85),(0.80,0.52),-1,130,1.2,260,3,.26),
 ((-0.10,0.62),(0.25,0.48),(0.45,0.58),(0.78,0.28),-1,100,1.3,220,2,.20),
 ((-0.10,0.32),(0.20,0.20),(0.40,0.30),(0.70,0.08),-1, 90,1.1,170,1,.16),
 ((1.10,0.85),(0.95,0.62),(0.85,0.74),(0.90,0.55), 1, 60,1.5,100,0,.08),
 ((1.10,0.15),(0.90,0.05),(0.80,0.20),(0.62,0.12), 1, 70,1.0,130,2,.12),
 ((0.00,1.10),(0.10,0.98),(0.30,1.05),(0.50,0.96), 1, 50,0.7,110,0,.18)], 2)
comp('Canopy', ['#E6F2B8','#73B840','#148040','#1A8068','#F2BF33','#D95A1F'], [
 ((0.15,1.10),(0.10,0.80),(0.30,0.55),(0.35,0.35), 1,110,1.4,220,2,.22),
 ((0.55,1.10),(0.60,0.85),(0.45,0.70),(0.58,0.45),-1,100,1.3,200,1,.20),
 ((0.90,1.10),(0.95,0.80),(0.80,0.60),(0.72,0.38),-1, 90,1.5,170,0,.18),
 ((-0.10,0.50),(0.05,0.40),(0.15,0.25),(0.10,0.12), 1, 70,1.2,120,4,.10),
 ((1.10,0.45),(0.95,0.35),(0.90,0.22),(0.80,0.12),-1, 80,1.3,130,3,.12),
 ((0.45,-0.05),(0.50,0.10),(0.40,0.20),(0.50,0.30), 1, 60,1.0,110,2,.18)], 3)
comp('Dusk', ['#FFC79E','#E0388C','#7A40D9','#332990','#F28099','#FFB340'], [
 ((-0.10,0.10),(0.20,0.28),(0.50,0.40),(0.88,0.66),-1,120,0.9,250,0,.26),
 ((-0.10,0.90),(0.10,0.70),(0.35,0.85),(0.50,0.70), 1,140,1.4,240,1,.24),
 ((1.10,1.05),(0.85,0.90),(0.75,0.75),(0.90,0.62),-1,110,1.3,200,2,.20),
 ((1.10,0.10),(0.95,0.05),(0.85,0.20),(0.65,0.14), 1, 80,1.0,150,3,.12),
 ((0.00,0.50),(0.12,0.42),(0.25,0.50),(0.30,0.38),-1, 70,1.5,110,4,.10),
 ((0.55,1.10),(0.50,1.00),(0.65,1.05),(0.70,0.98), 1, 50,1.0, 90,5,.08)], 4)
comp('Bloom', ['#FFD1C7','#FA6B59','#E6386B','#9E1F4D','#FAB847','#268C94'], [
 ((0.00,0.20),(0.30,0.15),(0.70,0.35),(0.78,0.55), 1,170,1.6,230,1,.28),
 ((1.10,0.85),(0.80,0.95),(0.30,0.90),(0.22,0.60), 1,160,1.6,220,2,.26),
 ((-0.10,0.55),(0.00,0.40),(0.05,0.55),(0.18,0.42),-1, 60,1.3,120,0,.10),
 ((1.10,0.20),(0.95,0.10),(0.90,0.30),(0.82,0.20),-1, 70,1.2,140,3,.12),
 ((0.30,1.10),(0.40,1.00),(0.50,1.05),(0.60,0.98), 1, 60,1.0,110,4,.12),
 ((0.80,-0.05),(0.70,0.05),(0.60,0.00),(0.52,0.08),-1, 55,1.0,100,5,.12)], 5)
comp('Glacier', ['#EBF7FF','#8CE0FA','#338CE6','#1F40A6','#A699F2','#73E6CC'], [
 ((0.20,-0.10),(0.25,0.20),(0.10,0.40),(0.20,0.62), 1,110,1.3,200,2,.22),
 ((0.50,-0.10),(0.45,0.25),(0.60,0.40),(0.50,0.72),-1,120,1.4,230,0,.24),
 ((0.85,-0.10),(0.90,0.20),(0.75,0.40),(0.82,0.58), 1,100,1.2,190,1,.20),
 ((-0.10,0.70),(0.10,0.80),(0.25,0.90),(0.40,0.95),-1, 90,1.2,170,3,.12),
 ((1.10,0.75),(0.95,0.85),(0.80,0.95),(0.70,0.88), 1, 80,1.3,140,4,.12),
 ((0.30,1.10),(0.40,1.00),(0.55,1.08),(0.65,0.98),-1, 60,1.0,100,5,.10)], 6)
comp('Orrery', ['#F5EBCC','#F2BD40','#B36B26','#2E4D8C','#C74019','#73BFB3'], [
 ((-0.10,0.85),(0.10,0.60),(0.30,0.70),(0.45,0.55), 1,230,1.0, 90,0,.20),
 ((1.10,0.75),(0.90,0.55),(0.70,0.65),(0.55,0.45),-1,200,1.0, 90,1,.20),
 ((0.00,0.10),(0.20,0.00),(0.35,0.15),(0.50,0.10),-1,150,1.1, 80,2,.15),
 ((1.10,0.10),(0.95,0.20),(0.80,0.10),(0.70,0.22), 1,140,1.0,110,3,.15),
 ((0.10,1.10),(0.20,0.95),(0.35,1.05),(0.50,0.95), 1,110,1.0,100,4,.15),
 ((0.90,1.10),(0.85,0.95),(0.70,1.05),(0.65,0.90),-1,100,1.0,100,5,.15)], 7, orbR=(40,92))

PX, PY = 1080.0, 2400.0
def n(x, y): return (x, y)
# ---- Maasai beadwork: nine nested collars of beads, medallions hanging from the lowest ----
bands = [(1,4,0,0),(2,0,5,70),(1,1,0,0),(3,2,0,0),(1,3,0,0),(2,1,0,60),(2,5,2,40),(3,3,1,0),(2,4,0,80)]
shares = [.09,.095,.10,.105,.11,.115,.12,.125,.14]
mb = []; 
for i,(mode,c1,c2,seg) in enumerate(bands):
    ym = 0.20 + 0.078*i; ye = ym - 0.17; yc = (ym - 0.25*ye)/0.75
    mb.append(((-0.20,ye),(-0.05,yc),(1.05,yc),(1.20,ye), 0, 0, -1.0, 150, enc(c1,c2,seg,mode), shares[i]))
# medallions along the lowest band
def cub(p0,p1,p2,p3,t):
    m=1-t; return tuple(m*m*m*p0[i]+3*m*m*t*p1[i]+3*m*t*t*p2[i]+t*t*t*p3[i] for i in range(2))
low = mb[-1]; meds = []
for t in [0.20,0.32,0.44,0.56,0.68,0.80]:
    x,y = cub(low[0],low[1],low[2],low[3],t); meds.append((x, y+0.052, 40, 0, 1.0))
meds += [(0.5,0.115,34,0,0.8),(0.16,0.15,26,4,0.5)]
comp('Maasai', ['#E6E0CC','#D91F1A','#F7801A','#FACC26','#1FA0B8','#1F2966'], mb, 8, orbs=meds, ob=0.13)
# ---- Baobab at sunset ----
# Only the colours below are used: the tree itself is grown in particles.vert (see TREES) and the sky is in glow.frag.
# Sun, horizon, sky, deep sky, silhouette, sparks.
comp('Baobab', ['#FFE9B0','#FF9D2B','#D4560F','#6E230C','#1C0A05','#FFC15A'], [
 ((0.50,1.15),(0.57,0.92),(0.43,0.72),(0.50,0.50), 0, 0,-0.62,430,2,.36),
 ((0.41,0.57),(0.30,0.57),(0.17,0.51),(0.07,0.42), 0, 0,-0.25, 84,3,.09),
 ((0.59,0.57),(0.70,0.57),(0.83,0.51),(0.93,0.42), 0, 0,-0.25, 84,3,.09),
 ((0.45,0.55),(0.36,0.50),(0.27,0.44),(0.20,0.33), 0, 0,-0.25, 66,3,.08),
 ((0.55,0.55),(0.64,0.50),(0.73,0.44),(0.80,0.33), 0, 0,-0.25, 66,3,.08),
 ((0.20,0.33),(0.16,0.28),(0.22,0.24),(0.17,0.18), 0, 0,-0.10, 28,3,.04),
 ((0.80,0.33),(0.84,0.28),(0.78,0.24),(0.83,0.18), 0, 0,-0.10, 28,3,.04),
 ((0.93,0.42),(0.96,0.37),(0.92,0.32),(0.96,0.26), 0, 0,-0.10, 26,3,.04),
 ((-0.10,1.04),(0.30,0.99),(0.70,1.05),(1.10,1.00), 0, 0,-1.0,170,3,.18)], 9,
 orbs=[(0.50,0.33,230,1,10.0),(0.07,0.41,24,4,0.7),(0.93,0.41,24,4,0.7),(0.17,0.17,22,4,0.6),(0.83,0.17,22,4,0.6),(0.96,0.25,16,4,0.4),(0.86,0.64,14,4,0.3),(0.14,0.72,12,4,0.3)], first=1, ob=0.05)
# ---- Lotus ----
def petal(base, tip, bend, w, col, share):
    (bx,by),(tx,ty) = base, tip
    b = (bx+(tx-bx)*0.2+bend*0.5, by+(ty-by)*0.30); c = (bx+(tx-bx)*0.75+bend*0.2, by+(ty-by)*0.78)
    return (base, b, c, tip, 0, 1, -0.12, w, col, share)
comp('Lotus', ['#FFE0E6','#FA8CB8','#D93880','#FFC740','#268C61','#1F8099'], [
 petal((0.5,0.80),(0.50,0.34), 0.00,200,0,.17),
 petal((0.5,0.80),(0.27,0.42),-0.10,190,1,.16),
 petal((0.5,0.80),(0.73,0.42), 0.10,190,1,.16),
 petal((0.5,0.82),(0.07,0.55),-0.18,170,2,.15),
 petal((0.5,0.82),(0.93,0.55), 0.18,170,2,.15),
 ((-0.10,0.98),(0.30,0.92),(0.70,0.95),(1.10,0.90), 0,0,-1.0,180,4,.21)], 10,
 orbs=[(0.50,0.73,56,3,2.5),(0.12,0.90,26,5,0.5),(0.88,0.86,22,5,0.5),(0.30,0.93,18,1,0.3),(0.70,0.96,20,1,0.3),(0.20,0.24,14,1,0.2),(0.80,0.20,12,1,0.2),(0.5,0.12,12,3,0.2)])
# ---- Enso: an ink-brush circle with a gap, a ghost ring and a seal ----
def ring(cx, cy, R, a0deg, sweep, widths, col, shares):
    rx, ry = R/PX, R/PY; segs = len(widths)-1; step = math.radians(sweep)/segs; kap = 4/3*math.tan(step/4)
    out = []
    for i in range(segs):
        t0 = math.radians(a0deg) + step*i; t1 = t0 + step
        P0 = (cx+rx*math.cos(t0), cy+ry*math.sin(t0)); P1 = (cx+rx*math.cos(t1), cy+ry*math.sin(t1))
        T0 = (-rx*math.sin(t0), ry*math.cos(t0)); T1 = (-rx*math.sin(t1), ry*math.cos(t1))
        b = (P0[0]+kap*T0[0], P0[1]+kap*T0[1]); c = (P1[0]-kap*T1[0], P1[1]-kap*T1[1])
        out.append((P0, b, c, P1, 0, 0, -(widths[i+1]/widths[i]), widths[i], col, shares[i]))
    return out
enso = ring(0.5,0.50,390,-60,320,[130,112,88,58,12],0,[.18]*4) + ring(0.5,0.50,300,20,260,[34,30,24,16,6],3,[.07]*4)
comp('Ink circle', ['#F5EDD6','#D9261A','#E6B84D','#A09885','#D9D0BA','#8C8575'], enso, 11,
 orbs=[(0.80,0.83,30,1,2.0),(0.22,0.20,8,0,0.3),(0.30,0.80,6,0,0.2),(0.72,0.18,7,0,0.3),(0.10,0.55,6,2,0.2),(0.9,0.40,6,0,0.2),(0.60,0.92,6,0,0.2),(0.40,0.10,7,0,0.2)])
# ---- Sensu: a folding fan ----
def rib(phi, w, f, col, share, L=1500.0):
    p = (0.5, 1.02); dx = L*math.sin(math.radians(phi))/PX; dy = -L*math.cos(math.radians(phi))/PY
    d = (p[0]+dx, p[1]+dy); b = (p[0]+dx*0.33, p[1]+dy*0.33); c = (p[0]+dx*0.66, p[1]+dy*0.66)
    return (p, b, c, d, 0, 0, -f, w, col, share)
fan = [rib(phi, 12, 19.6, (0 if i%2==0 else 2), .12) for i,phi in enumerate([-54,-36,-18,0,18,36,54])]
fan += [rib(-66, 16, 1.0, 4, .08), rib(66, 16, 1.0, 4, .08)]
comp('Folding fan', ['#F7E3E0','#DE4F86','#C8491C','#571A0E','#17161A','#93BBA0'], fan, 12,
 orbs=[(0.14,0.25,30,1,1.4),(0.86,0.19,17,5,0.8),(0.91,0.42,40,2,1.8),(0.07,0.47,15,0,0.7),
       (0.15,0.78,34,5,1.6),(0.85,0.82,25,1,1.2),(0.58,0.13,10,0,0.5),(0.40,0.90,16,2,0.7)])
def encode(c):
    rnd = random.Random(c['seed']*7919)
    bodies = list(c['bodies'])
    while len(bodies) < NB: bodies.append(((0,0),(0,0),(0,0),(0,0),1,100,1.0,100,0,0.0))
    ba, bc, bp, bcol, bsh = [], [], [], [], []
    for (a,b,cc,d,dr,r0,t,w,col,sh) in bodies:
        ba += [a[0],a[1],b[0],b[1]]; bc += [cc[0],cc[1],d[0],d[1]]
        bp += [dr,r0,t,w]; bcol.append(col); bsh.append(sh)
    assert abs(sum(bsh)-1) < 1e-6, (c['name'], sum(bsh))
    orb, ors = [], []
    if c['orbs']:
        tot = sum(o[4] for o in c['orbs']); acc = 0
        for (x,y,r,slot,wt) in c['orbs']:
            orb += [x,y,r,slot]; acc += wt/tot; ors.append(acc)
        ors[-1] = 1.0
    else:
        for i in range(8):
            r = rnd.uniform(*c['orbR']) if c['name']!='Orrery' else (92 if i==0 else rnd.uniform(28,60))
            orb += [rnd.uniform(0.08,0.92), (rnd.uniform(0.05,0.95) if i else 0.5), r, rnd.choice([0,1,2,3,4,5])]
            ors.append((i+1)/8)
        if c['name']=='Orrery': orb[0]=0.5
    arc1, arc2 = [], []
    for i in range(5):
        arc1 += [rnd.uniform(0.1,0.9), rnd.uniform(0.1,0.9), rnd.uniform(180,340), rnd.uniform(140,320)]
        painted = PAINTED.get(c['name'], 0.0)
        arc2 += [rnd.uniform(-1,1), rnd.uniform(3.2,4.5), rnd.uniform(0,6.28), float(c['first']) if i==0 else (c['ob'] if i==1 else (painted if i==2 else 0.0))]
    pal = sum([hexc(h) for h in c['pal']], [])
    row = ba+bc+bp+bcol+bsh+orb+ors+arc1+arc2+pal
    assert len(row) == 224, len(row)
    return row
out = [encode(c) for c in C]
f = lambda v: ('%.4ff' % v)
java = ['package com.motewind.wallpaper;', '', '/** Generated by gen_murals.py. Per composition: BA, BC, BP (nine bodies), BCOL, BSH, ORB, ORS, ARC1, ARC2, six colours. */',
        'final class Murals {', '    static final String[] NAMES = {' + ', '.join('"%s"' % c['name'] for c in C) + '};', '    static final int COUNT = %d;' % len(C),
        '    static final float[][] DATA = {']
for row in out: java.append('        {' + ', '.join(f(v) for v in row) + '},')
java += ['    };', '}', '']
pathlib.Path('app/java/com/motewind/wallpaper/Murals.java').write_text('\n'.join(java))

SCENES = {'Fire','Tide','Canopy','Dusk','Bloom','Glacier','Orrery','Maasai'}
def to_land(c):
    """Landscape version: scenes simply stretch across the wide canvas; objects keep their shape,
    sit centred at half size, and full-width bands stay full width."""
    if c['name'] == 'Maasai': return c
    if c['name'] in SCENES:
        # Slimmer bodies and smaller spirals: the wide canvas has less height to fill than the phone.
        k = 0.7
        bodies = [(a,b,cc,d,dr, r0*k if t > 0 else r0, t, w*k, col, sh) for (a,b,cc,d,dr,r0,t,w,col,sh) in c['bodies']]
        orbs = [(x,y,r*k,slot,wt) for (x,y,r,slot,wt) in c['orbs']] if c['orbs'] else None
        c2 = dict(c); c2['bodies'] = bodies; c2['orbs'] = orbs; c2['orbR'] = (c['orbR'][0]*k, c['orbR'][1]*k)
        return c2
    u = 0.5; fx = u*1080/2400; fy = u*2400/1080
    P = lambda p: (0.5+(p[0]-0.5)*fx, 0.5+(p[1]-0.5)*fy)
    bodies = []
    for (a,b,cc,d,dr,r0,t,w,col,sh) in c['bodies']:
        if a[0] < 0 and d[0] > 1:
            pts = [(q[0], 0.5+(q[1]-0.5)*fy) for q in (a,b,cc,d)]; w2 = w*0.6
        else:
            pts = [P(q) for q in (a,b,cc,d)]; w2 = w*u
        bodies.append((pts[0],pts[1],pts[2],pts[3],dr, r0*u if t > 0 else r0, t, w2, col, sh))
    orbs = None
    if c['orbs']: orbs = [(P((x,y))[0],P((x,y))[1],r*u,slot,wt) for (x,y,r,slot,wt) in c['orbs']]
    c2 = dict(c); c2['bodies'] = bodies; c2['orbs'] = orbs
    return c2
import json
land_rows = [encode(to_land(c)) for c in C]
rnd_names = [c['name'] for c in C]
pathlib.Path('desktop/web/murals.js').write_text('const MURALS = ' + json.dumps({'names': rnd_names, 'portrait': out, 'landscape': land_rows}, separators=(',',':')) + ';\n')
print('generated', len(C))
