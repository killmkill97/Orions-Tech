#version 150

in vec3 Position;
in vec2 UV0;
in vec4 Color;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec3 ray;
flat out vec3 centre;
flat out float radius;
flat out float galacticBand;

void main() {
    ray = Position;
    radius = UV0.x;
    galacticBand = UV0.y;
    centre = Position - (2.0 * Color.rgb - 1.0) * radius;
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
}
