#version 300 es
precision highp float;
// One texel per cell: rgb is the colour, alpha is the mark to draw (dot, dash, upright, two slants).
uniform sampler2D uCells;
uniform vec2 uRes;
uniform float uCell;
out vec4 o;

void main() {
    vec2 p = vec2(gl_FragCoord.x, uRes.y - gl_FragCoord.y);
    ivec2 cell = ivec2(p / uCell);
    vec4 t = texelFetch(uCells, cell, 0);
    int g = int(t.a * 255.0 + 0.5);
    vec2 d = fract(p / uCell) - 0.5;
    float e;
    if (g == 0) e = length(d) / 0.41;
    else {
        vec2 q = d;
        if (g == 2) q = d.yx;
        else if (g == 3) q = vec2(d.x - d.y, d.x + d.y) * 0.707;
        else if (g == 4) q = vec2(d.x + d.y, d.x - d.y) * 0.707;
        e = length(q / vec2(0.46, 0.23));
    }
    float aa = 1.2 / uCell;
    float m = 1.0 - smoothstep(1.0 - aa, 1.0 + aa, e);
    o = vec4(mix(t.rgb * 0.55, min(t.rgb * 1.08, 1.0), m), 1.0);
}
