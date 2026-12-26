#version 150
in vec3 Position;
in vec4 Color;
in vec3 Normal;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform float HasView;
uniform float CameraInside;
out vec3 surfaceNormal;
out vec3 viewPosition;
void main() {
    vec4 p = ModelViewMat * vec4(Position, 1.0);
    viewPosition = p.xyz;
    surfaceNormal = mat3(ModelViewMat) * Normal;
    gl_Position = ProjMat * p;

    // Inside a linked portal the visible shell is the exit surface. The view
    // starts at the camera, so local terrain before that shell cannot occlude it.
    if (HasView > 0.5) {
        float entry = -gl_Position.w;
        gl_Position.z = CameraInside > 0.5 ? entry : max(entry, gl_Position.z);
    }
}
