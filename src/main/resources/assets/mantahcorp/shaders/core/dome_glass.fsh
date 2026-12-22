#version 150

// Light on the outside of a biome dome.

uniform vec3 Size;
uniform vec3 CameraSpot;
uniform vec3 Shine; // The color of the real sky.
uniform vec4 Entrance0;
uniform vec4 Entrance1;

in vec3 spot;

out vec4 fragColor;

float hash(vec2 p) {
    vec3 q = fract(vec3(p.xyx) * 0.1031);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}

vec4 hexagon(vec2 p) {
    const vec2 s = vec2(1.0, 1.7320508);
    vec4 c = floor(vec4(p, p - vec2(0.5, 1.0)) / s.xyxy) + 0.5;
    vec4 h = vec4(p - c.xy * s, p - (c.zw + 0.5) * s);
    return dot(h.xy, h.xy) < dot(h.zw, h.zw) ? vec4(h.xy, c.xy) : vec4(h.zw, c.zw + 0.5);
}

bool doorway(vec4 entrance) {
    float along = dot(spot.xz, entrance.xy);
    float across = dot(spot.xz, vec2(-entrance.y, entrance.x));
    return entrance.z > 0.0 && along > 0.0 && abs(across) < entrance.z && spot.y > -1.6 && spot.y < entrance.w;
}

void main() {
    vec3 out_ = normalize(vec3(spot.x, max(spot.y, 0.0) * Size.x * Size.x / (Size.y * Size.y), spot.z));
    vec3 dir = normalize(spot - CameraSpot);
    float facing = -dot(out_, dir);
    if (facing <= 0.0 || spot.y < 0.0 || doorway(Entrance0) || doorway(Entrance1)) {
        discard; // Only the side turned to the viewer.
    }
    float polar = atan(length(spot.xz) / Size.x, spot.y / Size.y);
    float reach = (Size.x + Size.y) * 0.5;
    float panel = max(3.5, reach / 7.0);
    vec4 hex = hexagon(normalize(spot.xz + vec2(1e-5)) * polar * reach / panel);
    float edge = 0.5 - max(dot(abs(hex.xy), vec2(0.5, 0.8660254)), abs(hex.x));
    float width = 0.03 / panel + 0.8 * fwidth(edge);
    float seam = 1.0 - smoothstep(width * 0.6, width * 1.4, edge);

    float glance = pow(1.0 - facing, 2.5);
    vec3 mirror = reflect(dir, out_);
    float bright = dot(Shine, vec3(0.33));
    vec3 color = mix(Shine * 0.9 + 0.08 * bright, vec3(0.9, 0.96, 1.0) * (0.25 + bright), 0.35 + 0.4 * max(mirror.y, 0.0));
    float alpha = 0.13 + 0.42 * glance + 0.05 * (hash(hex.zw * 7.0 + 3.0) - 0.5);
    alpha += 0.16 * smoothstep(0.55, 1.0, mirror.y) + 0.14 * seam;
    fragColor = vec4(color, clamp(alpha, 0.0, 0.7));
}
