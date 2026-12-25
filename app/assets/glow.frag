#version 300 es
// A very faint wash of the palette from two corners, as if a light sits behind the screen.
precision highp float;
uniform vec2  uRes;
uniform vec3  uPal[6];
uniform float uPhase;
uniform float uAmount;
uniform float uBack;      // desktop backdrops: 0 black, 1 mist, 2 horizon, 3 aurora, 4 glow
uniform float uBackAmt;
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
void main(){
  vec2 p = gl_FragCoord.xy/uRes;
  p.y = 1.0 - p.y;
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
