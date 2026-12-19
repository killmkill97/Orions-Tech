#version 150
in vec3 Position;
in vec4 Color;
in vec3 Normal;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
out vec3 surfaceNormal;
out vec3 viewPosition;
void main(){vec4 p=ModelViewMat*vec4(Position,1.0);viewPosition=p.xyz;surfaceNormal=mat3(ModelViewMat)*Normal;gl_Position=ProjMat*p;}
