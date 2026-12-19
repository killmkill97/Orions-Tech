#version 150

uniform mat4 ProjMat;
in vec3 ray;
flat in vec3 eye;
flat in float radius;
flat in int kind;
out vec4 fragColor;

float noise2(vec2 p) {
    vec2 cell = floor(p);
    vec2 f = fract(p);
    f = f*f*(3.0 - 2.0*f);
    vec4 v = dot(cell,vec2(1.0,157.0)) + vec4(0.0,1.0,157.0,158.0);
    v = fract(v * 0.1031);
    v *= v + 33.33;
    v = fract(v * (v + v));
    return mix(mix(v.x,v.y,f.x), mix(v.z,v.w,f.x), f.y);
}

// Closest approach to a triaxial stellar population, in its own scale lengths.
float profile(vec3 dir, vec3 axes, float start) {
    vec3 p = eye / axes;
    vec3 v = dir / axes;
    vec3 d = p + v * max(start, -dot(p,v)/dot(v,v));
    return length(d);
}

vec3 bulge(vec3 dir, float start) {
    if (kind == 5) {
        float d = profile(dir, vec3(.44,.31,.38), start);
        return vec3(.87,.65,.51) * exp(-1.7*d);
    }
    float b = profile(dir, vec3(.15,.081,.12), start);
    float bar = profile(dir, vec3(.235,.033,.042), start);
    float nucleus = profile(dir, vec3(.027,.021,.026), start);
    float strength = kind == 1 ? 1.0 : kind == 2 ? 1.25 : .39;
    vec3 light = vec3(1.0,.65,.36) * (1.48*exp(-1.43*b) + .20*exp(-.56*b));
    light += vec3(1.0,.87,.65) * 2.8*exp(-nucleus);
    if (kind == 1 || kind == 4) light += vec3(.62,.43,.24) * exp(-bar*bar);
    return strength * light;
}

// Colour and dust per sample of the disc. Two major arms leave the bar, interleaved
// with two fainter spurs. M31 has a broad star-forming ring and M33 a fragmented disc.
vec4 material(vec3 p, float blur) {
    float r = length(p.xz);
    float edge = 1.0 - smoothstep(.66,1.0,r);
    vec2 q = p.xz + vec2(.7,-.4)*p.y;
    float cloud = noise2(q*9.0 + float(kind)*7.3);
    float grain = noise2(33.0*q + 1.5*cloud);
    float knots = mix(noise2(98.0*q + 1.2*grain), .5, .42*blur);
    float dust = mix(noise2(232.0*q + 2.3*knots), .5, blur);
    float turbulence = .38*cloud + .30*grain + .21*knots + .11*dust;
    float angle = atan(q.y,q.x + 0.000001);
    float pitch = kind == 1 ? 3.55 : kind == 2 ? 5.1 : 2.55;
    float turn = angle + pitch * log(max(r,.183)/.205) + (turbulence-.5)*.82;
    float ridge = cos(2.0*turn);
    float mainArm = exp(5.5*(ridge-1.0));
    float spur = exp(-7.0*(ridge+1.0)) * smoothstep(.20,.37,r);
    float arm = mainArm + .58*spur;
    if (kind == 2) arm = .65*mainArm + .53*exp(-230.0*(r-.45)*(r-.45));
    if (kind == 3) arm = .69*mainArm + .56*spur + .20;
    if (kind == 4) arm = .20 + .85*cloud;
    arm *= smoothstep(.11,.23,r);
    float bright = smoothstep(.22,.81,turbulence);
    float patches = .2 + bright * (1.35*knots + .54*dust + .75*grain);
    vec3 disc = mix(vec3(.52,.36,.26), vec3(.29,.34,.49), smoothstep(.17,.63,r));
    vec3 light = disc * (.12 + .35*bright) * exp(-1.5*r);
    vec3 young = mix(vec3(.24,.43,.90), vec3(.80,.85,1.0), bright*bright);
    if (kind == 2) young = mix(young, vec3(.91,.73,.59),.44);
    light += young * arm * patches * .54;
    float nebula = smoothstep(.71,.96,grain*.49+knots*.51);
    light += vec3(1.0,.13,.36)*nebula*arm*(.35+1.1*dust);
    float lane = exp(10.0*(cos(2.0*turn+.54)-1.0));
    float absorption = (.24 + 1.7*lane + .50*arm) * smoothstep(.24,.68,1.0-turbulence);
    return vec4(light, absorption) * edge;
}

void main() {
    vec3 dir = normalize(ray);
    float mid = -dot(eye,dir);
    vec3 nearest = eye + mid*dir;
    float h2 = 1.0 - dot(nearest,nearest);
    if (h2 <= 0.0) discard;
    float h = sqrt(h2);
    float start = max(.05/radius, mid - h), end = mid + h;
    if (start >= end) discard;

    vec3 light = bulge(dir,start) * smoothstep(0.0,.24,h2);
    float depth = clamp(mid,start,end);
    if (kind != 5) {
        // Restrict the integration interval to the thin disc even when viewed from inside.
        float dy = abs(dir.y) > .00001 ? dir.y : (dir.y < 0.0 ? -.00001 : .00001);
        float plane = -eye.y / dy;
        float scale = kind == 4 ? .13 : .027;
        float halfPath = 2.4 * scale / abs(dy);
        float a = max(start, plane-halfPath), b = min(end, plane+halfPath);
        if (a < b) {
            int steps = int(clamp(3.0 + (b-a)*15.0,4.0,24.0));
            float stepSize = (b-a) / float(steps);
            float weight = stepSize / (scale*1.77);
            // A fixed sub-sample offset per pixel breaks up banding along grazing rays.
            vec3 seed = fract(gl_FragCoord.xyx * vec3(.1031,.1030,.0973));
            seed += dot(seed, seed.yzx + 33.33);
            float jitter = fract((seed.x + seed.y) * seed.z) - .5;
            float blur = smoothstep(.12,.75,b-a);
            float offset = .5 + jitter * blur * .62;
            depth = clamp(plane,a,b);
            // From the back toward the viewer, let the thin cold dust layer obscure the bulge.
            for (int i=0; i<steps; i++) {
                vec3 p = eye + dir*(b-(float(i)+offset)*stepSize);
                float z = p.y/scale;
                vec4 gas = material(p,blur);
                float density = weight * exp(-z*z);
                light *= exp(-density * gas.a * exp(-2.1*z*z) * vec3(.83,1.03,1.35));
                light += density * gas.rgb;
            }
        }
    }
    if (max(light.x,max(light.y,light.z)) < .002) discard;
    // Orthogonal changes of basis preserve length. Recover the projected depth
    // along this pixel's ray from the view-space Z of the bounding cube exit.
    float w = (depth * radius / length(ray)) / gl_FragCoord.w;
    vec4 clip = ProjMat * vec4(0.0,0.0,-w,1.0);
    gl_FragDepth = clamp(.5 * clip.z / clip.w + .5,0.0,1.0);
    fragColor = vec4(1.0-exp(-1.48*light),1.0);
}
