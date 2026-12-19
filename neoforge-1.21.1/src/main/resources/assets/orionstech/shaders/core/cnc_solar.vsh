#version 150

in vec3 Position;
in vec2 UV0;
in vec4 Color;
in vec3 Normal;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec2 ScreenSize;

noperspective out vec2 local;
flat out vec4 tint;
flat out float physical;
flat out float spread;

void main() {
    vec4 clip = ProjMat * ModelViewMat * vec4(Position,1.0);
    tint = Color;
    if (UV0.x == 0.0) {
        // Project the orbital tangent before expanding a constant-width, subpixel path.
        vec4 t = ProjMat * ModelViewMat * vec4(Normal,0.0);
        vec2 delta = (t.xy * clip.w - clip.xy * t.w) * ScreenSize;
        vec2 normal = vec2(-delta.y,delta.x) / max(0.000001,length(delta));
        local = vec2(0.0,UV0.y);
        clip.xy += normal * UV0.y * (2.0 * clip.w) / ScreenSize;
        physical = 0.0;
        spread = 0.0;
    } else {
        float pixelScale = abs(ProjMat[1][1]) * 0.5 * ScreenSize.y / max(clip.w,0.00001);
        physical = abs(UV0.x) * pixelScale;
        spread = abs(UV0.y);
        float halo = spread > 2.0 ? 5.0 : 3.0;
        local = sign(UV0) * (physical + halo*spread + 0.5);
        clip.xy += local * (2.0 * clip.w) / ScreenSize;
    }
    gl_Position = clip;
}
