#version 150
uniform float GameTime;
in vec2 diskPos;
flat in float isHalo;
out vec4 fragColor;

// Fade unresolved filaments toward their mean as the disc recedes.
float filament(float phase) {
    return 0.5 + 0.5 * cos(phase) * (1.0 - smoothstep(0.4, 3.14, fwidth(phase)));
}

float spiral(float angle, float r, float time) {
    float omega = pow(2.0 / r, 1.5);
    float a = angle - time * omega;
    float arm = 3.0 * a + 2.2 * r;
    float turbulence = sin(7.0 * a - r * 3.0) + 0.45 * sin(13.0 * a + 5.5 * r);
    float streak = filament(29.0 * r + 2.0 * a + 2.5 * sin(arm) + turbulence);
    return 0.20 + 0.50 * filament(arm) + 0.30 * streak;
}

void main() {
    float r = length(diskPos);
    float angle = atan(diskPos.y, diskPos.x);
    float heat, alpha;
    if (isHalo > 0.5) {
        float d = max(r - 1.51, 0.0);
        float edge = max(fwidth(r), 0.012);
        float rim = 1.0 - smoothstep(0.0, 0.044 + edge, d);
        float bloom = exp(-6.5 * d);
        heat = 0.38 + 0.62 * rim;
        alpha = smoothstep(1.49 - edge, 1.51 + edge, r) * (0.85 * rim + 0.6 * bloom);
    } else {
        heat = clamp((6.0 - r) / 4.0, 0.0, 1.0);
        // Crossfade two winding spiral patterns so a full game day wraps seamlessly.
        float cycle = fract(GameTime * 96.0);
        float second = fract(cycle + 0.5);
        float body = mix(spiral(angle, r, cycle * 12.0), spiral(angle, r, second * 12.0),
                         0.5 + 0.5 * cos(6.2831853 * cycle));
        alpha = smoothstep(2.0, 2.09, r) * pow(heat, 0.88) * (0.24 + 0.85 * body);
        heat = clamp(heat * (0.75 + 0.35 * body), 0.0, 1.0);
    }
    if (alpha < 0.003) discard;
    vec3 amber = mix(vec3(0.91, 0.18, 0.035), vec3(1.0, 0.65, 0.23), heat);
    fragColor = vec4(mix(amber, vec3(1.0, 0.93, 0.77), pow(heat, 4.0)), min(alpha, 1.0));
}
