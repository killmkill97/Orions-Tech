#version 150

// 화면 왜곡 렌즈 (웜홀 + 공허 거품 리디자인)
// wormholeLens는 이전 리디자인 그대로이고, 공허 거품(Wormhole < 0.5)은 bubbleLens로 바뀌었다.

uniform sampler2D Scene;
uniform sampler2D SceneDepth;
uniform vec2 Center;
uniform vec2 Radius;
uniform float Time;
uniform float Wormhole;
uniform float SlotIcon;
uniform float InnerRadius;
uniform float DepthTest;
uniform float CenterDepth;
uniform float WorldRadius;
uniform float NearPlane;
uniform float FarPlane;
in vec2 screenUV;
out vec4 fragColor;

const float TAU = 6.2831853;

vec3 film(float t) {
    return 0.5 + 0.5 * cos(TAU * (t + vec3(0.0, 0.33, 0.67)));
}

vec3 sceneAt(vec2 w) {
    return texture(Scene, clamp(Center + w * Radius, vec2(0.0), vec2(1.0))).rgb;
}

vec2 rotate(vec2 v, float a) {
    float c = cos(a), s = sin(a);
    return vec2(c * v.x - s * v.y, s * v.x + c * v.y);
}

// Do not pull foreground blocks into the visible part of the halo by refraction.
vec3 backgroundAt(vec2 w, float cutoff) {
    vec2 uv = clamp(Center + w * Radius, vec2(0.0), vec2(1.0));
    if (cutoff > 0.0 && texture(SceneDepth, uv).r < cutoff) uv = screenUV;
    return texture(Scene, uv).rgb;
}

vec4 wormholeLens(vec2 p, float r, float holeEdge, float cutoff) {
    float ang = r > 0.00001 ? atan(p.y, p.x) : 0.0;
    vec2 dir = p / max(r, 0.0001);

    // 구 셰이더와 같은 간섭색 (주기 12초)
    float hue = ang / TAU + r * 1.5 + Time / 12.0
              + 0.04 * sin(ang * 5.0 + TAU * Time / 8.0);
    vec3 tint = mix(vec3(0.80, 0.90, 1.00), film(hue), 0.70);

    if (InnerRadius > 0.001) {
        // ── 월드 웜홀: 구 바깥을 둘러싼 아인슈타인 고리 ──
        float e = InnerRadius;
        float influence = 1.0 - smoothstep(0.5, 1.0, r);

        // 점질량 렌즈 사상 rs = r - E^2 / r.
        // 구 가장자리 안쪽으로 파고드는 샘플은 거울상으로 접어서 보조 이미지를 만든다.
        float rs = r - (e * e * 0.32) / r;
        float safe = e * 1.07;
        if (rs < safe) rs = safe + (safe - rs) * 0.55;
        rs = mix(r, rs, influence);

        // 프레임 끌림: 구에 가까울수록 배경이 감긴다. 정적이라 어지럽지 않다.
        float twist = (0.30 * exp(-(r - e) * 5.0)
                     + 0.012 * sin(TAU * Time / 6.0 + r * 20.0)) * influence;
        vec2 d = rotate(dir, twist);

        // 색수차: 구 근처에서 채널별로 반지름을 살짝 달리한다.
        float split = 0.012 * exp(-(r - e) * 6.0);
        vec3 col = vec3(
            backgroundAt(d * rs * (1.0 + split), cutoff).r,
            backgroundAt(d * rs, cutoff).g,
            backgroundAt(d * max(e, rs * (1.0 - split)), cutoff).b);

        // 구 가장자리 바로 바깥의 광자 고리와 완만한 광휘
        float photon = exp(-pow(abs(r - e * 1.075) / 0.018, 2.0));
        float halo = exp(-(r - e) * 7.0);
        col += tint * (photon * 0.9 + halo * 0.22) + vec3(0.85, 0.93, 1.00) * photon * 0.6;

        float soft = smoothstep(holeEdge, holeEdge + max(0.025, e * 0.075), r);
        float glowA = clamp(photon * 0.9 + halo * 0.45, 0.0, 1.0);
        return vec4(col, max(influence * soft, glowA));
    }

    // ── 아이콘/아이템 렌즈: 어두운 중심과 간섭색 고리 ──
    float influence = 1.0 - smoothstep(0.55, 1.0, r);
    float rs = r * (0.50 + 0.50 * smoothstep(0.0, 0.9, r));
    rs = mix(r, rs, influence);
    float twist = (0.55 * exp(-r * 3.0) + 0.02 * sin(TAU * Time / 6.0 + r * 14.0)) * influence;
    vec3 col = sceneAt(rotate(dir, twist) * rs);
    col *= 1.0 - 0.8 * (1.0 - smoothstep(0.0, 0.55, r));

    // Keep the bright rim just inside the 20 px icon, with one pixel for the halo.
    float ringRadius = mix(0.66, 0.90, SlotIcon);
    float ring = exp(-pow(abs(r - ringRadius) / mix(0.04, 0.055, SlotIcon), 2.0));
    float halo = exp(-pow(abs(r - ringRadius) / mix(0.20, 0.10, SlotIcon), 2.0));
    col += tint * (ring + halo * 0.15) + vec3(0.85, 0.93, 1.00) * ring * 0.6;
    return vec4(col, clamp(max(influence, max(ring, halo * 0.4)), 0.0, 1.0));
}

// 공허 거품 렌즈 (리디자인): 비눗방울처럼 맑고 가벼운 워프 거품.
// 웜홀이 "어두운 중심 + 고리"라면, 거품은 "투명한 구 + 간섭색 막"으로 구분한다.
vec4 bubbleLens(vec2 p, float r) {
    float EDGE = mix(0.84, 0.94, SlotIcon);
    float u = r / EDGE;                            // 표면 = 1
    float uc = min(u, 1.0);
    float ang = r > 0.00001 ? atan(p.y, p.x) : 0.0;
    vec2 dir = p / max(r, 0.0001);

    float inner = 1.0 - smoothstep(0.99, 1.03, u); // 거품 안쪽 마스크
    float core = clamp(1.0 - u * u, 0.0, 1.0);     // 중심일수록 1

    // 굴절: 중심은 약 1.6배 확대되고, 표면에서는 바깥 풍경과 매끄럽게 이어진다.
    float rs = r * (0.2 + 0.38 * uc * uc);

    // 워프 메트릭의 기울기: 거품 속 풍경이 천천히 한쪽으로 쏠렸다 돌아온다. (주기 24초)
    float orbit = TAU * Time / 24.0;
    vec2 shift = vec2(cos(orbit), sin(orbit)) * 0.5 * core;
    float sway = 0.10 * core * sin(TAU * Time / 10.0);
    vec2 base = rotate(dir, sway) * rs + shift;

    // 색수차: 표면에 가까울수록 채널이 갈라진다.
    float split = 0.022 * uc * uc * uc * inner;
    vec3 col = vec3(
        sceneAt(base * (1.0 + split)).r,
        sceneAt(base).g,
        sceneAt(base * (1.0 - split)).b);

    // 공허의 기운: 중심으로 갈수록 채도가 빠지고 푸른 기가 돌며 살짝 어두워진다.
    float lum = dot(col, vec3(0.299, 0.587, 0.114));
    col = mix(col, vec3(lum) * vec3(0.82, 0.90, 1.08), 0.30 * core);
    col *= 1.0 - 0.14 * core;

    // 공간이 안쪽으로 접혀 흐르는 등고선 (주기 4초, 중심 방향으로 이동)
    float flow = pow(0.5 + 0.5 * sin(u * u * 18.0 + TAU * Time / 4.0), 6.0);
    float flowFade = smoothstep(0.12, 0.45, u) * (1.0 - smoothstep(0.80, 0.98, u));
    col += vec3(0.55, 0.75, 1.00) * flow * flowFade * 0.07;

    // 표면의 간섭색 막 (구 셰이더와 같은 12초 주기)
    float hue = ang / TAU + u * 0.9 + Time / 12.0
              + 0.05 * sin(ang * 4.0 + TAU * Time / 8.0);
    vec3 tint = mix(vec3(0.85, 0.93, 1.00), film(hue), 0.75);
    float fres = pow(uc, 5.0);
    float band = exp(-pow(abs(u - 0.955) / mix(0.04, 0.055, SlotIcon), 2.0));
    col += tint * (fres * 0.30 + band * 0.65);

    // 비눗방울의 반사광: 왼쪽 위의 주된 하이라이트와 오른쪽 아래의 옅은 보조 반사
    //float gloss = exp(-pow(length(p - vec2(-0.36, 0.40)) / 0.10, 2.0));
    //float gloss2 = exp(-pow(length(p - vec2(0.31, -0.30)) / 0.18, 2.0)) * smoothstep(0.55, 0.95, uc);
    //col += vec3(1.0) * (gloss * 0.55 + gloss2 * 0.12) * inner;

    // 표면 바깥으로 번지는 가는 광휘
    float halo = exp(-max(u - 1.0, 0.0) * 9.0) * (1.0 - inner) * (1.0 - smoothstep(0.90, 1.0, r));
    col += tint * halo * 0.55;

    return vec4(col, clamp(max(inner, halo * 0.55), 0.0, 1.0));
}

void main() {
    vec2 p = (screenUV - Center) / max(Radius, vec2(0.00001));
    float r = length(p);
    if (r >= 1.0) discard;

    float holeEdge = InnerRadius > 0.001 ? InnerRadius * 1.045 : 0.0;
    if (InnerRadius > 0.001 && r < holeEdge) discard;

    float cutoff = 0.0;
    if (DepthTest > 0.5) {
        // Begin at the front of the aperture so the portal's own depth does not mask its rim.
        float distanceFromRim = (r - holeEdge) / (1.0 - holeEdge);
        float lensSurface = CenterDepth - WorldRadius * sqrt(max(0.0, 1.0 - distanceFromRim * distanceFromRim));
        float limit = max(NearPlane, lensSurface - max(0.04, CenterDepth * 0.001));
        cutoff = FarPlane * (1.0 - NearPlane / limit) / (FarPlane - NearPlane);
        if (texture(SceneDepth, screenUV).r < cutoff) discard;
    }

    vec4 result;
    if (Wormhole > 0.5) {
        result = wormholeLens(p, r, holeEdge, cutoff);
    } else {
        result = bubbleLens(p, r);
    }

    if (result.a <= 0.001) discard;
    fragColor = vec4(result.rgb, clamp(result.a, 0.0, 1.0));
}
