#version 150
in vec3 Position;
uniform mat4 InvViewProjection;
out vec3 viewRay;

void main() {
    vec4 p = InvViewProjection * vec4(Position.xy, 0.0, 1.0);
    viewRay = p.xyz / p.w;
    gl_Position = vec4(Position.xy, 0.99999, 1.0);
}
