#version 120

uniform sampler2D tex;
uniform vec2 resolution;
uniform vec2 texelSize;
uniform vec2 direction;
uniform float w0;
uniform float w1;
uniform float w2;
uniform float w3;
uniform float w4;

vec4 sampleClamped(vec2 uv) {
    return texture2D(tex, clamp(uv, vec2(0.0), vec2(1.0)));
}

void main() {
    vec2 uv = gl_FragCoord.xy / resolution;
    vec2 stepSize = texelSize * direction;
    vec4 color = sampleClamped(uv) * w0;
    color += (sampleClamped(uv + stepSize) + sampleClamped(uv - stepSize)) * w1;
    color += (sampleClamped(uv + stepSize * 2.0) + sampleClamped(uv - stepSize * 2.0)) * w2;
    color += (sampleClamped(uv + stepSize * 3.0) + sampleClamped(uv - stepSize * 3.0)) * w3;
    color += (sampleClamped(uv + stepSize * 4.0) + sampleClamped(uv - stepSize * 4.0)) * w4;
    float weightSum = w0 + 2.0 * (w1 + w2 + w3 + w4);
    gl_FragColor = vec4(color.rgb / weightSum, 1.0);
}
