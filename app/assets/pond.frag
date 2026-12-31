#version 300 es
precision highp float;
// One texel per cell: rgb is the colour, alpha is the mark to draw (dot, dash, upright, two slants).
uniform sampler2D uCells;
uniform vec2 uRes;
uniform float uCell;
// light scattered in the water, at half the grid and smoothly sampled; only the deep-ocean scene uses it
uniform sampler2D uGlow;
uniform float uBloom;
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
    vec3 c = mix(t.rgb * 0.55, min(t.rgb * 1.08, 1.0), m);
    if (uBloom > 0.5) {
        vec3 g2 = texture(uGlow, p / (uCell * 2.0 * vec2((textureSize(uCells, 0) + 1) / 2))).rgb;
        // the halo falls on the dark around a body far more than on the body itself
        g2 *= 1.0 - 0.9 * smoothstep(0.1, 0.55, max(c.r, max(c.g, c.b)));
        c = 1.0 - (1.0 - c) * (1.0 - g2);
    }
    o = vec4(c, 1.0);
}
