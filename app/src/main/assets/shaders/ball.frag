#version 300 es
precision highp float;

in vec3 vWorldPos;
in vec3 vWorldNormal;
in vec2 vTexCoord;

uniform sampler2D uBallTex;
uniform vec3 uCameraPos;
uniform vec3 uLampPositions[3];
uniform vec3 uFeltBounceColor;
uniform float uAlpha;

out vec4 fragColor;

float distributionGGX(float nDotH, float roughness) {
    float a = roughness * roughness;
    float a2 = a * a;
    float denom = nDotH * nDotH * (a2 - 1.0) + 1.0;
    return a2 / max(3.14159265 * denom * denom, 0.0001);
}

void main() {
    vec3 albedo = texture(uBallTex, vTexCoord).rgb;
    vec3 N = normalize(vWorldNormal);
    vec3 V = normalize(uCameraPos - vWorldPos);
    float nDotV = max(dot(N, V), 0.001);

    // Ortam + alt yarı kürede çuha yansıması (topun 3B küre hacmini tepeden netleştirir)
    float hemi = clamp(N.y * 0.5 + 0.5, 0.0, 1.0);
    vec3 ambient = albedo * mix(uFeltBounceColor * 0.42, vec3(0.24, 0.24, 0.23), hemi);

    vec3 direct = vec3(0.0);
    for (int i = 0; i < 3; i++) {
        vec3 toLight = uLampPositions[i] - vWorldPos;
        float distSq = dot(toLight, toLight);
        vec3 L = normalize(toLight);
        vec3 H = normalize(V + L);

        float nDotL = max(dot(N, L), 0.0);
        float nDotH = max(dot(N, H), 0.0);
        float atten = 2.6 / (1.0 + 0.38 * distSq);

        // Fenolik reçine clearcoat parlaklığı + yumuşak difüz
        float specClearcoat = distributionGGX(nDotH, 0.095) * 0.48;
        float specBroad = distributionGGX(nDotH, 0.34) * 0.08;
        vec3 diff = albedo * (nDotL * 0.78);
        vec3 spec = vec3(1.0, 0.99, 0.95) * (specClearcoat + specBroad) * nDotL;
        direct += (diff + spec) * atten;
    }

    // Kenar Fresnel parlaması (küre kenar ayrımı için)
    float fresnel = pow(1.0 - nDotV, 4.0);
    vec3 rim = vec3(0.85, 0.90, 0.88) * fresnel * 0.16;

    vec3 color = ambient + direct + rim;
    // Yumuşak ACES benzeri ton eşleme + gama
    color = color / (color + vec3(0.75));
    color = pow(max(color, vec3(0.0)), vec3(1.0 / 2.2));
    fragColor = vec4(color, uAlpha);
}
