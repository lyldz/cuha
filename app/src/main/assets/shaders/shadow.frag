#version 300 es
precision highp float;

in vec2 vLocalCoord;

uniform float uIntensity;
uniform int uIsRect;

out vec4 fragColor;

void main() {
    float alpha = 0.0;
    if (uIsRect != 0) {
        float distEdge = abs(vLocalCoord.y);
        float endFade = 1.0 - smoothstep(0.72, 1.0, abs(vLocalCoord.x));
        alpha = (1.0 - smoothstep(0.15, 1.0, distEdge)) * endFade * uIntensity;
    } else {
        float d = length(vLocalCoord);
        alpha = (1.0 - smoothstep(0.18, 1.0, d)) * uIntensity;
    }
    fragColor = vec4(0.01, 0.02, 0.015, alpha);
}
