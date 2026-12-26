#version 120

uniform sampler2D texture;
uniform sampler2D shapeMask;
uniform vec2 texelSize;
uniform vec2 direction;
uniform float radius;
uniform vec3 startColor;
uniform int clipToShape;

varying vec2 uv;

void main() {
    // Box Blur für Shadow mit Custom Color
    float totalAlpha = 0.0;
    int samples = 0;

    // Box filter
    for (float i = -floor(radius); i <= floor(radius); i += 1.0) {
        vec4 smpl = texture2D(texture, uv + direction * i * texelSize);
        totalAlpha += smpl.a;
        samples++;
    }

    if (samples > 0) {
        totalAlpha /= float(samples);
    }

    float clip = 1.0;
    if (clipToShape == 1) {
        clip = 1.0 - clamp(texture2D(shapeMask, uv).a, 0.0, 1.0);
    }

    gl_FragColor = vec4(startColor, totalAlpha * clip);
}
