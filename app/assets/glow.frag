#version 300 es
// A very faint wash of the palette from two corners, as if a light sits behind the screen.
precision highp float;
uniform vec2  uRes;
uniform vec3  uPal[6];
uniform float uPhase;
uniform float uAmount;
out vec4 o;
float hash(vec2 p){ return fract(sin(dot(p, vec2(12.9898, 78.233)))*43758.5453); }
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
  c += (hash(gl_FragCoord.xy) - 0.5)*(1.0/255.0)*min(1.0, dot(c, vec3(60.0)));   // no banding
  o = vec4(max(c, 0.0), 0.0);                                                     // alpha 0: adds light
}
