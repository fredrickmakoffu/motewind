#version 300 es
precision mediump float;
in vec4 vColor;
in float vSoft;
out vec4 fragColor;
void main(){
  vec2 p = gl_PointCoord*2.0 - 1.0;
  float d = dot(p,p);
  if (d > 1.0) discard;
  float m = 1.0 - smoothstep(mix(0.35, 0.0, vSoft), 1.0, d);
  float lit = 1.0 + (1.0-vSoft)*(-p.x - p.y)*0.22;   // grain shading
  fragColor = vec4(vColor.rgb*m*lit, vColor.a*m);
}
