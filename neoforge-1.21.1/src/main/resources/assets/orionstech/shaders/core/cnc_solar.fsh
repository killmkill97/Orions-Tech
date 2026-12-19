#version 150

uniform float GameTime;
noperspective in vec2 local;
flat in vec4 tint;
flat in float physical;
flat in float spread;
out vec4 fragColor;

vec4 hash4(vec4 p) {
    p = fract(p * 0.1031);
    p *= p + 33.33;
    return fract(p * (p + p));
}

// Used only for the resolved photosphere.
float field(vec3 p) {
    vec3 i = floor(p), f = fract(p);
    f = f*f*(3.0 - 2.0*f);
    float n = dot(i, vec3(1.0, 57.0, 113.0));
    vec4 cells = n + vec4(0.0, 1.0, 57.0, 58.0);
    vec4 v = mix(hash4(cells), hash4(cells + 113.0), f.z);
    return mix(mix(v.x, v.y, f.x), mix(v.z, v.w, f.x), f.y);
}

vec3 sunSurface(vec3 n, vec3 dir) {
    float cycle = GameTime * 62.83185307;
    float c = cos(cycle*2.0), s = sin(cycle*2.0);
    vec3 p = n;
    p.xz = mat2(c,s,-s,c) * p.xz;
    vec3 drift = vec3(sin(cycle*5.0), cos(cycle*4.0), sin(cycle*3.0));
    float cells = field(p*4.0 + drift);
    float fire = field(p*11.0 + 2.8*cells - drift);
    float flecks = field(p*29.0 + vec3(fire, cells, 0.0)*2.0);
    float heat = 0.45*cells + 0.36*fire + 0.19*flecks + 0.12*n.y;
    vec3 col = mix(vec3(0.84,0.065,0.009), vec3(1.0,0.41,0.018), smoothstep(0.14,0.57,heat));
    col += vec3(0.18,0.43,0.19) * smoothstep(0.56,0.81,heat);
    return col + vec3(0.18,0.066,0.015) * pow(max(0.0,1.0 - abs(dot(n,dir))),2.0);
}

void main() {
    if (spread == 0.0) {
        fragColor = vec4(tint.rgb,tint.a * (1.0-smoothstep(0.0,1.0,abs(local.y))));
        return;
    }

    float d = length(local);
    // The solid limb uses the physical radius. Unresolved objects contribute a separate soft point of light.
    float coverage = (1.0-smoothstep(physical-0.5, physical+0.5, d)) * min(1.0,physical*physical*4.0);
    float r = max(d-physical,0.0) / spread;
    bool solar = spread > 2.0;
    float halo = exp(-1.25*r*r);
    if (solar) halo += 0.35*exp(-0.19*r*r);
    else if (spread >= 1.0) halo += 0.21*exp(-0.38*r*r);
    float alpha = max(coverage,min(halo,1.0)) * tint.a;
    if (alpha < 0.003) discard;

    vec3 color = tint.rgb;
    if (solar) color = mix(vec3(1.0,0.35,0.035),vec3(1.0,0.97,0.79),exp(-0.68*r*r));
    else if (spread >= 1.0) color += vec3(0.22) * exp(-2.0*r*r);
    if (coverage > 0.0) {
        vec2 q = local / max(physical,0.0001);
        vec3 n = vec3(q,sqrt(max(0.0,1.0-dot(q,q))));
        vec3 surface = solar ? sunSurface(n,vec3(0,0,-1)) : tint.rgb * (0.36 + 0.64*n.z);
        color = mix(color,surface,coverage);
    }
    fragColor = vec4(color,alpha);
}
