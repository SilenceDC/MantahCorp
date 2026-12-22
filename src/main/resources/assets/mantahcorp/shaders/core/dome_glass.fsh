#version 150

// Light on the outside of a biome dome.

uniform vec3 Size;
uniform float Wall;
uniform vec3 CameraSpot;
uniform vec3 Shine; // The color of the real sky.
uniform float Top;  // How far it has been built.
uniform vec4 Entrance0;
uniform vec4 Entrance1;

in vec3 spot;

out vec4 fragColor;

bool doorway(vec4 entrance) {
    float along = dot(spot.xz, entrance.xy);
    float across = dot(spot.xz, vec2(-entrance.y, entrance.x));
    return entrance.z > 0.0 && along > 0.0 && abs(across) < entrance.z + 0.85 && spot.y > -1.6 && spot.y < entrance.w + 0.75;
}

void main() {
    vec3 out_ = normalize(vec3(spot.x, max(spot.y - Wall, 0.0) * Size.x * Size.x / (Size.y * Size.y), spot.z));
    vec3 dir = normalize(spot - CameraSpot);
    float facing = -dot(out_, dir);
    if (facing <= 0.0 || spot.y < 0.0 || spot.y > Top || doorway(Entrance0) || doorway(Entrance1)) {
        discard; // Only the side turned to the viewer.
    }
    float glance = pow(1.0 - facing, 2.5);
    vec3 mirror = reflect(dir, out_);
    float bright = dot(Shine, vec3(0.33));
    vec3 color = mix(Shine * 0.9 + 0.08 * bright, vec3(0.9, 0.96, 1.0) * (0.25 + bright), 0.35 + 0.4 * max(mirror.y, 0.0));
    float alpha = 0.13 + 0.42 * glance;
    alpha += 0.16 * smoothstep(0.55, 1.0, mirror.y);
    fragColor = vec4(color, clamp(alpha, 0.0, 0.7));
}
