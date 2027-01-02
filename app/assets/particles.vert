#version 300 es
// Each grain is a pure function of (vertex id, loop phase). Everything interactive arrives
// as uniforms computed in Scene.java, so there is still no per-particle state.
precision highp float;
precision highp int;

uniform float uPhase;       // 0..1 over one loop
uniform float uFan;         // 0..1 over the folding fan's 30 second round: one burst of waving, then rest
uniform vec2  uRes;         // surface size in pixels
uniform vec2  uRef;         // composition space: 1080x2400 portrait, 2400x1080 landscape
uniform float uCount;
uniform float uGlow;
uniform float uGrain;       // grain size multiplier
uniform vec3  uPal[6];
uniform vec2  uP[28];       // ribbon control points
uniform float uW[7];
uniform float uSide[7];     // which side of each ribbon carries the lit crest (-1..1)
uniform vec2  uCharge;      // battery level 0..1, strength of the charge colouring 0..1

// Flow engine: each grain's offset from its place (xy) and velocity (zw), fed back every frame.
layout(location = 0) in vec4 aState;
out vec4 vState;
uniform int   uSim;
uniform float uDt;
uniform float uSettle;      // 0..1 at the end of an interaction
uniform vec4  uFinger;      // x, y, parting force, gathering force
uniform highp sampler2D uFlow;

uniform vec4  uTilt;        // fast slosh xy, slow slosh xy
uniform float uScatter;     // 1 = dissolved into the dark, 0 = fully formed (wake, unlock, shape change)
uniform float uBreath;      // 1 = gathered in (inhale)

uniform int   uStyle;       // 0 dust ribbons, 1 ink in water

out vec4 vColor;
out float vSoft;

const vec2 DROP[7] = vec2[7](vec2(0.28,0.64), vec2(0.74,0.42), vec2(0.56,0.80), vec2(0.22,0.38),
                             vec2(0.78,0.70), vec2(0.44,0.52), vec2(0.64,0.26));

// Curl of a few sine waves at unrelated angles: divergence free, with no visible grid.
vec2 curl(vec2 p, float t){
  vec2 v = vec2(0.0);
  float a = t*0.3, f = 1.0;
  for (int i = 0; i < 4; i++) {
    vec2 k = vec2(cos(a), sin(a))*f;
    v += vec2(k.y, -k.x)/f * cos(dot(p, k) + a*5.0 + t);
    a += 2.39996; f *= 1.27;
  }
  return v*0.6;
}

const float TAU = 6.2831853;
const float MOTE = 0.06;      // share of grains that live across the whole screen, edges and corners first
const int NR = 7;
const float SHARE[7] = float[7](0.13, 0.14, 0.17, 0.20, 0.17, 0.14, 0.05);
const float LUM[7]   = float[7](0.46, 0.70, 0.84, 1.00, 0.97, 0.92, 0.66);
const int COLA[7] = int[7](4, 5, 4, 3, 2, 4, 4);
const int COLB[7] = int[7](4, 5, 3, 2, 1, 0, 5);

uint pcg(uint v){ uint s=v*747796405u+2891336453u; uint w=((s>>((s>>28u)+4u))^s)*277803737u; return (w>>22u)^w; }
float rnd(uint a, uint salt){ return float(pcg(a ^ pcg(salt))>>8u)/16777216.0; }
float hash2(ivec2 i){ return rnd(uint(i.x+4096)*8191u+uint(i.y+4096), 77u); }
float vnoise(vec2 p){
  ivec2 i=ivec2(floor(p)); vec2 f=fract(p); f=f*f*(3.0-2.0*f);
  return mix(mix(hash2(i),hash2(i+ivec2(1,0)),f.x), mix(hash2(i+ivec2(0,1)),hash2(i+ivec2(1,1)),f.x), f.y);
}

// ---- Mural style: bold volutes that curl into spirals, glossy orbs, orbit lines, speckle ----
uniform vec4  BA[9], BC[9], BP[9];   // bodies: a,b / c,d control points, then dir, radius, turns, width
uniform float BCOL[9], BSH[9];      // colour code (slot, second slot, pattern cells, mode) and share of grains
uniform vec4  ORB[8];               // x, y, radius, colour slot
uniform float ORS[8];               // cumulative share of the orb grains
uniform vec4  ARC1[5], ARC2[5];     // orbit lines: centre and radii; rotation, span, start

// ---- The baobab: a real branching tree, grown from the grain's own number ----
// ARC2[2].w marks the composition. Lengths are in portrait reference pixels, measured from the foot of the trunk.
const vec2 LIMB_S[7] = vec2[7](vec2(-98,-596), vec2(-76,-626), vec2(-40,-646), vec2(14,-656), vec2(54,-640), vec2(86,-620), vec2(102,-592));
const vec2 LIMB_C[7] = vec2[7](vec2(-246,-718), vec2(-168,-861), vec2(-49,-913), vec2(0,-952), vec2(134,-895), vec2(231,-812), vec2(298,-695));
const vec2 LIMB_E[7] = vec2[7](vec2(-462,-905), vec2(-336,-1121), vec2(-152,-1243), vec2(67,-1285), vec2(260,-1204), vec2(402,-1056), vec2(478,-858));

vec2 quad(vec2 a, vec2 b, vec2 c, float t){ float m = 1.0 - t; return m*m*a + 2.0*m*t*b + t*t*c; }

// One step out along the tree: replace the branch (a, b, c) with one of its children.
void sprout(inout vec2 a, inout vec2 b, inout vec2 c, uint key, int child, int count, float reach){
  float t = 0.30 + 0.70*(float(child) + 0.35 + 0.65*rnd(key, 31u))/float(count);
  t = min(t, 1.0);
  vec2 from = quad(a, b, c, t);
  vec2 along = normalize(mix(b - a, c - b, t));
  float side = (child & 1) == 0 ? 1.0 : -1.0;
  float th = atan(along.y, along.x) + side*(0.40 + 0.65*rnd(key, 32u));
  vec2 dir = normalize(vec2(cos(th), sin(th)) + vec2(0.0, -0.22));
  float len = reach*(0.65 + 0.70*rnd(key, 33u));
  vec2 to = from + dir*len;
  float roof = -1460.0 + to.x*to.x/780.0;            // the flat, wide crown
  if (to.y < roof) to.y = mix(to.y, roof, 0.85);
  a = from; b = from + normalize(along + dir)*len*0.52; c = to;
}

void baobab(uint id, float q, float h1, float h2, float h3, float h5, float h6, float h7, float h8,
            out vec2 pos, out vec3 col, out float light, out float size, out float alpha, out float soft){
  bool wide = uRef.x > uRef.y;
  float u = wide ? 0.58 : 1.0;
  vec2 foot = vec2(uRef.x*0.5, uRef.y*(wide ? 0.88 : 0.79));
  vec3 dark = uPal[4], rim = uPal[2];
  light = 1.0; alpha = 0.97; soft = 0.15;
  vec2 p;
  if (q < 0.34) {                                   // trunk
    float t = h1;
    float w = 134.0 + 92.0*exp(-t*10.0) + 15.0*sin(t*5.2 + 0.6) + 14.0*smoothstep(0.80, 1.0, t);
    float x = h3*2.0 - 1.0;
    p = vec2(x*w + (h5 - 0.5)*5.0, -t*650.0 - (1.0 - x*x)*34.0*t + (h6 - 0.5)*6.0 + 8.0);
    float flute = vnoise(vec2((x*w + 14.0*sin(t*7.0 + x*3.0))*0.055, t*4.0));
    col = mix(dark, uPal[3], smoothstep(0.45, 0.90, flute)*0.55);
    col = mix(col, rim, smoothstep(0.80, 1.0, abs(x))*(0.35 + 0.65*h8)*smoothstep(0.05, 0.4, t));
    size = 3.6 + 2.2*h7;
    if (abs(x) > 0.93) size = 2.6;
  } else if (q < 0.90) {                            // limbs, branches and twigs
    int level = q < 0.52 ? 0 : (q < 0.65 ? 1 : (q < 0.76 ? 2 : 3));
    int k = int(min(h2*7.0, 6.0));
    vec2 a = LIMB_S[k], b = LIMB_C[k], c = LIMB_E[k];
    uint key = uint(k + 11);
    float pick = rnd(id, 41u);
    if (level > 0) { int i = int(pick*6.0); key = pcg(key*31u + uint(i)); sprout(a, b, c, key, i, 6, 250.0); }
    if (level > 1) { int i = int(rnd(id, 42u)*5.0); key = pcg(key*37u + uint(i)); sprout(a, b, c, key, i, 5, 138.0); }
    if (level > 2) { int i = int(rnd(id, 43u)*4.0); key = pcg(key*41u + uint(i)); sprout(a, b, c, key, i, 4, 76.0); }
    float t = h1;
    vec2 at = quad(a, b, c, t);
    vec2 along = normalize(mix(b - a, c - b, t) + 0.001);
    float w = level == 0 ? mix(46.0, 13.0, pow(t, 0.8)) : (level == 1 ? mix(15.0, 6.0, t) : (level == 2 ? mix(6.5, 3.0, t) : mix(3.0, 1.4, t)));
    if (k == 0 || k == 6) w *= level == 0 ? 0.82 : 1.0;
    float x = h3*2.0 - 1.0;
    p = at + vec2(-along.y, along.x)*x*w;
    col = mix(dark, rim, level < 2 ? smoothstep(0.62, 1.0, abs(x))*(0.25 + 0.55*h8) : 0.10*h8);
    size = level == 0 ? 4.6 + 2.2*h7 : (level == 1 ? 3.4 + 1.4*h7 : (level == 2 ? 3.2 : 2.7));
    if (level == 3 && h7 > 0.74) {                  // seed pods and dry leaves at the tips
      p = c + vec2(cos(TAU*h5), sin(TAU*h5)*0.7)*sqrt(h6)*17.0;
      size = 2.6 + 2.2*h8; alpha = 0.85;
    }
  } else if (q < 0.965) {                           // grass, bushes and far-off trees
    if (h2 < 0.55) {
      float x = (h1 - 0.5)*uRef.x/u;
      float depth = pow(h5, 1.6)*250.0;
      float tall = (7.0 + 24.0*rnd(uint(int(h1*260.0)), 51u))*(1.0 + depth/300.0);
      p = vec2(x + h3*h3*tall*0.35*(h6 - 0.5), depth + 10.0 - h3*tall);
      col = dark*0.8; size = 2.8;
    } else {
      int n = int(min((h2 - 0.55)/0.45*7.0, 6.0));
      float where[7] = float[7](-0.44, -0.35, -0.27, 0.25, 0.33, 0.43, 0.48);
      float big[7]   = float[7](1.30, 0.50, 0.35, 0.45, 1.05, 0.75, 0.35);
      float s = big[n], x = where[n]*uRef.x/u;
      bool bush = n == 1 || n == 2 || n == 3 || n == 6;
      if (!bush && h7 < 0.25) {                     // a forked little trunk
        float fork = h1 > 0.55 ? (h5 < 0.5 ? -1.0 : 1.0)*(h1 - 0.55)*46.0 : 0.0;
        p = vec2(x + (fork + (h3 - 0.5)*6.0)*s, -h1*64.0*s + 8.0);
      } else {                                      // ragged crowns made of a few uneven clumps
        int c = int(h5*5.0);
        float cx = (float(c) - 2.0)*(bush ? 11.0 : 22.0) + (rnd(uint(n*7 + c), 61u) - 0.5)*18.0;
        float cy = (rnd(uint(n*7 + c), 62u) - 0.5)*18.0 + (bush ? -8.0 : -70.0) + abs(float(c) - 2.0)*5.0;
        float an = TAU*h3, rr = sqrt(h1);
        p = vec2(x + (cx + cos(an)*rr*20.0)*s, (cy + sin(an)*rr*(bush ? 14.0 : 11.0))*s + 8.0);
      }
      col = dark; size = 2.9;
    }
  } else {                                          // sparks of warm dust rising
    float rise = fract(h2 + uPhase*(1.0 + floor(h7*2.0)));
    p = vec2((h1 - 0.5)*uRef.x/u + sin(TAU*(uPhase + h8))*26.0, 180.0 - rise*1150.0 - h5*160.0);
    col = mix(uPal[5], uPal[0], h6);
    float glow = sin(3.14159*rise);
    size = 2.0 + 2.0*h6*h6; alpha = 0.45*glow*h3*h3; soft = 0.6; light = 1.2;
  }
  pos = foot + p*u;
  size *= max(u, 0.75);
}

// ---- The folding fan: pleated black paper painted with peonies, over carved wooden ribs ----
// ARC2[2].w = 2. Angles are measured from straight up, radii as a share of the fan's length.
const float FAN_A = 1.40;           // half the opening
const float PLEATS = 24.0;
const float ROUND = 30.0;           // seconds at standard speed
const float STROKE = 3.3;           // seconds of each round spent fanning: three strokes
const float STROKES = 3.0;

// Where the wrist is at time t (0..1 through a burst of fanning). Positive tips the top towards the viewer;
// the stroke that way is a little quicker than the way back, and the burst eases in and dies away.
float wrist(float t){
  if (t <= 0.0 || t >= 1.0) return 0.0;
  float a = TAU*STROKES*t;
  return sin(a + 0.35*sin(a))*smoothstep(0.0, 0.22, t)*(1.0 - smoothstep(0.62, 1.0, t));
}
const vec3 PEONY[9] = vec3[9](vec3(-0.80, 0.800, 66.0), vec3(-0.99, 0.735, 44.0), vec3(-0.62, 0.875, 36.0),
    vec3(-0.10, 0.815, 58.0), vec3(0.17, 0.865, 52.0), vec3(0.98, 0.815, 34.0), vec3(1.10, 0.715, 34.0),
    vec3(1.20, 0.840, 26.0), vec3(-1.25, 0.700, 22.0));
const vec4 LEAF[16] = vec4[16](                 // angle, radius, direction, length
    vec4(-1.06, 0.86, 2.5, 46.0), vec4(-0.93, 0.70, 3.9, 40.0), vec4(-0.63, 0.76, -0.4, 52.0), vec4(-0.72, 0.91, 0.9, 36.0),
    vec4(-0.46, 0.84, 0.2, 40.0), vec4(-0.31, 0.90, 2.7, 34.0), vec4(-0.24, 0.76, 3.6, 42.0), vec4(0.04, 0.72, -1.2, 36.0),
    vec4(0.04, 0.93, 1.9, 34.0), vec4(0.34, 0.80, -0.5, 48.0), vec4(0.46, 0.90, 0.6, 32.0), vec4(0.86, 0.72, 3.4, 34.0),
    vec4(0.90, 0.90, 2.2, 34.0), vec4(1.15, 0.77, 0.1, 36.0), vec4(1.23, 0.72, -1.6, 32.0), vec4(-1.28, 0.80, 1.5, 32.0));

vec2 polar(float th, float r){ return vec2(sin(th), -cos(th))*r; }

// A blossom seen face on: returns its colour and whether p is inside it.
bool blossom(vec2 d, float size, float seed, out vec3 col){
  float an = atan(d.y, d.x) + seed, r = length(d)/size;
  float edge = 0.80 + 0.20*abs(cos(an*3.0));
  if (r > edge) return false;
  float ring = fract(r*2.6 - 0.22*abs(cos(an*4.0 + floor(r*2.6)*1.9)));       // layers of petals
  col = mix(uPal[1], uPal[0], smoothstep(0.45, 0.95, ring)*(0.35 + 0.65*r));
  col = mix(col, uPal[1]*0.55, (1.0 - smoothstep(0.0, 0.22, ring))*0.7);
  if (r < 0.24) col = mix(vec3(0.98, 0.78, 0.25), uPal[1]*0.45, step(0.55, vnoise(d*0.35)));
  return true;
}

// Fanning: the fan swings about a level line through the rivet, towards the viewer and away, in depth.
// The left side goes first and the right follows, and the far edge trails the wrist, so the leaf bends
// against the air. p is measured from the rivet; near comes back as how much larger it now looks.
vec2 swing(vec2 p, float R, float secs, out float near, out float tip){
  float reach = clamp(length(p)/R, 0.0, 1.0);
  float across = clamp(p.x/R, -1.0, 1.0)*0.5 + 0.5;
  float t = secs/STROKE - 0.055*across - 0.085*reach*reach;
  float a = 0.22*wrist(t) + 0.030*reach*reach*(wrist(t) - wrist(t - 0.07));
  near = 2.6*R/(2.6*R + p.y*sin(a));
  tip = sin(a)*reach;
  return vec2(p.x, p.y*cos(a))*near;
}

void fan(uint id_, float q, float h1, float h2, float h3, float h4, float h5, float h6, float h7, float h8,
         out vec2 pos, out vec3 col, out float light, out float size, out float alpha, out float soft){
  bool wide = uRef.x > uRef.y;
  float R = wide ? uRef.y*0.70 : uRef.x*0.500;
  vec2 pivot = vec2(uRef.x*0.5, uRef.y*(wide ? 0.80 : 0.64));
  light = 0.80; alpha = 0.97; soft = 0.12; size = 3.5 + 1.2*h7;
  vec2 p;
  if (q < 0.52) {                                   // the painted leaf
    float th = (h1*2.0 - 1.0)*FAN_A;
    float seg = (th + FAN_A)/(2.0*FAN_A)*PLEATS;
    float fold = abs(fract(seg) - 0.5)*2.0;         // 0 mid-panel, 1 at a crease
    float r1 = 1.0 - 0.016*fold;
    float r = sqrt(mix(0.605*0.605, r1*r1, h2));
    p = polar(th, r*R);
    col = mix(uPal[4], uPal[4] + vec3(0.13, 0.13, 0.15), fract(seg) < 0.5 ? 0.15 + 0.35*fract(seg) : 0.75 - 0.4*fract(seg));
    float shade = fract(seg) < 0.5 ? 1.08 : 0.82;
    bool painted = false;
    for (int i = 0; i < 16; i++) {
      vec2 d = p - polar(LEAF[i].x, LEAF[i].y*R);
      vec2 ax = vec2(cos(LEAF[i].z), sin(LEAF[i].z));
      float len = LEAF[i].w*R/540.0;
      vec2 l = vec2(dot(d, ax)/len, dot(d, vec2(-ax.y, ax.x))/(len*0.42));
      if (l.x*l.x + l.y*l.y*(1.0 + 0.8*max(l.x, 0.0)) < 1.0) {
        col = mix(uPal[5]*0.62, uPal[5], smoothstep(-0.8, 0.9, l.x));
        if (abs(l.y) < 0.10) col = uPal[0]*0.85;
        painted = true;
      }
    }
    for (int i = 0; i < 9; i++) {
      vec3 bc;
      if (blossom(p - polar(PEONY[i].x, PEONY[i].y*R), PEONY[i].z*1.34*R/540.0, float(i)*1.7, bc)) { col = bc; painted = true; }
    }
    if (!painted) {                                 // sprays of small white buds around the blossoms
      float near = 1e4;
      for (int i = 0; i < 9; i++) near = min(near, length(p - polar(PEONY[i].x, PEONY[i].y*R)) - PEONY[i].z*1.34*R/540.0);
      vec2 w = p + 15.0*vec2(vnoise(p*0.045), vnoise(p*0.045 + 31.0));     // bent, so no grid shows
      vec2 cell = floor(w/15.0);
      vec2 c = (cell + 0.2 + 0.6*vec2(rnd(uint(cell.x + 500.0), uint(cell.y + 500.0)), rnd(uint(cell.y + 900.0), uint(cell.x + 900.0))))*15.0;
      float k = rnd(uint(cell.x + 1300.0), uint(cell.y + 700.0));
      float spray = (1.0 - smoothstep(20.0, 85.0, near))*0.55 + 0.25*step(0.70, vnoise(p*0.022 + 4.0));
      if (k < spray && length(w - c) < 2.0 + 5.0*rnd(uint(cell.y + 1700.0), uint(cell.x + 300.0)))
        col = mix(uPal[0], k < spray*0.4 ? uPal[5] : uPal[1], k < spray*0.6 ? 0.55 : 0.0)*0.95;
    }
    col *= shade;
    if (r > r1 - 0.012) col = mix(col, uPal[0], 0.38);   // a pale edge, so black paper reads on black
  } else if (q < 0.78) {                            // carved ribs
    float i = floor(h1*PLEATS);
    float th = ((i + 0.5)/PLEATS*2.0 - 1.0)*FAN_A;
    float r = mix(0.04, 0.61, h2);
    float half_ = mix(7.0, 15.0, smoothstep(0.08, 0.60, r))*R/540.0;
    float x = h3*2.0 - 1.0;
    // Fretwork: slots and diamonds cut out of each rib, drawn by moving those grains to the rib's edges.
    float slot = step(0.20, r)*step(r, 0.575);
    float cut = 0.55*abs(sin(r*74.0))*slot;
    if (abs(x) < cut) x = sign(x)*(cut + abs(x)*(1.0 - cut));
    vec2 across = vec2(cos(th), sin(th));
    p = polar(th, r*R) + across*x*half_;
    col = mix(uPal[2], uPal[3], 0.15 + 0.55*smoothstep(0.45, 1.0, abs(x)) + 0.25*step(0.5, fract(i*0.5)));
    col = mix(col, uPal[2]*1.25, smoothstep(0.5, 0.0, abs(x + 0.35))*0.4);
    float a = floor((th + FAN_A)/0.115);
    for (int k = 0; k < 2; k++) {                   // two garlands of small blossoms painted across the ribs
      float ga = (a + float(k)*0.5 + 0.25)*0.115 - FAN_A;
      float gr = k == 0 ? 0.455 + 0.035*sin(ga*7.0) : 0.575 + 0.012*sin(ga*11.0);
      vec2 d = p - polar(ga, gr*R);
      float s = (k == 0 ? 15.0 : 10.0)*(0.7 + 0.6*vnoise(vec2(a*3.1, float(k))))*R/540.0;
      vec3 bc;
      if (blossom(d, s, a, bc)) col = mix(bc, uPal[0], 0.45);
    }
  } else if (q < 0.835) {                           // the two thick guard sticks
    float side = h1 < 0.72 ? 1.0 : -1.0;
    float th = side*(FAN_A + 0.028);
    float r = mix(0.02, 1.0, h2);
    float x = h3*2.0 - 1.0;
    p = polar(th, r*R) + vec2(cos(th), sin(th))*x*mix(12.0, 17.0, r)*R/540.0;
    col = mix(uPal[2], uPal[3], 0.20 + 0.6*smoothstep(0.4, 1.0, abs(x)));
    float k = floor(r*13.0);
    vec3 bc;
    if (r > 0.30 && blossom(p - polar(th, (k + 0.5)/13.0*R), (9.0 + 6.0*vnoise(vec2(k, 2.0)))*R/540.0, k, bc)) col = mix(bc, uPal[0], 0.4);
  } else if (q < 0.847) {                           // rivet
    float an = TAU*h3, rr = sqrt(h1);
    p = vec2(cos(an), sin(an))*rr*0.062*R;
    col = mix(uPal[3]*1.5, uPal[3]*0.5, smoothstep(0.2, 1.0, rr));
    if (length(p + vec2(0.012*R)) < 0.014*R) col = uPal[0];
  } else if (q < 0.912) {
    // Dust that has settled on the fan. A stroke throws it off, then it is on its own: thrown from where
    // it lay, slowed by the air, pulled down, and left wherever it comes to rest, on the fan or below it.
    // Closed form, so it needs no stored state. Fresh dust gathers on the leaf during the long rest.
    float th = (h1*2.0 - 1.0)*1.36;
    float reach = sqrt(mix(0.09, 0.99, h2));
    vec2 home = polar(th, reach*R);
    float across = clamp(home.x/R, -1.0, 1.0)*0.5 + 0.5;
    float stroke = h8 < 0.55 ? 0.0 : (h8 < 0.88 ? 1.0 : 2.0);
    // It leaves as the leaf sweeps away from the viewer, each side and radius in its turn.
    float go = ((stroke + 0.5)/STROKES + 0.05*rnd(id_, 71u) + 0.055*across + 0.085*reach*reach)*STROKE;
    float now = fract(uFan)*ROUND, age = now - go;
    float fresh = 12.0 + 9.0*rnd(id_, 75u);         // when new dust takes this grain's place
    float there = 1.0, near = 1.0, tip = 0.0;
    if (age < 0.0 || age > fresh) {
      p = swing(home, R, now, near, tip);
      if (age > fresh) there = smoothstep(fresh, fresh + 3.0, age);
    } else {
      float n0, t0;
      vec2 from = swing(home, R, go, n0, t0);
      vec2 v = vec2(from.x/R*260.0 + (rnd(id_, 72u)*2.0 - 1.0)*330.0,
                    -(180.0 + 820.0*h7*h7)*(0.45 + 0.55*reach)*(stroke > 1.5 ? 0.6 : 1.0));
      float c = 1.3 + 0.8*h3;                       // air drag
      float vt = 90.0 + 130.0*h5;                   // the fastest it can fall
      float apex = log((vt - v.y)/vt)/c;
      float top = from.y + vt*apex + (v.y - vt)*(1.0 - exp(-c*apex))/c;
      float ground = 300.0 + 320.0*(rnd(id_, 73u) + rnd(id_, 76u) - 1.0);   // thickest in the middle, no hard edge
      float xEnd = from.x + v.x/c;
      if (h6 < 0.45 && abs(xEnd) < 0.96*R) {        // comes down over the fan, and some of it stays there
        float k = rnd(id_, 74u);
        float onFan = -sqrt(R*R - xEnd*xEnd) + k*k*0.35*R;
        if (onFan > top) ground = onFan;
      }
      float lo = apex, hi = apex + 24.0;
      for (int i = 0; i < 14; i++) {
        float m = 0.5*(lo + hi);
        if (from.y + vt*m + (v.y - vt)*(1.0 - exp(-c*m))/c < ground) lo = m; else hi = m;
      }
      float t = min(age, hi);
      float run = (1.0 - exp(-c*t))/c;
      p = vec2(from.x + v.x*run + sin(t*(2.0 + 2.0*h6) + h5*TAU)*14.0*min(t, 1.0), from.y + vt*t + (v.y - vt)*run);
      there = 1.0 - smoothstep(fresh - 3.0, fresh, age);
      if (rnd(id_, 77u) < 0.36) {
        float e1 = rnd(id_, 78u), e2 = rnd(id_, 79u);
        float sx = rnd(id_, 80u) < 0.85 ? sign(from.x + 0.001) : -sign(from.x + 0.001);
        vec2 edge = rnd(id_, 81u) < 0.72
            ? vec2(sx*(uRef.x*0.5 - 8.0 - 150.0*e1*e1), mix(-0.60, 0.28, e2)*uRef.y)      // the two sides
            : vec2((e2*2.0 - 1.0)*uRef.x*0.5, -pivot.y + 20.0 + 230.0*e1*e1);            // the top
        float gone = 1.0 - exp(-age*(0.45 + 0.75*h3));                                  // quick off the leaf, then slowing
        vec2 bow = vec2(sx*110.0*h5, -150.0*h7)*sin(3.14159*gone);
        vec2 bob = vec2(sin(age*(0.7 + h6) + h5*TAU), cos(age*(0.5 + h5) + h6*TAU))*18.0*min(age*0.3, 1.0);
        p = mix(from, edge, gone) + bow + bob;
      }
    }
    col = mix(uPal[0], vec3(0.80, 0.64, 0.52), 0.35 + 0.65*h6);
    size = (1.7 + 2.0*h3*h3)*near;
    light = 0.80 + 0.30*h7;
    // Barely there while it lies on the leaf; it shows once it is in the air.
    float aloft = age < 0.0 || age > fresh ? 0.0 : smoothstep(0.0, 0.35, age);
    alpha = mix(0.20, 0.68, aloft)*there; soft = 0.28;
  } else if (q < 0.945) {                           // glossy beads hanging in the room, as in the other murals
    float xo = (q - 0.912)/0.033; int o = 0;
    while (o < 7 && xo > ORS[o]) o++;
    vec4 O = ORB[o];
    float rad = O.z*min(uRef.x, uRef.y)/1080.0;
    float rho = sqrt(h1), an = TAU*h2;
    vec2 dd = vec2(cos(an), sin(an))*rho;
    p = O.xy*uRef + 22.0*vec2(sin(TAU*uPhase + float(o)), cos(TAU*uPhase + float(o)*1.7)) + dd*rad - pivot;
    vec3 n = vec3(dd, sqrt(max(1.0 - rho*rho, 0.0)));
    float l = clamp(dot(n, normalize(vec3(-0.5, -0.6, 0.62))), 0.0, 1.0);
    col = uPal[int(O.w + 0.5)];
    light = 0.22 + 1.05*l*l;
    size = 2.0 + 1.0*h6; alpha = 0.97; soft = 0.2;
  } else if (q < 0.960) {                           // thin orbit lines with a light running along each
    int a = min(int((q - 0.945)/0.015*5.0), 4);
    vec4 E = ARC1[a], F = ARC2[a];
    float k = min(uRef.x, uRef.y)/1080.0;
    float th = F.z + F.y*h1;
    vec2 e = vec2(cos(th)*E.z, sin(th)*E.w)*k;
    p = E.xy*uRef + mat2(cos(F.x), sin(F.x), -sin(F.x), cos(F.x))*e + (vec2(h5, h6) - 0.5)*2.0 - pivot;
    float dth = th - (F.z + F.y*fract(uPhase + float(a)*0.21));
    float bead = exp(-dth*dth/0.004);
    col = uPal[5];
    light = 0.30 + 1.5*bead;
    size = 1.5 + 2.5*bead; alpha = 0.45 + 0.5*bead; soft = 0.5;
  } else {                                          // dust adrift in the whole room, twinkling
    float tw = 0.5 + 0.5*sin(TAU*(floor(1.0 + h7*2.0)*uPhase + h8));
    float ang = TAU*(floor(1.0 + h5*2.0)*uPhase + h6);
    p = vec2(h1, h3)*uRef + vec2(cos(ang), sin(ang))*(8.0 + 22.0*h5) - pivot;
    float c = rnd(id_, 82u);
    col = c < 0.4 ? uPal[0] : (c < 0.65 ? uPal[1] : (c < 0.85 ? uPal[5] : vec3(0.95, 0.70, 0.40)));
    light = 0.30 + 0.9*tw*h2;
    size = 1.5 + 2.2*h4*h4; alpha = 0.8; soft = 0.3;
  }
  if (q < 0.847) {
    float near, tip;
    p = swing(p, R, fract(uFan)*ROUND, near, tip);
    size *= near;
    col *= 1.0 - 0.38*tip;                          // tipped away it catches the light, towards you it shades
  }
  pos = pivot + p;
}

vec2 bodyAt(int k, float s){
  vec4 A = BA[k], C = BC[k], P = BP[k];
  vec2 a = A.xy*uRef, b = A.zw*uRef, c = C.xy*uRef, d = C.zw*uRef;
  float sw = TAU*(uPhase + float(k)*0.17);
  vec2 sway = vec2(sin(sw), cos(sw + 1.3))*18.0;
  b += sway; c -= sway;
  const float SPLIT = 0.62;
  float split = P.z > 0.01 ? SPLIT : 1.0;        // no spiral when turns is zero or less
  if (s <= split) {
    float x = s/split, m = 1.0 - x;
    return m*m*m*a + 3.0*m*m*x*b + 3.0*m*x*x*c + x*x*x*d;
  }
  vec2 tg = normalize(d - c);
  vec2 nr = vec2(-tg.y, tg.x);
  float r0 = P.y*min(uRef.x, uRef.y)/1080.0;
  vec2 ctr = d + P.x*r0*nr;
  float ph = (s - SPLIT)/(1.0 - SPLIT);
  float th = atan(d.y - ctr.y, d.x - ctr.x) + P.x*ph*P.z*TAU*(1.0 + 0.10*sin(TAU*uPhase + float(k)));
  return ctr + r0*(1.0 - 0.88*ph)*vec2(cos(th), sin(th));
}

void main(){
  uint id = uint(gl_VertexID);
  float q = (float(gl_VertexID)+0.5)/uCount;
  bool mote = uStyle == 0 && q > 1.0 - MOTE;
  float qq = uStyle == 0 ? min(q/(1.0 - MOTE), 1.0) : q;
  int r = 0; float acc = SHARE[0];
  while (r < NR-1 && qq > acc) { r++; acc += SHARE[r]; }
  float fr = float(r);

  float h1=rnd(id,1u), h2=rnd(id,2u), h3=rnd(id,3u), h4=rnd(id,4u),
        h5=rnd(id,5u), h6=rnd(id,6u), h7=rnd(id,7u), h8=rnd(id,8u);
  bool spray  = h4 < 0.10;
  bool strand = h4 > 0.46;                 // fine filaments that give the silk
  bool glint  = h4 > 0.997 && !mote && uStyle < 2;

  float life = fract(uPhase + h2);
  float fade = smoothstep(0.0,0.18,life)*(1.0-smoothstep(0.82,1.0,life));
  float s0 = h1*1.12 - 0.06;
  float s = s0 + (life-0.5)*(0.07+0.09*h5);

  float t=s, m=1.0-t;
  vec2 a=uP[r*4], b=uP[r*4+1], c=uP[r*4+2], d=uP[r*4+3];
  vec2 pos = m*m*m*a + 3.0*m*m*t*b + 3.0*m*t*t*c + t*t*t*d;
  vec2 tang = normalize(3.0*m*m*(b-a) + 6.0*m*t*(c-b) + 3.0*t*t*(d-c));
  vec2 nor = vec2(-tang.y, tang.x);

  float taper = (0.45 + 0.55*sin(3.14159*clamp(s*0.9+0.05,0.0,1.0))) * (1.0 - 0.62*smoothstep(0.72,1.04,s));
  float w = uW[r]*taper*(0.70 + 0.62*vnoise(vec2(s*4.0, fr*9.1)));

  float u = pow(h3, 1.35)*2.0 - 1.0;
  if (strand) {
    float lane = floor(h3*22.0);
    float lh = hash2(ivec2(int(lane), r));
    u = pow((lane + lh)/22.0, 1.35)*2.0 - 1.0;
    u += (vnoise(vec2(s*5.5 + lh*9.0, lane*3.7 + fr)) - 0.5)*0.22 + (h6-0.5)*0.035*(1.0+2.0*h5);
  } else {
    u += (vnoise(vec2(s*19.0, fr*3.7))-0.5)*0.30;
    u += (h6-0.5)*(h6-0.5)*(h6-0.5)*1.8;
  }
  if (spray) u = (h3-0.5)*3.6 + (h6-0.5);

  float tip = smoothstep(0.80,1.07,s + (vnoise(vec2(u*4.0, fr*11.0))-0.5)*0.22);
  float wave  = sin(TAU*(1.7*s - 1.0*uPhase) + fr*1.7);
  float wave2 = sin(TAU*(4.0*s - 2.0*uPhase) + u*1.6 + fr);
  pos += nor*uSide[r]*(u*w + wave*w*0.15 + wave2*w*0.045);
  pos += (nor*(h6-0.5)*150.0 + tang*h5*90.0) * tip*tip;

  float n = 1.0 + floor(h7*2.0);
  float ang = TAU*(n*uPhase + h8);
  pos += vec2(cos(ang), sin(ang+h5*TAU)) * (strand ? 1.2 + 2.0*h5 : 2.0 + 9.0*h5*h5) * (spray?2.5:1.0);

  // Small wisps lift off and settle back.
  float cell = floor(s0*13.0);
  uint key = uint(r*97) + uint(int(cell)+8);
  float k1=rnd(key,21u), k2=rnd(key,22u), k3=rnd(key,23u);
  float cyc = fract(uPhase + k1);
  float e = smoothstep(0.0,0.48,cyc)*(1.0-smoothstep(0.52,1.0,cyc));
  float near = 1.0 - abs(fract(s0*13.0)-0.5)*2.0;
  float lift = (k2 < 0.55 && h7 < near*0.45 && u > -0.15) ? e : 0.0;
  vec2 cloud = vec2(cos(TAU*h8 + TAU*uPhase), sin(TAU*h8 + TAU*uPhase)) * sqrt(h5);
  pos += lift*(nor*uSide[r]*(k3<0.7?1.0:-1.0)*(50.0+130.0*k3) + tang*(k1-0.5)*110.0 + cloud*(25.0+60.0*h6));

  vec3 mCol = vec3(0.0); float mLight = 1.0, mSize = 2.0, mAlpha = 1.0, mSoft = 0.15; bool mAdd = false;
  if (uStyle == 2 && ARC2[2].w > 1.5) {
    fan(id, q, h1, h2, h3, h4, h5, h6, h7, h8, pos, mCol, mLight, mSize, mAlpha, mSoft);
  } else if (uStyle == 2 && ARC2[2].w > 0.5) {
    baobab(id, q, h1, h2, h3, h5, h6, h7, h8, pos, mCol, mLight, mSize, mAlpha, mSoft);
  } else if (uStyle == 2) {
    float obst = ARC2[1].w;                       // a composition can give its orbs a bigger share
    float BODYF = 0.84 - obst, ORBF = 0.05 + obst;
    const float ARCF = 0.03;
    float qv = q;
    if (ARC2[0].w > 0.5) qv = q < ORBF ? BODYF + q : (q < ORBF + BODYF ? q - ORBF : q);   // orbs behind the bodies
    if (qv < BODYF) {
      float x = qv/BODYF; int k = 0; float acc = BSH[0];
      while (k < 8 && x > acc) { k++; acc += BSH[k]; }
      vec4 P = BP[k];
      float vv = BCOL[k];
      int mode = int(floor(vv/4096.0)); vv -= 4096.0*float(mode);
      int seg = int(floor(vv/64.0)); vv -= 64.0*float(seg);
      int c2 = int(floor(vv/8.0)); int c1 = int(vv - 8.0*float(c2) + 0.5);
      bool bead = mode >= 1;
      float sm = bead ? h1 : clamp(h1 + 0.025*(h5 - 0.5)*sin(TAU*(uPhase + h2)), 0.0, 0.995);
      float uu = h3*2.0 - 1.0;
      float rowf = 0.0;
      if (bead) {
        // Beads sit on a grid of rows along the band, every other row shifted half a bead.
        vec4 A4 = BA[k], C4 = BC[k];
        float Lp = (length((A4.zw - A4.xy)*uRef) + length((C4.xy - A4.zw)*uRef) + length((C4.zw - C4.xy)*uRef))*0.92;
        float nrows = max(floor(P.w*2.0/9.0), 1.0);
        rowf = floor(min(h3, 0.9999)*nrows);
        float stag = mod(rowf, 2.0);
        float nb = max(floor(Lp/9.0), 1.0);
        sm = clamp((floor(h1*nb - 0.5*stag) + 0.5*stag + 0.5)/nb, 0.0, 0.995);
        uu = (rowf + 0.5)/nrows*2.0 - 1.0;
      }
      vec2 p0 = bodyAt(k, sm);
      vec2 tg2 = normalize(bodyAt(k, min(sm + 0.004, 0.999)) - p0);
      vec2 nr2 = vec2(-tg2.y, tg2.x);
      float lens = 0.22 + 0.78*pow(sin(3.14159*clamp(sm*0.97 + 0.015, 0.0, 1.0)), 0.7);
      float wn = 0.85 + 0.30*vnoise(vec2(sm*5.0, float(k)*7.3));
      float wt;
      if (P.z > 0.01) wt = P.w*lens*(1.0 - 0.55*smoothstep(0.62, 1.0, sm))*wn;
      else wt = P.w*mix(1.0, clamp(-P.z, 0.05, 30.0), sm)*(P.y > 0.5 ? lens : 1.0)*(bead ? 1.0 : wn);
      int ci = c1;
      if (mode == 2) { int pc = int(floor(sm*float(max(seg, 1)))); ci = ((pc + int(rowf)/3) & 1) == 0 ? c1 : c2; }
      else if (mode == 3) { ci = ((int(rowf)/3) & 1) == 0 ? c1 : c2; }
      mCol = uPal[ci];
      if (bead) {
        vec2 j = (vec2(h5, h6) - 0.5)*4.4;
        pos = p0 + nr2*(uu*wt) + j;
        float hl = clamp(0.5 - 0.09*(j.x + j.y), 0.0, 1.0);
        mLight = (0.58 + 0.55*hl)*(1.0 - 0.4*smoothstep(1.6, 2.2, length(j)));
        mSize = 4.0; mAlpha = 0.97; mSoft = 0.1;
      } else {
        bool onLane = h4 > 0.6;
        if (onLane) {
          float lane = floor(h3*14.0);
          uu = (lane + hash2(ivec2(int(lane), k)))/14.0*2.0 - 1.0 + (h7 - 0.5)*0.015;
        }
        float wav = sin(TAU*(2.0*sm - uPhase) + float(k)*1.9);
        float edgeM = smoothstep(0.80, 1.0, abs(uu));
        pos = p0 + nr2*(uu*wt + wav*wt*0.06) + (tg2*(h5 - 0.5) + nr2*(h6 - 0.5))*(2.0 + 10.0*edgeM);
        mLight = (0.78 + 0.22*vnoise(vec2(uu*6.0, sm*9.0 + float(k)))) * (1.0 - 0.82*edgeM)
               * (onLane ? 0.80 : 1.0) + 0.26*smoothstep(0.2, -0.8, uu)*(1.0 - edgeM);
        mSize = 2.6 + 1.6*h6*h6; mAlpha = 0.97; mSoft = 0.15;
      }
    } else if (qv < BODYF + ORBF) {
      float xo = (qv - BODYF)/ORBF; int o = 0;
      while (o < 7 && xo > ORS[o]) o++;
      vec4 O = ORB[o];
      float R = O.z*min(uRef.x, uRef.y)/1080.0;
      vec2 c = O.xy*uRef + 22.0*vec2(sin(TAU*uPhase + float(o)), cos(TAU*uPhase + float(o)*1.7));
      float rho = sqrt(h1), an = TAU*h2;
      vec2 dd = vec2(cos(an), sin(an))*rho;
      pos = c + dd*R;
      vec3 n = vec3(dd, sqrt(max(1.0 - rho*rho, 0.0)));
      float l = clamp(dot(n, normalize(vec3(-0.5, -0.6, 0.62))), 0.0, 1.0);
      mCol = uPal[int(O.w + 0.5)];
      mLight = 0.22 + 1.05*l*l;
      if ((o & 1) == 1 && rho < 0.5 && O.z < 100.0 && obst < 0.01) mLight *= 0.12;
      if (O.z >= 100.0) mLight = 0.85 + 0.35*l;      // big orbs are flat suns, not glossy balls
      mSize = 2.0 + 1.0*h6; mAlpha = 0.97; mSoft = 0.2;
    } else if (qv < BODYF + ORBF + ARCF) {
      int a = min(int((qv - BODYF - ORBF)/ARCF*5.0), 4);
      vec4 E = ARC1[a], F = ARC2[a];
      float R = min(uRef.x, uRef.y)/1080.0;
      float th = F.z + F.y*h1;
      vec2 e = vec2(cos(th)*E.z, sin(th)*E.w)*R;
      pos = E.xy*uRef + mat2(cos(F.x), sin(F.x), -sin(F.x), cos(F.x))*e + (vec2(h5, h6) - 0.5)*2.0;
      float dth = th - (F.z + F.y*fract(uPhase + float(a)*0.21));
      float bead2 = exp(-dth*dth/0.004);
      mCol = uPal[5];
      mLight = 0.30 + 1.5*bead2;
      mSize = 1.5 + 2.5*bead2; mAlpha = 0.45 + 0.5*bead2; mSoft = 0.5;
    } else {
      float tw = 0.5 + 0.5*sin(TAU*(floor(1.0 + h7*2.0)*uPhase + h8));
      float ang = TAU*(floor(1.0 + h5*2.0)*uPhase + h6);
      pos = vec2(h1, h3)*uRef + vec2(cos(ang), sin(ang))*(6.0 + 14.0*h5);
      int ci = int(h4*4.0);
      mCol = uPal[ci == 0 ? 1 : (ci == 1 ? 2 : (ci == 2 ? 3 : 0))];
      mLight = 0.25 + 0.9*tw*h8;
      mSize = 1.5 + 2.0*h6*h6; mAlpha = 0.8; mSoft = 0.3;
    }
  }

  float inkFade = 1.0, inkRad = 0.0, inkAge = 0.0;
  if (uStyle == 1) {
    inkAge = fract(uPhase + fr*0.1429 + 0.09*h2);
    // A drop: thin shells of pigment that sink, roll up into a mushroom and fray.
    float shell = floor(h3*5.0);
    inkRad = (shell + 0.55 + (h6-0.5)*0.55*(0.3+h7))/5.0;
    float ang = TAU*h1;
    float spread = 1.0 - exp(-inkAge*2.8);
    vec2 q = vec2(cos(ang), sin(ang))*inkRad*(35.0 + 150.0*spread);
    float seed = fr*2.37;
    q.y += 150.0*spread*(1.0 - 0.6*inkRad);
    for (int j = 0; j < 2; j++) {
      float side = j == 0 ? -1.0 : 1.0;
      vec2 c = vec2(side*(45.0 + 75.0*spread), 150.0*spread + 25.0*sin(seed*3.0 + side));
      vec2 d = q - c;
      float th = -side*7.0*spread*exp(-dot(d,d)/(105.0*105.0));
      q = c + mat2(cos(th), sin(th), -sin(th), cos(th))*d;
    }
    q += curl(q*0.011 + seed, inkAge*1.4 + seed)*spread*70.0;
    q += curl(q*0.024 - seed, inkAge*2.0)*spread*(0.35 + inkAge)*38.0;
    q += curl(q*0.055 + seed*1.9, inkAge*2.6)*inkAge*16.0;
    q += vec2(h8-0.5, h4-0.5)*(5.0 + 22.0*inkAge*inkAge);
    float lean = sin(seed*4.1)*0.9;                       // each drop falls its own way
    q = mat2(cos(lean), sin(lean), -sin(lean), cos(lean))*q*(1.05 + 0.55*fract(seed*0.71));
    pos = DROP[r]*uRef + q;
    inkFade = smoothstep(0.0, 0.07, inkAge)*(1.0 - smoothstep(0.55, 1.0, inkAge));
  }

  // Motes: a thin, dim scatter over the whole screen, crowded toward the edges and corners.
  // Each drifts on a small closed orbit that repeats exactly once or twice per loop.
  if (mote) {
    vec2 v = vec2(h1, h3)*2.0 - 1.0;
    v = sign(v)*pow(abs(v), vec2(0.55));
    float ang = TAU*(floor(1.0 + h7*2.0)*uPhase + h8);
    pos = uRef*(0.5 + 0.5*v*1.03) + vec2(cos(ang), sin(ang + h5*TAU))*(14.0 + 46.0*h5);
  }

  float spark = 0.0;

  // Flow engine. The grain rides the current, feels the finger, and a soft critically damped
  // spring brings it home. Light grains come back last.
  vState = vec4(0.0);
  if (uSim == 1) {
    vec2 off = aState.xy, vel = aState.zw;
    vec2 at = pos + off;
    vec2 flow = texture(uFlow, at / uRef).xy;
    float k = mix(1.6, 6.5, h5*h5);
    float drag = 2.0*sqrt(k)*1.1;
    float grip = (r == 0) ? 0.55 : mix(0.65, 1.15, h6);
    vec2 acc = -k*off - drag*vel + flow*grip*drag*1.15;
    vec2 rel = at - uFinger.xy;
    float d = length(rel);
    vec2 dir = d > 1.0 ? rel/d : vec2(cos(TAU*h8), sin(TAU*h8));
    acc += dir * uFinger.z * 2600.0*(0.35+h7) * exp(-d*d/(85.0*85.0));
    float g = uFinger.w * exp(-d*d/(250.0*250.0));
    vec2 tangent = vec2(-dir.y, dir.x);
    acc += g * (-dir*(d - 15.0 - 190.0*h7*h7)*3.6 + tangent*(260.0 + 520.0*h5) - vel*1.3);
    vel += acc*uDt;
    off += vel*uDt;
    float far = length(off);
    if (far > 420.0) off *= 420.0/far;
    float rest = exp(-uDt*uSettle*uSettle*5.0);
    off *= rest;
    vel *= rest;
    vState = vec4(off, vel);
    pos += off;
    spark += min(length(vel)/1400.0, 0.35) + g*0.06;
  }

  // Tilt: grains slide downhill, the light ones further, and bunch toward the low side.
  // Each ribbon moves as one body so its threads stay crisp; only spray runs ahead.
  vec2 slosh = mix(uTilt.zw, uTilt.xy, fract(fr*0.37 + 0.2));
  float lean = length(slosh);
  if (lean > 0.0005) {
    vec2 dn = slosh/lean;
    pos += slosh*(110.0 + 26.0*fr + 24.0*h5) * (spray ? 2.0 : 1.0);
    float along = dot(pos - uRef*0.5, dn);
    float edge = 0.5*(abs(dn.x)*uRef.x + abs(dn.y)*uRef.y);
    pos += dn*max(edge - along, 0.0)*lean*0.11;
  }

  // Breathing: everything draws into a slow turning cloud, then lets go.
  if (uBreath > 0.0) {
    vec2 rel = pos - uRef*0.5;
    float th = uBreath*(0.35 + 0.5*h5);
    rel = mat2(cos(th), sin(th), -sin(th), cos(th))*rel;
    pos = uRef*0.5 + rel*(1.0 - uBreath*(0.38 + 0.30*h7));
  }

  // Entry and exit. Every grain has its own moment, decided by a slow patchy field, so dust
  // condenses out of the dark in drifting clouds instead of arriving as finished shapes.
  float lp = 1.0;
  if (uScatter > 0.0) {
    float patchy = vnoise(pos*0.0042 + vec2(fr*3.1, 7.0));
    float delay = clamp(0.55*patchy + 0.45*h5, 0.0, 1.0);
    lp = clamp(((1.0 - uScatter) - 0.62*delay)/0.38, 0.0, 1.0);
    float away = 1.0 - lp;
    away = away*away*sqrt(away);
    vec2 drift = curl(pos*0.0055 + fr*1.7, 0.7)*0.9 + vec2(cos(TAU*h8), sin(TAU*h8))*0.4;
    pos += drift*away*(70.0 + 420.0*h5*h5);
  }

  float crest = 1.0 - smoothstep(-0.75, 0.95, u);
  float fold  = 0.70 + 0.60*vnoise(vec2(u*3.2 + fr*5.0, s*3.0));
  float streak= 0.78 + 0.44*vnoise(vec2(u*13.0, s*4.0 + fr));
  float light = (0.40 + 0.86*crest) * fold * streak * (1.0 + 0.18*wave) * (0.66+0.68*h8);
  float rim = smoothstep(-1.12,-0.9,u)*(1.0-smoothstep(-0.9,-0.6,u));
  light += rim*0.34;

  float mixv = smoothstep(0.15,0.85, s + (vnoise(vec2(s*4.0,u*2.0+fr))-0.5)*0.8);
  vec3 col = mix(uPal[COLA[r]], uPal[COLB[r]], mixv);
  col = mix(col, uPal[0], rim*0.35);

  // Charging: colour rises to the battery level; above it the dust waits in pale silver.
  if (uCharge.y > 0.001) {
    float level = uRef.y*(1.02 - 1.04*uCharge.x)
                + 38.0*sin(pos.x*0.006 + TAU*2.0*uPhase) + (h5-0.5)*90.0;
    float above = smoothstep(-55.0, 55.0, level - pos.y);
    float luma = dot(col, vec3(0.30,0.59,0.11));
    col = mix(col, vec3(0.80,0.84,0.90)*luma*0.80, above*uCharge.y);
    col += uPal[1] * exp(-(level-pos.y)*(level-pos.y)/2600.0) * 0.55*uCharge.y;
  }
  float lum = LUM[r];
  if (uStyle == 1) {
    col = mix(uPal[COLA[r]], uPal[COLB[r]], smoothstep(0.2, 0.9, inkRad));
    col = mix(col, uPal[1], (1.0 - smoothstep(0.0, 0.35, inkRad))*0.5);
    light = (0.62 + 0.55*(1.0 - inkRad))*(0.75 + 0.5*h8);
    lum = 0.92;
  }
  if (uStyle == 2) { col = mCol; light = mLight; lum = 0.95; }
  if (mote) {
    float tw = 0.5 + 0.5*sin(TAU*(floor(1.0 + h7*2.0)*uPhase + h8));
    col = mix(mix(uPal[1], uPal[2], h6), uPal[5], step(0.82, h5)*0.6);
    light = 0.28 + 0.55*tw*h3;
    lum = 1.0;
  }
  col *= light*lum * (1.0 + spark) * 1.38 * (1.0 - 0.18*uBreath);
  col = col / (1.0 + 0.16*col);                      // soft highlight roll-off

  // Quiet viewing area around the clock, and a calm bottom edge.
  float clockZone = (1.0-smoothstep(260.0,470.0,abs(pos.x-uRef.x*0.5)))
                  * (1.0-smoothstep(uRef.y*0.20,uRef.y*0.33,pos.y));
  col *= 1.0 - 0.62*clockZone;
  col *= 1.0 - 0.50*smoothstep(uRef.y*0.81,uRef.y,pos.y);

  float size = (1.90 + 1.85*h6*h6) * uGrain;
  float alpha = 0.97;
  vSoft = 0.15;
  if (r == 0) { size *= 1.5; alpha = 0.55; vSoft = 0.6; }
  if (r == 6) { size *= 1.6; alpha = 0.45; vSoft = 0.8; }
  if (spray)  { size *= 0.85; alpha *= 0.70; }
  if (h7 > 0.996 && !glint) { size *= 3.0; alpha = 0.24; vSoft = 1.0; }
  if (glint)  {
    size = (3.5 + 5.0*uGlow)*(0.7+0.3*uGrain); alpha = 0.30*uGlow; vSoft = 1.0;
    col = mix(col, uPal[1], 0.5)*(1.5 + 0.8*sin(TAU*(2.0*uPhase+h8)));
  }
  if (uStyle == 2) { size = mSize*uGrain; alpha = mAlpha; vSoft = mSoft; tip = 0.0; glint = mAdd; fade = 1.0; }
  if (mote) { size = (1.5 + 1.3*h6*h6)*uGrain; alpha = 0.55; vSoft = 0.45; tip = 0.0; }
  alpha *= fade * (1.0 - 0.55*tip);
  alpha *= smoothstep(0.0, 0.6, lp);
  size *= 0.6 + 0.4*lp;
  if (uStyle == 1) {
    size = (1.9 + 2.2*h6*h6)*(0.8 + 0.7*inkAge)*uGrain;
    alpha = (0.62 - 0.30*inkAge)*inkFade;
    vSoft = 0.55;
    if (h7 > 0.985) { size *= 2.6; alpha *= 0.35; vSoft = 1.0; }
    glint = false;
  }

  // Scale by fit, so rotating the phone rearranges the ribbons without enlarging grains.
  float scale = max(uRes.x/uRef.x, uRes.y/uRef.y);
  vec2 px = (pos - uRef*0.5)*scale;
  gl_Position = vec4(px.x/(uRes.x*0.5), -px.y/(uRes.y*0.5), 0.0, 1.0);
  size *= scale;
  if (size < 1.4) { alpha *= size/1.4; size = 1.4; }   // avoids shimmer from sub-pixel grains
  gl_PointSize = size;
  vColor = vec4(col*alpha, glint ? 0.0 : alpha);
}
