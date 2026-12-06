#version 300 es
precision highp float;

in vec3 vWorldPos;
in vec3 vWorldNormal;
in vec2 vTexCoord;

uniform sampler2D uSurfaceTex;
uniform int uUseTex;
uniform vec3 uBaseColor;
uniform float uRoughness;
uniform float uMetallic;
uniform vec3 uCameraPos;
uniform vec3 uLampPositions[3];

out vec4 fragColor;

void main() {
    vec3 baseCol = (uUseTex != 0) ? texture(uSurfaceTex, vTexCoord).rgb * uBaseColor : uBaseColor;
    vec3 N = normalize(vWorldNormal);
    vec3 V = normalize(uCameraPos - vWorldPos);

    vec3 ambient = baseCol * 0.28;
    vec3 direct = vec3(0.0);

    float specPow = mix(96.0, 10.0, clamp(uRoughness, 0.05, 1.0));
    float specStrength = mix(0.65, 0.05, clamp(uRoughness, 0.05, 1.0));
    vec3 specTint = mix(vec3(1.0, 0.98, 0.92), baseCol, uMetallic);

    for (int i = 0; i < 3; i++) {
        vec3 toLight = uLampPositions[i] - vWorldPos;
        float distSq = dot(toLight, toLight);
        vec3 L = normalize(toLight);
        vec3 H = normalize(V + L);

        float nDotL = max(dot(N, L), 0.0);
        float nDotH = max(dot(N, H), 0.0);
        float atten = 2.4 / (1.0 + 0.34 * distSq);

        vec3 diff = baseCol * nDotL * (1.0 - 0.55 * uMetallic);
        vec3 spec = specTint * pow(nDotH, specPow) * specStrength * nDotL;
        direct += (diff + spec) * atten;
    }

    vec3 color = ambient + direct;
    color = color / (color + vec3(0.80));
    color = pow(max(color, vec3(0.0)), vec3(1.0 / 2.2));
    fragColor = vec4(color, 1.0);
}
