#version 150

// 웜홀 구 셰이더 (리디자인)
// 유니폼과 정점 입력은 기존 wormhole.json, wormhole.vsh와 같다. 이 파일만 교체하면 된다.
// 모든 애니메이션 주기는 120초의 약수라서 Java 쪽 Time 래핑 때도 튀지 않는다.

uniform sampler2D RemoteScene;
uniform vec2 ScreenSize;
uniform float Time;
uniform float HasView;
uniform float CameraInside;
in vec3 surfaceNormal;
in vec3 viewPosition;
out vec4 fragColor;

const float TAU = 6.2831853;

// 비눗방울 막처럼 각도에 따라 색이 도는 간섭색 (t는 주기 1)
vec3 film(float t) {
    return 0.5 + 0.5 * cos(TAU * (t + vec3(0.0, 0.33, 0.67)));
}

vec3 remoteAt(vec2 uv) {
    return texture(RemoteScene, clamp(uv, vec2(0.001), vec2(0.999))).rgb;
}

void main() {
    vec3 n = normalize(surfaceNormal);
    vec3 viewDirection = viewPosition / max(length(viewPosition), 0.00001);

    // 양면 구에서 뒤쪽 표면이 원격 풍경을 덮지 않도록 한다.
    float facing = CameraInside > 0.5
        ? max(0.0, dot(n, viewDirection))
        : max(0.0, dot(n, -viewDirection));
    if (facing <= 0.0) discard;

    // 0 = 구의 정면 중심, 1 = 구의 윤곽선
    float radial = sqrt(max(0.0, 1.0 - facing * facing));
    if (radial > 0.995) discard;

    float angle = dot(n.xy, n.xy) > 1e-10 ? atan(n.y, n.x) : 0.0;

    // 가장자리 색: 각도, 반지름, 시간에 따라 천천히 도는 간섭색 (주기 12초)
    float hue = angle / TAU + radial * 0.5 + Time / 12.0
              + 0.04 * sin(angle * 5.0 + TAU * Time / 8.0);
    vec3 tint = mix(vec3(0.80, 0.90, 1.00), film(hue), 0.70);

    // 윤곽선 바로 안쪽의 가는 빛 고리와, 그쪽으로 모이는 은은한 광휘
    float shimmer = 0.80 + 0.20 * sin(angle * 6.0 - TAU * Time / 6.0);
    float ring = exp(-pow(abs(radial - 0.955) / 0.022, 2.0)) * shimmer;
    float halo = smoothstep(0.80, 0.96, radial);

    if (HasView > 0.5) {
        // 렌즈 굴절: 가장자리로 갈수록 바깥 풍경을 끌어와 압축한다.
        vec2 dir = n.xy / max(length(n.xy), 0.0001);
        vec2 tangent = vec2(-dir.y, dir.x);
        vec2 aspect = vec2(ScreenSize.y / ScreenSize.x, 1.0);
        float strength = 0.004 + 0.075 * pow(radial, 5.0);
        float curl = 0.012 * pow(radial, 3.0) * sin(angle * 3.0 + TAU * Time / 10.0);
        vec2 bend = (dir * strength + tangent * curl) * aspect;

        // 색수차: 가장자리에서 R/G/B가 서로 다른 세기로 굴절된다.
        float rim = smoothstep(0.55, 0.995, radial);
        vec2 uv = gl_FragCoord.xy / ScreenSize;
        vec3 remote = vec3(
            remoteAt(uv + bend * (1.0 + 0.14 * rim)).r,
            remoteAt(uv + bend).g,
            remoteAt(uv + bend * (1.0 - 0.14 * rim)).b);

        vec3 color = remote * (1.0 - 0.25 * halo) + tint * (ring * 1.4 + halo * 0.10);
        fragColor = vec4(color, 1.0);
    } else {
        // 원격 장면이 없을 때는 고리만 남기고 안쪽은 비운다.
        if (radial < 0.80) discard;
        vec3 color = vec3(0.006, 0.008, 0.020) + tint * (ring * 1.7 + halo * 0.28);
        fragColor = vec4(color, 1.0);
    }
}
