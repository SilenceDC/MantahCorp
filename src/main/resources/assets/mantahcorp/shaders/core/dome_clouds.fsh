#version 150

// One of several thin layers of cloud under the ceiling of a biome dome.

uniform vec3 Size;
uniform vec3 CameraSpot;
uniform float Seconds;
uniform float Change;
uniform float Power;
uniform float Flash;
uniform vec3 ZenithA;
uniform vec3 HorizonA;
uniform vec3 CloudsA;
uniform vec3 GroundA;
uniform vec2 AirA;
uniform vec3 ZenithB;
uniform vec3 HorizonB;
uniform vec3 CloudsB;
uniform vec3 GroundB;
uniform vec2 AirB;
uniform float Layer;

in vec3 spot;

out vec4 fragColor;

float hash(vec2 p) {
    vec3 q = fract(vec3(p.xyx) * 0.1031);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}

float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), f.x), mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), f.x), f.y);
}

float fbm(vec2 p) {
    float sum = 0.0;
    float size = 0.5;
    for (int i = 0; i < 4; i++) {
        sum += size * noise(p);
        p = mat2(1.6, 1.2, -1.2, 1.6) * p + 7.3;
        size *= 0.5;
    }
    return sum / 0.94;
}

void main() {
    float t = smoothstep(0.0, 1.0, Change);
    vec2 air = mix(AirA, AirB, t);
    vec3 clouds = mix(CloudsA, CloudsB, t);
    vec3 horizon = mix(HorizonA, HorizonB, t);
    vec2 at = spot.xz * 0.075 + Seconds * vec2(0.034, 0.020);
    float thick = fbm(at + 0.5 * fbm(at * 1.9 - Seconds * 0.008));
    // The middle layers are the widest, which makes round clouds out of flat ones.
    float need = 0.80 - 0.42 * air.x + 0.10 * abs(Layer * 2.0 - 1.0);
    float alpha = smoothstep(need, need + 0.16, thick);
    float rim = 1.0 - smoothstep(0.62, 0.97, length(spot.xz) / Size.x);
    float away = length(vec2(length(spot.xz - CameraSpot.xz), CameraSpot.y));
    alpha *= rim * Power * 0.42 * (1.0 - 0.7 * air.y);
    if (alpha < 0.004) {
        discard;
    }
    vec3 color = clouds * (0.74 + 0.26 * Layer + 0.12 * thick) + Flash * vec3(0.35, 0.38, 0.45);
    color = mix(color, horizon, clamp(away / 220.0 + air.y * 0.4, 0.0, 0.7));
    fragColor = vec4(color, alpha);
}
