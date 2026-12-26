#version 120

uniform sampler2D shapes;
uniform sampler2D tex;
uniform vec2 resolution;

void main() {
    vec2 uv = gl_FragCoord.xy / resolution.xy;
    float coverage = clamp(texture2D(shapes, uv).a, 0.0, 1.0);
    if (coverage <= 0.0) {
        discard;
    }
    gl_FragColor = vec4(texture2D(tex, uv).rgb, coverage);
}
