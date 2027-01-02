#version 300 es
// A very faint wash of the palette from two corners, as if a light sits behind the screen.
precision highp float;
uniform vec2  uRes;
uniform vec3  uPal[6];
uniform float uPhase;
uniform float uFan;       // the folding fan's 30 second round
uniform float uAmount;
uniform float uBack;      // desktop backdrops: 0 black, 1 mist, 2 horizon, 3 aurora, 4 glow
uniform float uBackAmt;
uniform float uScene;     // 1 = the sunset behind the baobab, 2 = the light behind the fan
// Haze: soft fields of colour under heavy film grain.
uniform float uHaze;      // 0 = off, otherwise composition index + 1
uniform float uHazeGrain; // grain cell, in reference pixels
uniform float uHazeAmt;   // overall brightness
uniform vec2  uRef;
uniform vec4  uFinger;
uniform int   uSim;
uniform float uSettle;
uniform vec4  uTilt;
uniform float uScatter;
uniform highp sampler2D uFlow;
out vec4 o;
float hash(vec2 p){ return fract(sin(dot(p, vec2(12.9898, 78.233)))*43758.5453); }
float vnoise(vec2 p){
  vec2 i = floor(p), f = fract(p); f = f*f*(3.0 - 2.0*f);
  return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), f.x), mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), f.x), f.y);
}
float fbm(vec2 p){ float s = 0.0, a = 0.5; for (int i = 0; i < 4; i++){ s += a*vnoise(p); p = p*2.03 + vec2(17.1, 9.2); a *= 0.5; } return s; }
// Slow, dark colour fields drawn from the palette. Every motion term turns a whole number of cycles per loop.
vec3 backdrop(vec2 p, float aspect){
  float ph = 6.2831853*uPhase;
  vec2 q = vec2(p.x*aspect, p.y);
  vec2 drift = vec2(cos(ph), sin(ph))*0.35;
  vec3 c = vec3(0.0);
  int m = int(uBack + 0.5);
  if (m == 1) {
    float n = fbm(q*1.5 + drift), n2 = fbm(q*3.0 - drift*1.7 + 4.0);
    float a = smoothstep(0.35, 0.80, n);
    c = uPal[3]*0.60*a + uPal[4]*0.50*smoothstep(0.40, 0.85, n2)*(1.0 - 0.5*a) + uPal[5]*0.18*smoothstep(0.5, 0.9, n);
    c *= 0.45 + 0.55*p.y;
  } else if (m == 2) {
    float g = pow(clamp(p.y, 0.0, 1.0), 2.4);
    float band = exp(-pow((p.y - 0.94)*4.5, 2.0));
    c = uPal[3]*0.55*g + uPal[2]*0.60*band*(0.88 + 0.12*sin(ph)) + uPal[5]*0.10*(1.0 - p.y);
  } else if (m == 3) {
    float top = smoothstep(0.85, 0.0, p.y);
    for (int i = 0; i < 3; i++){
      float fi = float(i);
      float w = 0.5 + 0.5*sin(q.x*(4.5 + 1.7*fi) + 1.3*sin(q.y*(2.2 + 0.5*fi) + ph*(1.0 + fi)) + fi*2.3);
      c += mix(uPal[5], uPal[1], fi*0.5)*pow(w, 9.0)*0.5;
    }
    c *= top;
  } else if (m == 4) {
    vec2 d = (p - vec2(0.5, 0.60))*vec2(aspect, 1.0);
    c = (uPal[3]*0.75 + uPal[1]*0.12)*exp(-dot(d, d)*1.7)*(0.92 + 0.08*sin(ph));
  }
  return c;
}

// Five soft capsules per composition: (ax, ay, bx, by) and (radius, softness, colour slot, weight).
// Coordinates: u across the short side (-0.5..0.5), t along the long side (-1..1).
const vec4 HL[60] = vec4[60](
  // 0 Moss
  vec4(-0.32,-0.95,-0.10,-0.25), vec4(0.30,0.15,0.0,0.95),  vec4(0.42,0.95,0.24,0.12), vec4(0.34,0.15,1.0,1.0),
  vec4(0.45,-0.35,0.30,-0.75), vec4(0.20,0.20,3.0,0.55),    vec4(-0.05,0.10,0.10,0.05), vec4(0.10,0.18,2.0,0.50),
  vec4(-0.50,0.80,-0.35,0.95), vec4(0.14,0.20,4.0,0.40),
  // 1 Ember
  vec4(-0.50,0.75,-0.05,0.42), vec4(0.18,0.13,0.0,1.0),     vec4(-0.05,0.42,0.12,-0.10), vec4(0.20,0.13,0.0,1.0),
  vec4(0.12,-0.10,0.14,-0.62), vec4(0.22,0.16,0.0,0.90),    vec4(0.20,0.40,0.30,0.95), vec4(0.26,0.16,2.0,0.95),
  vec4(0.00,0.45,0.20,0.35), vec4(0.15,0.20,1.0,0.70),
  // 2 Lagoon
  vec4(-0.45,-0.80,0.20,-0.15), vec4(0.19,0.15,0.0,1.0),    vec4(0.45,0.85,-0.05,0.25), vec4(0.23,0.16,1.0,1.0),
  vec4(0.05,0.05,0.00,0.12), vec4(0.11,0.15,2.0,0.75),      vec4(-0.45,0.60,-0.20,0.90), vec4(0.12,0.20,3.0,0.55),
  vec4(0.45,-0.70,0.30,-0.40), vec4(0.12,0.20,4.0,0.45),
  // 3 Dusk
  vec4(-0.40,-0.70,0.35,-0.50), vec4(0.23,0.16,0.0,1.0),    vec4(0.40,0.30,-0.30,0.55), vec4(0.23,0.17,1.0,1.0),
  vec4(0.00,0.00,0.00,0.15), vec4(0.16,0.18,2.0,0.80),      vec4(-0.45,0.95,0.00,0.90), vec4(0.20,0.20,3.0,0.60),
  vec4(0.45,-0.95,0.10,-0.90), vec4(0.15,0.20,4.0,0.50),
  // 4 Ochre
  vec4(0.00,-0.90,0.00,0.10), vec4(0.22,0.18,0.0,0.95),     vec4(0.10,0.90,0.05,0.10), vec4(0.19,0.15,1.0,1.0),
  vec4(0.05,0.35,0.05,0.50), vec4(0.12,0.16,2.0,0.85),      vec4(-0.50,-0.20,-0.50,0.70), vec4(0.10,0.20,3.0,0.60),
  vec4(0.50,-0.70,0.50,0.20), vec4(0.09,0.20,4.0,0.50),
  // 5 Ash
  vec4(-0.50,-0.90,0.45,0.10), vec4(0.16,0.14,0.0,0.90),    vec4(-0.45,0.20,0.50,0.95), vec4(0.18,0.14,2.0,0.95),
  vec4(-0.10,-0.10,0.10,0.10), vec4(0.12,0.20,1.0,0.65),    vec4(0.50,-0.90,0.20,-0.55), vec4(0.12,0.20,3.0,0.55),
  vec4(-0.50,0.95,-0.20,0.70), vec4(0.12,0.20,4.0,0.45));
const vec4 HS[6] = vec4[6](vec4(0.05,0.05,0.9,0.45), vec4(0.08,0.30,-1.1,0.50), vec4(0.00,0.10,0.7,0.50),
                           vec4(-0.05,-0.10,-0.9,0.50), vec4(0.00,0.00,0.8,0.55), vec4(0.00,0.00,-1.0,0.50));
float sdSeg(vec2 p, vec2 a, vec2 b){ vec2 pa = p - a, ba = b - a; return length(pa - ba*clamp(dot(pa, ba)/dot(ba, ba), 0.0, 1.0)); }
vec3 slot(int i){ return i == 0 ? uPal[0] : i == 1 ? uPal[1] : i == 2 ? uPal[2] : i == 3 ? uPal[4] : uPal[5]; }
float hash3(vec2 p, float k){ return fract(sin(dot(p, vec2(127.1, 311.7)) + k*74.7)*43758.5453); }

vec3 haze(vec2 frag){
  float ph = 6.2831853*uPhase;
  float asp = uRes.x/uRes.y;
  float sc = max(uRes.x/uRef.x, uRes.y/uRef.y);
  vec2 uv = frag/uRes; uv.y = 1.0 - uv.y;
  vec2 at = (vec2(uv.x*uRes.x, uv.y*uRes.y) - uRes*0.5)/sc + uRef*0.5;     // reference pixels, y down

  // Where the finger, the current and the tilt have pushed the colour.
  vec2 shift = uTilt.xy*240.0*0.5 + uTilt.zw*240.0*0.5;
  if (uSim == 1) {
    float easeOut = 1.0 - uSettle*uSettle;
    vec2 fl = texture(uFlow, at/uRef).xy;
    vec2 rel = at - uFinger.xy;
    float d = length(rel);
    vec2 dir = d > 1.0 ? rel/d : vec2(1.0, 0.0);
    vec2 tang = vec2(-dir.y, dir.x);
    float near = exp(-d*d/(170.0*170.0)), wide = exp(-d*d/(320.0*320.0));
    float soft = smoothstep(0.0, 140.0, d);                                     // no sharp crease under the fingertip
    vec2 push = fl*0.42 + dir*soft*(uFinger.z*70.0*near - uFinger.w*95.0*wide) + tang*soft*uFinger.w*55.0*wide;
    shift += push*easeOut;
  }
  float shortRef = min(uRef.x, uRef.y);
  vec2 xy = (uv - 0.5)*vec2(asp, 1.0)/min(asp, 1.0) - shift/shortRef;        // short-side units, screen axes
  bool wide = asp > 1.0;
  float L = max(asp, 1.0/asp);
  vec2 q = wide ? vec2(xy.y, xy.x) : xy;                                      // q.x across the short side, q.y along the long one
  int c = int(clamp(floor(uHaze + 0.5) - 1.0, 0.0, 5.0));
  float hl = L*0.5;
  vec2 w2 = vec2(q.x, q.y);                                                    // short-side units
  // Swirl and a slow ripple bend the whole field; the lobes then drift on closed loops.
  vec4 sw = HS[c];
  vec2 rc = w2 - vec2(sw.x, sw.y*hl);
  float rr = length(rc);
  float ang = sw.z*exp(-rr*rr/(sw.w*sw.w))*(0.8 + 0.2*sin(ph));
  w2 = vec2(sw.x, sw.y*hl) + vec2(cos(ang)*rc.x - sin(ang)*rc.y, sin(ang)*rc.x + cos(ang)*rc.y);
  w2 += 0.045*vec2(sin(w2.y*3.1 + ph + 1.3), cos(w2.x*5.0 - ph));

  vec3 base = uPal[3]*0.30;
  vec3 col = base;
  for (int i = 0; i < 5; i++) {
    vec4 g = HL[c*10 + i*2], h = HL[c*10 + i*2 + 1];
    float fi = float(i);
    vec2 a = vec2(g.x, g.y*hl) + 0.05*vec2(cos(ph + fi*1.7), sin(ph + fi*2.3));
    vec2 b = vec2(g.z, g.w*hl) + 0.05*vec2(sin(ph + fi*1.1), cos(2.0*ph + fi*0.7));
    float r = h.x*(1.0 + 0.05*sin(ph + fi));
    float al = 1.0 - smoothstep(r - h.y, r + h.y, sdSeg(w2, a, b));
    vec3 lc = slot(int(h.z + 0.5));
    lc = mix(lc, uPal[2], 0.20*al*al*al);
    col = mix(col, lc, al*h.w);
  }
  float vig = 1.0 - 0.55*smoothstep(0.55, 1.35, length(vec2(uv.x - 0.5, (uv.y - 0.5)*0.75))*1.6);
  col *= vig*uHazeAmt;

  // Film grain: shimmers, and is a little coloured, like the reference.
  float cell = max(uHazeGrain*sc, 1.0);
  vec2 g2 = floor(frag/cell);
  float seed = floor(uPhase*120.0);
  float n = hash3(g2, seed);
  vec3 n3 = vec3(n, hash3(g2 + 17.0, seed), hash3(g2 + 41.0, seed));
  vec3 grain = mix(vec3(n), n3, 0.35);
  col *= 0.50 + 1.0*grain;
  col += (grain - 0.5)*0.05*(uPal[3] + vec3(0.2));
  col *= 1.0 - smoothstep(0.0, 1.0, uScatter);
  return max(col, vec3(0.0));
}
// The sky, sun and plain behind the baobab. The same foot of the trunk and scale as particles.vert.
vec3 sunset(vec2 frag){
  vec2 res = uRes;
  float sc = max(res.x/uRef.x, res.y/uRef.y);
  vec2 p = (vec2(frag.x, res.y - frag.y) - res*0.5)/sc + uRef*0.5;
  bool wide = uRef.x > uRef.y;
  float u = wide ? 0.58 : 1.0;
  vec2 foot = vec2(uRef.x*0.5, uRef.y*(wide ? 0.88 : 0.79));
  vec2 q = (p - foot)/u;                           // portrait pixels around the foot of the trunk
  float ph = 6.2831853*uPhase;

  float up = -q.y;
  vec3 col = mix(uPal[2], uPal[3], smoothstep(120.0, 1150.0, up));
  col = mix(col, uPal[3]*0.22, smoothstep(1000.0, 1900.0, up));
  col = mix(col, uPal[1], exp(-max(up, 0.0)/270.0)*0.72);
  col *= 0.93 + 0.14*fbm(vec2(q.x*0.0022 + 0.15*cos(ph), q.y*0.009 + 0.15*sin(ph)));    // thin drifting haze

  vec2 sun = vec2(0.0, -430.0);
  float R = 420.0;
  float d = length(q - sun);
  col += uPal[1]*0.55*exp(-max(d - R, 0.0)/170.0)*(0.95 + 0.05*sin(ph));
  vec3 disc = mix(uPal[0], uPal[1], smoothstep(-R, R*0.75, q.y - sun.y));
  col = mix(col, disc, 1.0 - smoothstep(R - 3.0, R + 3.0, d));

  float far = -16.0 - 30.0*pow(vnoise(vec2(q.x*0.018, 3.0)), 2.0) - 26.0*pow(vnoise(vec2(q.x*0.006, 9.0)), 3.0);
  col = mix(col, uPal[3]*0.55 + uPal[2]*0.15, smoothstep(far - 2.0, far + 2.0, q.y));
  vec3 land = mix(uPal[2]*0.42, uPal[4]*0.9, smoothstep(0.0, 190.0, q.y));
  land = mix(land, uPal[4]*0.35, smoothstep(160.0, 520.0, q.y));
  land *= 0.75 + 0.50*fbm(vec2(q.x*0.012, q.y*0.055));
  float edge = 3.0*vnoise(vec2(q.x*0.05, 1.0));
  col = mix(col, land, smoothstep(edge - 2.0, edge + 2.0, q.y));
  col += uPal[1]*0.20*exp(-pow((q.y + 6.0)/34.0, 2.0))*(1.0 - smoothstep(0.0, 30.0, q.y));

  col += (hash(frag) - 0.5)*0.035;
  return max(col, vec3(0.0))*(1.0 - smoothstep(0.0, 1.0, uScatter));
}
// A dark room for the fan, with its soft shadow. Same pivot and length as particles.vert.
vec3 fanLight(vec2 frag){
  float sc = max(uRes.x/uRef.x, uRes.y/uRef.y);
  vec2 p = (vec2(frag.x, uRes.y - frag.y) - uRes*0.5)/sc + uRef*0.5;
  bool wide = uRef.x > uRef.y;
  float R = wide ? uRef.y*0.70 : uRef.x*0.500;
  vec2 pivot = vec2(uRef.x*0.5, uRef.y*(wide ? 0.80 : 0.64));
  vec2 d = (p - (pivot - vec2(0.0, R*0.45)))/R;
  // The same near-black ground as the other murals, warmed just enough behind the fan to show its black paper.
  vec3 col = mix(vec3(0.010, 0.008, 0.012), uPal[3]*0.55 + uPal[1]*0.05, exp(-dot(d*vec2(0.85, 1.05), d*vec2(0.85, 1.05))*1.3));
  vec2 s = p - pivot - vec2(14.0, 30.0);
  // The shadow follows the fanning: the same wrist as particles.vert, taken at the middle of the leaf.
  float t = fract(uFan)*30.0/3.3 - 0.07;
  float w = t > 0.0 && t < 1.0 ? sin(6.2831853*3.0*t + 0.35*sin(6.2831853*3.0*t))*smoothstep(0.0, 0.22, t)*(1.0 - smoothstep(0.62, 1.0, t)) : 0.0;
  float a = 0.22*w;
  float near = 2.6/(2.6 + s.y/R*sin(a));
  s = vec2(s.x, s.y/cos(a))/near;
  float r = length(s)/R, th = atan(s.x, -s.y);
  float inside = (1.0 - smoothstep(1.35, 1.52, abs(th)))*(1.0 - smoothstep(0.96, 1.06, r));
  col *= 1.0 - 0.42*inside*smoothstep(0.0, 0.35, r);
  col += (hash(frag) - 0.5)*0.03;
  return max(col, vec3(0.0))*(1.0 - smoothstep(0.0, 1.0, uScatter));
}
void main(){
  vec2 p = gl_FragCoord.xy/uRes;
  p.y = 1.0 - p.y;
  if (uHaze > 0.5) { o = vec4(haze(gl_FragCoord.xy), 0.0); return; }
  if (uScene > 1.5) { o = vec4(fanLight(gl_FragCoord.xy), 0.0); return; }
  if (uScene > 0.5) { o = vec4(sunset(gl_FragCoord.xy), 0.0); return; }
  float diag = length(uRes);
  vec2 a = (p - vec2(-0.12, 1.05))*uRes/diag;
  vec2 b = (p - vec2(1.12, 0.05))*uRes/diag;
  float ga = exp(-dot(a, a)/0.10);
  float gb = exp(-dot(b, b)/0.07);
  float breathe = 1.0 + 0.14*sin(6.2831853*uPhase);
  vec3 c = (uPal[3]*0.9 + uPal[2]*0.3)*ga + uPal[5]*gb*0.7;
  c *= uAmount*breathe;
  if (uBack > 0.5) c += backdrop(p, uRes.x/uRes.y)*(0.50*uBackAmt);
  c += (hash(gl_FragCoord.xy) - 0.5)*(1.0/255.0)*min(1.0, dot(c, vec3(60.0)));   // no banding
  o = vec4(max(c, 0.0), 0.0);                                                     // alpha 0: adds light
}
