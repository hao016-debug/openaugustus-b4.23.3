#version 120

/**
 * Rounded Rectangle Shader with Distance Field Antialiasing
 * Perfect smooth edges at any resolution
 */

uniform vec2 size;          // Full size of rectangle (width, height)
uniform float radius;       // Corner radius (used when cornerRadius is not set)
uniform vec4 cornerRadius;  // Individual corner radii (topLeft, topRight, bottomRight, bottomLeft)
uniform vec2 color_rg;      // RG components of RGBA color
uniform vec2 color_ba;      // BA components of RGBA color
uniform vec2 position;      // Position of rectangle (x, y)
uniform int outline;        // 1 = outline only, 0 = filled
uniform float lineWidth;    // Line width for outline mode
uniform int useTexture;
uniform sampler2D textureSampler;
uniform vec4 textureRect;   // UV bounds: (left, top, right, bottom)

/**
 * Signed Distance Function for rounded rectangle
 * Returns distance from point p to the edge of the shape
 * Negative = inside, Positive = outside, 0 = on edge
 */
float sdRoundRect(vec2 p, vec2 b, float r) {
    vec2 q = abs(p) - b + r;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}

/**
 * Signed Distance Function for rounded rectangle with individual corner radii
 * Supports different radius for each corner
 * cornerRadii: vec4(topLeft, topRight, bottomRight, bottomLeft)
 */
float sdRoundRectCorners(vec2 p, vec2 b, vec4 cornerRadii) {
    // Determine which quadrant we're in and select appropriate radius
    float r = cornerRadii.x; // top-left by default

    if (p.x > 0.0 && p.y > 0.0) {
        r = cornerRadii.z; // bottom-right
    } else if (p.x > 0.0 && p.y <= 0.0) {
        r = cornerRadii.y; // top-right
    } else if (p.x <= 0.0 && p.y > 0.0) {
        r = cornerRadii.w; // bottom-left
    }

    // Standard rounded rect SDF with selected radius
    vec2 q = abs(p) - b + r;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}

void main() {
    // Get fragment coordinates from texture coordinates
    vec2 uv = gl_TexCoord[0].xy;

    // Convert UV [0,1] to local shape coordinates
    vec2 localPos = uv * size;

    // Calculate center of the rectangle
    vec2 center = size * 0.5;

    // Calculate position relative to center
    vec2 p = localPos - center;

    // Half-size for the SDF calculation
    vec2 halfSize = size * 0.5;

    // Calculate distance to shape
    // Use individual corner radii if set (check if any is non-zero), otherwise use uniform radius
    float dist;
    if (cornerRadius.x > 0.0 || cornerRadius.y > 0.0 || cornerRadius.z > 0.0 || cornerRadius.w > 0.0) {
        dist = sdRoundRectCorners(p, halfSize, cornerRadius);
    } else {
        dist = sdRoundRect(p, halfSize, radius);
    }

    // Use screen-space derivatives so the AA band stays about one physical
    // pixel wide regardless of GUI scale or the active model-view transform.
    float aaWidth = max(fwidth(dist) * 0.5, 0.0001);
    float outerCoverage = 1.0 - smoothstep(-aaWidth, aaWidth, dist);
    float alpha;

    if (outline == 1) {
        // Outline mode keeps the inner edge antialiased with the same footprint.
        float innerCoverage = 1.0 - smoothstep(-aaWidth, aaWidth, dist + lineWidth);
        alpha = clamp(outerCoverage - innerCoverage, 0.0, 1.0);
    } else {
        alpha = outerCoverage;
    }

    vec2 textureUv = mix(textureRect.xy, textureRect.zw, uv);
    vec4 color = useTexture == 1
        ? texture2D(textureSampler, textureUv)
        : vec4(color_rg.x, color_rg.y, color_ba.x, color_ba.y);

    // Apply color with calculated alpha
    gl_FragColor = vec4(color.rgb, color.a * alpha);
}
