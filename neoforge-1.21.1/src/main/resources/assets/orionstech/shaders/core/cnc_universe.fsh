#version 150

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
in vec3 ray;
flat in vec3 centre;
flat in float radius;
flat in float galacticBand;
out vec4 fragColor;

vec3 hash3(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yxz + 33.33);
    return fract((p.xxy + p.yxx) * p.zyx);
}

vec4 hash4(vec4 p) {
    p = fract(p * 0.1031);
    p *= p + 33.33;
    return fract(p * (p + p));
}

// Smooth volumetric noise. The dust has no UV seam.
float field(vec3 p) {
    vec3 i = floor(p), f = fract(p);
    f = f*f*(3.0 - 2.0*f);
    float n = dot(i, vec3(1.0, 57.0, 113.0));
    vec4 cells = n + vec4(0.0, 1.0, 57.0, 58.0);
    vec4 v = mix(hash4(cells), hash4(cells + 113.0), f.z);
    return mix(mix(v.x, v.y, f.x), mix(v.z, v.w, f.x), f.y);
}

vec3 stars(vec3 p, float pixel, float size) {
    vec3 seed = hash3(floor(p));
    vec3 delta = fract(p) - (0.16 + 0.68 * seed);
    float width = max(size, min(0.23, 0.60 * pixel));
    float v = max(0.0, 1.0 - dot(delta,delta) / (width*width));
    float light = (0.18 + 0.82 * seed.z * seed.z) * v*v * size / width;
    return mix(vec3(0.66,0.78,1.0), vec3(1.0,0.93,0.83), seed.x) * light;
}

vec3 space(vec3 d) {
    float pixel = max(length(dFdx(d)), length(dFdy(d)));
    float broad = field(d * 5.0);
    float cloud = field(d * 13.0 + 1.7 * broad);
    float grain = field(d * 41.0 + 2.1 * cloud);
    float dust = field(d * 112.0);
    float latitude = d.y + 0.39 + 0.21*d.x - 0.09*d.z + 0.19*(broad - 0.5);
    float band = galacticBand * exp(-25.0 * latitude*latitude);
    float ridge = latitude + 0.083*(cloud - 0.5);
    float lane = galacticBand * exp(-390.0 * ridge*ridge);
    float filaments = smoothstep(0.23,0.83,0.45*cloud + 0.33*grain + 0.22*dust);
    vec3 tint = mix(vec3(0.45,0.52,0.78),vec3(0.93,0.77,0.68),broad);
    vec3 col = vec3(0.012,0.013,0.022) + tint * (0.012 + 0.021*cloud);
    col += tint * (band*0.119 + lane*0.155) * filaments * (0.44 + 0.9*grain);
    col += stars(d*55.0, pixel*55.0, 0.090) * 1.2;
    col += stars(d*154.0, pixel*154.0, 0.112) * (0.26 + 0.84*band);
    return col;
}

void main() {
    vec3 dir = normalize(ray);
    float along = dot(centre,dir);
    vec3 closest = along * dir - centre;
    float distance2 = dot(closest,closest);
    float h2 = radius*radius - distance2;
    if (h2 < 0.0) discard;
    float h = sqrt(h2);
    float exitT = along + h;
    if (exitT < 0.05) discard;

    // Project a distant star field through the far hemisphere, also when the viewer crosses the shell.
    vec3 sky = normalize(closest + (h + radius*0.75)*dir);
    // Use the far wall so that real 3D positions inside the sphere pass the normal world depth test.
    vec4 clip = ProjMat * ModelViewMat * vec4(dir * exitT,1.0);
    gl_FragDepth = clamp(0.5 * clip.z / clip.w + 0.5,0.0,1.0);
    fragColor = vec4(space(sky)*mix(0.38, 0.72, galacticBand),1.0);
}
