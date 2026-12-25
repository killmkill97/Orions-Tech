#version 150
uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform sampler2D Sampler2;
uniform vec4 Centre;   // unit direction, radius / distance
uniform vec3 LightDir;
uniform float CloudDrift;
uniform vec4 Geometry; // polar ratio, axial tilt, turns, radians per pixel
uniform vec4 Haze;     // scattering colour and optical shell height in radii
uniform vec4 Tint;
uniform int Planet;    // Sun, Earth, Saturn, Venus, generated, other mapped body
in vec3 viewRay;
out vec4 fragColor;

const float PI = 3.14159265;
vec3 local(vec3 v) {
    float c = cos(Geometry.y), s = sin(Geometry.y);
    // Give the rings a line of nodes oblique to both horizontal camera axes.
    if (Planet == 2) v.xz = mat2(0.6,0.8,-0.8,0.6) * v.xz;
    return vec3(c*v.x + s*v.y, c*v.y - s*v.x, v.z);
}
vec2 globe(vec3 n) {
    return vec2(0.5 - atan(n.z, n.x)/(2.0*PI) + Geometry.z,
                clamp(0.5 - asin(clamp(n.y, -1.0, 1.0))/PI, 0.0006, 0.9994));
}
vec4 ring(float r) {
    // The alpha map runs from the inner dust bands to the outer A ring.
    if (r < 1.11 || r > 2.31) return vec4(0);
    return texture(Sampler1, vec2((r-1.11)/1.2, 0.5));
}
vec3 ground(vec3 n, vec3 ray, vec3 light, float mu, float day) {
    vec2 uv = globe(n);
    vec3 base = texture(Sampler0, uv).rgb;
    if (Planet == 4) base = Tint.rgb * (0.58 + base.r);
    float direct = pow(max(0.0, day), 0.56);
    vec3 col = base * (0.046 + direct * 1.12);
    if (Planet == 1) {
        // A second spherical shell for clouds, parallax near the limb and projected shadows.
        float layer = 0.00135;
        vec3 cloudN = normalize(n - ray * (sqrt(mu*mu + 2.0*layer) - mu));
        vec2 drift = vec2(CloudDrift, 0.0);
        float cloud = texture(Sampler1, globe(cloudN) - drift).r;
        float shade = texture(Sampler1, globe(normalize(n + light * layer/max(day,0.09))) - drift).r;
        float ocean = smoothstep(0.045,0.17,base.b - base.r);
        float glint = pow(max(0.0, dot(reflect(-light,n),-ray)), 68.0);
        col = col * (1.0-0.38*shade) + vec3(1.0,0.91,0.76) * ocean * glint * direct * 0.64;
        vec3 city = max(texture(Sampler2,uv).rgb - vec3(0.04,0.05,0.10),vec3(0));
        col += city * (1.0-smoothstep(-0.25,0.035,day)) * 1.35;
        col = mix(col, vec3(0.025 + 1.12*direct), min(1.0,cloud*1.14));
    }
    if (Planet == 3) col = mix(col,vec3(1.0,0.89,0.66)*direct,0.35);
    return col;
}
void main() {
    vec3 dir = normalize(viewRay);
    if (Planet == -1) {
        vec2 sky = vec2(0.5-atan(dir.z,dir.x)/(2.0*PI), 0.5-asin(clamp(dir.y,-1.0,1.0))/PI);
        vec3 stars = texture(Sampler0,sky).rgb;
        fragColor = vec4(stars * (0.38 + 0.52 * stars), 1.0);
        return;
    }
    if (dot(dir, Centre.xyz) <= 0.0 && Centre.w < 0.42) discard;
    float px = Geometry.w;
    float dist = length(cross(dir, Centre.xyz));
    float size = Centre.w / px;
    float offset = dist / px;
    if (Planet == 0) {
        float r = dist / max(Centre.w, px*0.42);
        float core = 1.0-smoothstep(0.98,1.02,r);
        float glow = exp(-max(r-1.0,0.0)*1.65);
        fragColor = vec4(mix(vec3(1.0,0.70,0.37),vec3(1.0,0.995,0.92),core),
                         max(core,0.42*glow));
        return;
    }
    // Distant unresolved bodies have a point spread function, never a magnified globe.
    float point = exp(-1.8*offset*offset) * (1.0-smoothstep(0.6,1.7,size));
    if (size <= 0.6) {
        fragColor = vec4(Tint.rgb,point*Tint.a);
        return;
    }
    vec3 eye = local(-Centre.xyz) / Centre.w;
    vec3 ray = local(dir);
    vec3 light = local(LightDir);
    vec3 scale = vec3(1.0,1.0/Geometry.x,1.0);
    vec3 o = eye * scale;
    vec3 d = normalize(ray * scale);
    // Closest approach avoids cancellation when the distance is thousands of radii.
    vec3 foot = cross(d,cross(o,d));
    float b = length(foot);
    float w = max(0.000005, 0.52/size);
    float coverage = (1.0-smoothstep(1.0-w,1.0+w,b))*smoothstep(0.6,1.7,size);
    float nearT = -dot(o,d) - sqrt(max(0.0,1.0-b*b));
    if (nearT <= 0.0) coverage = 0.0;
    vec3 surface = (foot - d*sqrt(max(0.0,1.0-b*b))) / scale;
    vec3 n = normalize(surface*scale*scale);
    float day = dot(n,light);
    float mu = max(0.0,-dot(n,ray));
    vec3 col = vec3(0);
    if (coverage > 0.0) {
        col = ground(n,ray,light,mu,day);
        if (Haze.w > 0.0) {
            float rim = pow(1.0-mu,3.2) * smoothstep(-0.2,0.4,day);
            col = mix(col,Haze.rgb,rim*0.55);
            if (Planet == 1) col += vec3(0.98,0.27,0.055) * rim * exp(-abs(day)*12.0);
        }
        if (Planet == 2 && abs(light.y)>0.0001) {
            float t = -surface.y/light.y;
            if (t>0.0) col *= 1.0 - 0.75*ring(length((surface+light*t).xz)).a;
        }
    }
    vec4 outColor = vec4(col,coverage);
    if (Haze.w > 0.0 && dot(o,d) < 0.0) {
        float air = (1.0-smoothstep(1.0,1.0+Haze.w,b))*smoothstep(-0.18,0.46,day);
        air *= min(1.0,Haze.w*size)*0.82;
        float alpha = coverage + (1.0-coverage)*air;
        outColor.rgb = (col * coverage + Haze.rgb * air * (1.0-coverage)) / max(0.00001,alpha);
        outColor.a = alpha;
    }
    if (Planet == 2 && abs(ray.y)>0.00001) {
        float t = -eye.y/ray.y;
        if (t>0.0 && (coverage==0.0 || t*length(ray*scale)<nearT)) {
            vec3 p = eye + ray*t;
            float r = length(p.xz);
            float dr = min(0.025,0.28*px*t/max(abs(ray.y),0.01));
            vec4 ice = (ring(r-dr)+2.0*ring(r)+ring(r+dr))*0.25;
            if (dot(p,light)<0.0 && length(cross(p,light)) < 1.0) ice.rgb *= 0.19;
            ice.rgb *= 1.22;
            float a = ice.a + outColor.a*(1.0-ice.a);
            outColor.rgb = (ice.rgb*ice.a + outColor.rgb*outColor.a*(1.0-ice.a))/max(a,0.00001);
            outColor.a = a;
        }
    }
    fragColor = vec4(mix(outColor.rgb,Tint.rgb,point),max(point,outColor.a)*Tint.a);
}
