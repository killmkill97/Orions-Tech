#version 150

in vec3 Position;
in vec2 UV0;
in vec4 Color;
in vec3 Normal;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec3 ray;
flat out vec3 eye;
flat out float radius;
flat out int kind;

void main() {
    radius = UV0.x;
    kind = int(255.0 * Color.a + 0.5);
    vec3 centre = Position - (2.0 * Color.rgb - 1.0) * radius;
    vec3 up = normalize(Normal);
    vec3 right = normalize(vec3(up.y, -up.x, 0.0));
    vec3 forward = cross(right, up);
    float c = cos(UV0.y), s = sin(UV0.y);
    mat3 basis = mat3(c*right + s*forward, up, c*forward - s*right);
    // View rays in the rotating frame of the bar and spiral density wave.
    ray = Position * basis;
    eye = (-centre / radius) * basis;
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
}
