#version 150

#moj_import <fog.glsl>

uniform sampler2D Sampler0;

uniform vec4 ColorModulator;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;

in float vertexDistance;
in vec4 vertexColor;
in vec4 lightMapColor;
in vec4 overlayColor;
in vec2 texCoord0;

uniform int NoiseFrame;
uniform float NoiseStrength;
uniform float NoisePixelSize;
uniform vec3 NoiseDark;
uniform vec3 NoiseLight;
uniform float NoiseLodStart;
uniform float NoiseLodEnd;

// 원본 UV는 실루엣/명암 전용이다. 노이즈는 오직 화면 픽셀과 공통 프레임 번호에서 만든다.
uint noise_hash(uvec3 value) {
    value = ((value >> 8U) ^ value.yzx) * 1103515245U;
    value = ((value >> 8U) ^ value.yzx) * 1103515245U;
    value = ((value >> 8U) ^ value.yzx) * 1103515245U;
    return value.x ^ value.y ^ value.z;
}
out vec4 fragColor;

void main() {
    // UV 변화량은 노이즈 좌표가 아니라 표면의 화면상 축소율만 결정한다.
    vec2 texelStep = fwidth(texCoord0) * vec2(textureSize(Sampler0, 0));
    float footprint = max(texelStep.x, texelStep.y);
    float distant = smoothstep(NoiseLodStart, max(NoiseLodStart + 0.01, NoiseLodEnd), footprint);
    vec4 color = texture(Sampler0, texCoord0);
    if (color.a < 0.1) {
        discard;
    }
    uvec2 cell = uvec2(floor(gl_FragCoord.xy / max(NoisePixelSize, 0.25)));
    float grain = 0.5;
    if (distant < 0.999) {
        float detail = float(noise_hash(uvec3(cell, uint(NoiseFrame))) & 65535U) / 65535.0;
        grain = mix(detail, 0.5, distant);
    }
    float shade = dot(color.rgb, vec3(0.2126, 0.7152, 0.0722));
    vec3 noiseColor = mix(NoiseDark, NoiseLight, grain) * shade;
    color.rgb = mix(color.rgb, noiseColor, clamp(NoiseStrength, 0.0, 1.0));
    color *= vertexColor * ColorModulator;
    color.rgb = mix(overlayColor.rgb, color.rgb, overlayColor.a);
    color *= lightMapColor;
    fragColor = linear_fog(color, vertexDistance, FogStart, FogEnd, FogColor);
}



