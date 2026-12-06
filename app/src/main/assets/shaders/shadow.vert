#version 300 es
precision highp float;

layout(location = 0) in vec3 aPosition;
layout(location = 1) in vec2 aLocalCoord;

uniform mat4 uViewProj;
uniform mat4 uModel;

out vec2 vLocalCoord;

void main() {
    vLocalCoord = aLocalCoord;
    gl_Position = uViewProj * uModel * vec4(aPosition, 1.0);
}
