#version 150

// The artificial sky of a biome dome: a landscape without end, shown on hexagonal panels.

uniform vec3 Size;
uniform vec3 CameraSpot;
uniform float Seconds;
uniform float Change;  // How far the new climate (B) has replaced the old one (A).
uniform float Power;   // How many panels are lit.
uniform float Flash;
uniform vec3 ZenithA;
uniform vec3 HorizonA;
uniform vec3 CloudsA;
uniform vec3 GroundA;
uniform vec2 AirA;     // Cloud cover and haze.
uniform vec3 ZenithB;
uniform vec3 HorizonB;
uniform vec3 CloudsB;
uniform vec3 GroundB;
uniform vec2 AirB;
uniform vec3 SunDir;
uniform float Night;
uniform float Strike;
uniform vec2 Scenery;
uniform vec4 Entrance0; // Direction, half width and height.
uniform vec4 Entrance1;
uniform float Wall;      // Height of the straight part of the dome.
uniform vec2 Opened;     // How far the leaves of each hidden door are apart.
uniform vec2 Noticed;    // How close the camera is to each hidden door.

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
    for (int i = 0; i < 5; i++) {
        sum += size * noise(p);
        p = mat2(1.6, 1.2, -1.2, 1.6) * p + 7.3;
        size *= 0.5;
    }
    return sum / 0.97;
}

// xy: from the middle of the panel, zw: which panel.
vec4 hexagon(vec2 p) {
    const vec2 s = vec2(1.0, 1.7320508);
    vec4 c = floor(vec4(p, p - vec2(0.5, 1.0)) / s.xyxy) + 0.5;
    vec4 h = vec4(p - c.xy * s, p - (c.zw + 0.5) * s);
    return dot(h.xy, h.xy) < dot(h.zw, h.zw) ? vec4(h.xy, c.xy) : vec4(h.zw, c.zw + 0.5);
}

// The outline of the land against the sky, for a direction on the compass.
float land(vec2 c, float kind, float shift) {
    if (kind < 0.5) {
        return 0.012 + 0.17 * smoothstep(0.40, 0.75, fbm(c * 2.6 + shift)) + 0.006 * noise(c * 70.0 + shift);
    } else if (kind < 1.5) {
        return 0.05 + 0.10 * fbm(c * 3.2 + shift) + 0.035 * pow(noise(c * 38.0 + shift), 1.6) + 0.018 * noise(c * 110.0 + shift);
    } else if (kind < 2.5) {
        float mesa = fbm(c * 2.4 + shift);
        return 0.012 + 0.085 * smoothstep(0.50, 0.56, mesa) + 0.03 * smoothstep(0.62, 0.65, mesa) + 0.012 * fbm(c * 14.0);
    }
    float ridge = 1.0 - abs(2.0 * fbm(c * 3.4 + shift) - 1.0);
    return 0.01 + 0.20 * ridge * ridge * fbm(c * 1.7 + shift + 4.0) + 0.012 * fbm(c * 26.0);
}

// One row of trees around the horizon, near enough to tell one from the other.
// x: whether there is a tree, y: whether that is its trunk, z: light and shade.
vec3 trees(vec2 c, float rise, float count, float tall, float shift, bool redwood) {
    float around = (atan(c.y, c.x) / 6.2831853 + 0.5) * count;
    vec3 found = vec3(0.0);
    for (int i = -1; i <= 1; i++) {
        float cell = floor(around) + float(i);
        float id = mod(cell, count);
        float own = hash(vec2(id, shift));
        float across = (around - cell - 0.5 - 0.55 * (hash(vec2(id, shift + 3.0)) - 0.5)) * 6.2831853 / count;
        float height = tall * (0.62 + 0.5 * own);
        float t = rise / height;
        if (t > 1.0) {
            continue;
        }
        float hand = across < 0.0 ? 3.0 : 7.0;
        float trunk;
        float crown;
        if (redwood) {
            // A straight trunk without branches far up, then one shelf of needles above the other.
            trunk = height * (0.030 * (1.20 - t) + 0.022 * exp(-max(t, 0.0) * 16.0));
            float shelf = fract(t * 13.0 + own * 5.0);
            float reach = pow(max(1.0 - t, 0.0), 0.7) * (0.16 + 1.0 * smoothstep(1.0, 0.25, shelf)) * (0.45 + 1.0 * noise(vec2(floor(t * 13.0 + own * 5.0) * 3.7, id * 5.0 + hand)));
            crown = height * 0.135 * reach * smoothstep(0.16, 0.62, t + 0.14 * own);
        } else {
            // A foot that spreads in the water, a wide flat crown, and moss hanging from it.
            trunk = height * (0.026 + 0.10 * exp(-max(t, 0.0) * 8.0));
            float puff = (t - 0.80) / 0.21;
            crown = height * 0.44 * sqrt(max(1.0 - puff * puff, 0.0)) * (0.70 + 0.5 * noise(vec2(t * 16.0, id * 3.0 + hand)));
            float strand = noise(vec2(across / height * 46.0 + id, 2.0));
            crown = max(crown, t < 0.72 && t > 0.70 - 0.34 * strand * strand ? height * 0.34 * step(0.35, strand) : 0.0);
        }
        float side = abs(across);
        float soft = 0.0012;
        float wood = 1.0 - smoothstep(trunk - soft, trunk + soft, side);
        float leaves = 1.0 - smoothstep(crown - soft, crown + soft, side);
        float here = max(wood, leaves);
        if (here > found.x) {
            float lit = 0.80 + 0.35 * noise(vec2(across, rise) * 260.0 / (0.4 + tall)) - 0.25 * across / max(max(trunk, crown), 1e-4) * 0.6;
            found = vec3(here, wood * (1.0 - leaves), lit);
        }
    }
    return found;
}

vec3 forest(vec3 color, vec3 dir, bool redwood, vec3 ground, vec3 horizon) {
    vec2 c = normalize(dir.xz + vec2(1e-5));
    float rise = dir.y / max(length(dir.xz), 1e-4);
    vec3 bark = redwood ? ground * vec3(1.40, 0.70, 0.62) : ground * vec3(0.95, 0.85, 0.80);
    // Woods too far away to see trees in.
    float far = (redwood ? 0.055 : 0.030) + 0.05 * fbm(c * 5.0 + 3.0) + 0.02 * noise(c * 60.0);
    color = mix(color, mix(ground, horizon, 0.80), 1.0 - smoothstep(far - 0.004, far + 0.004, rise));
    for (int i = 0; i < 3; i++) {
        float near = float(i);
        vec3 tree = redwood ? trees(c, rise, 104.0 - 32.0 * near, 0.24 + 0.20 * near, 5.0 + 11.0 * near, true)
                : trees(c, rise, 70.0 - 20.0 * near, 0.12 + 0.10 * near, 9.0 + 7.0 * near, false);
        vec3 surface = mix(ground * (redwood ? 0.42 : 0.40), bark * 0.62, tree.y) * tree.z;
        surface = mix(surface, horizon, 0.62 - 0.27 * near); // Distance.
        // Mist lies between the rows.
        surface = mix(surface, horizon, 0.45 * (1.0 - smoothstep(0.0, 0.07, rise)));
        color = mix(color, surface, tree.x);
    }
    float below = 1.0 - smoothstep(-0.004, 0.004, rise);
    vec3 floor_;
    if (redwood) {
        floor_ = mix(ground, horizon, 0.08) * (0.55 + 0.5 * fbm(c * 9.0 + rise * vec2(70.0, 50.0)));
    } else {
        float ripple = noise(vec2(c.x * 11.0 + c.y * 9.0, rise * 700.0 + Seconds * 0.35));
        floor_ = mix(ground * vec3(0.42, 0.50, 0.44), horizon, 0.20 + 0.18 * ripple);
    }
    color = mix(color, floor_, below);
    // A bank of fog that drifts along.
    float bank = fbm(vec2(atan(c.y, c.x) * 3.0 + Seconds * 0.01, rise * 9.0));
    float thick = (redwood ? 0.45 : 0.85) * exp(-abs(rise - 0.01) * (redwood ? 26.0 : 13.0));
    return mix(color, horizon, clamp(thick * (0.45 + 0.9 * bank), 0.0, 0.92));
}

vec3 landscape(vec3 color, vec3 dir, float kind, vec3 ground, vec3 horizon) {
    vec2 c = normalize(dir.xz + vec2(1e-5));
    float rise = dir.y / max(length(dir.xz), 1e-4);
    vec2 rock = c * 9.0 + rise * vec2(38.0, 26.0);
    for (int i = 0; i < 2; i++) {
        float near = float(i);
        float top = land(c, kind, 11.0 + near * 23.0) * (1.0 - 0.45 * near);
        float edge = 0.0025;
        vec3 surface = ground * (0.62 + 0.55 * fbm(rock * (1.0 + near)));
        if (kind > 1.5 && kind < 2.5) {
            surface *= 0.88 + 0.16 * sin(rise * 420.0 + 5.0 * noise(rock)); // Layers of stone.
        } else if (kind > 2.5) {
            surface = mix(surface * vec3(0.55, 0.62, 0.74), surface * 1.05, smoothstep(0.35, 0.6, fbm(rock * vec2(1.5, 0.6))));
        }
        if (kind > 0.5 && kind < 1.5) {
            surface *= 0.55 + 0.75 * noise(vec2(c.x + c.y, c.x - c.y) * 60.0 + rise * vec2(190.0, 130.0)); // Crowns of trees.
        }
        surface = mix(surface, horizon, 0.58 - 0.40 * near); // Distance.
        color = mix(color, surface, 1.0 - smoothstep(top - edge, top + edge, rise));
    }
    if (kind < 0.5) {
        // The tropics are islands.
        vec3 sea = mix(horizon * vec3(0.45, 0.78, 0.86), horizon, 0.25 + 0.2 * noise(vec2(c.x * 9.0 + c.y * 7.0, rise * 900.0 + Seconds * 0.6)));
        color = mix(color, sea, 1.0 - smoothstep(0.008, 0.011, rise));
    }
    float below = smoothstep(0.0, -0.12, rise);
    return mix(color, mix(ground, horizon, 0.2) * (0.8 + 0.3 * fbm(rock * 0.7)), below);
}

vec3 sky(vec3 dir, vec3 zenith, vec3 horizon, vec3 clouds, vec3 ground, vec2 air, float kind) {
    float up = max(dir.y, 0.0);
    vec3 color = mix(horizon, zenith, pow(up, 0.55));

    float clear = 1.0 - smoothstep(0.5, 0.95, air.x);
    if (Night > 0.0) {
        vec2 field = dir.xz / (1.0 + up) * 90.0;
        vec2 cell = floor(field);
        float star = hash(cell);
        float glint = smoothstep(0.35, 0.0, length(fract(field) - 0.5)) * step(0.955, star);
        color += glint * Night * clear * smoothstep(0.05, 0.3, up) * (0.55 + 0.45 * sin(Seconds * 1.5 + star * 900.0)) * vec3(0.85, 0.92, 1.0);
    }
    float toSun = dot(dir, SunDir);
    vec3 shaftLight = vec3(0.0);
    float shine = (1.0 - air.y) * (1.0 - 0.8 * smoothstep(0.55, 0.95, air.x)) * smoothstep(-0.12, 0.05, SunDir.y);
    vec3 sunlight = mix(vec3(1.0, 0.62, 0.32), vec3(1.0, 0.96, 0.86), smoothstep(0.0, 0.4, SunDir.y));
    color += sunlight * shine * (0.35 * pow(max(toSun, 0.0), 24.0) + 0.55 * pow(max(toSun, 0.0), 400.0));
    color = mix(color, sunlight * 1.1, shine * smoothstep(0.9988, 0.9992, toSun));
    float moon = smoothstep(0.9990, 0.9993, -toSun) * Night * clear;
    color = mix(color, vec3(0.86, 0.89, 0.95) * (0.85 + 0.2 * noise(dir.xy * 160.0)), moon);

    // High clouds. The low ones are layers of their own.
    if (dir.y > 0.0) {
        vec2 at = dir.xz / (up + 0.14) * 1.5 + CameraSpot.xz * 0.004 + Seconds * vec2(0.010, 0.006);
        float thick = fbm(at + 0.6 * fbm(at * 1.7));
        float cover = smoothstep(0.82 - 0.62 * air.x, 1.05 - 0.45 * air.x, thick);
        float shade = 0.78 + 0.34 * fbm(at * 2.3 + 5.0);
        color = mix(color, clouds * shade, cover * (0.55 + 0.4 * air.x) * smoothstep(0.02, 0.22, up));
    }
    if (kind > 4.5) {
        // Light falls through the mist between the redwoods in long shafts, all from where the sun is.
        vec3 across = normalize(cross(SunDir, vec3(0.13, 1.0, 0.07)));
        vec3 upward = cross(across, SunDir);
        float turn = atan(dot(dir, across), dot(dir, upward));
        float shafts = smoothstep(0.42, 0.78, noise(vec2(turn * 9.0, Seconds * 0.05)) * 0.65 + noise(vec2(turn * 23.0 + 4.0, Seconds * 0.08)) * 0.35);
        float close = pow(max(0.5 + 0.5 * toSun, 0.0), 5.0);
        shaftLight = sunlight * shafts * close * (1.0 - air.x * 0.55) * (1.0 - air.y) * smoothstep(-0.06, 0.12, SunDir.y) * smoothstep(-0.02, 0.10, dir.y);
    }
    color = kind > 3.5 ? forest(color, dir, kind > 4.5, ground, horizon) : landscape(color, dir, kind, ground, horizon);
    color = mix(color, horizon, air.y * (1.0 - 0.45 * up));
    return color + shaftLight * 0.34 * (1.0 - color * 0.6);
}

float bolt(vec3 dir) {
    float around = (atan(dir.z, dir.x) / 6.2831853 + 0.5) - hash(vec2(Strike, 3.0));
    around -= floor(around + 0.5);
    float y = dir.y;
    float path = 0.05 * (noise(vec2(y * 9.0, Strike)) - 0.5) + 0.025 * (noise(vec2(y * 31.0, Strike + 9.0)) - 0.5);
    float fork = path + (y < 0.42 ? (0.42 - y) * 0.16 * (hash(vec2(Strike, 5.0)) > 0.5 ? 1.0 : -1.0) + 0.02 * (noise(vec2(y * 40.0, Strike + 4.0)) - 0.5) : 9.0);
    float visible = smoothstep(0.02, 0.05, y) * smoothstep(0.85, 0.6, y);
    float main = smoothstep(0.0028, 0.0, abs(around - path)) + 0.25 * smoothstep(0.02, 0.0, abs(around - path));
    float side = 0.6 * smoothstep(0.0018, 0.0, abs(around - fork)) * step(0.12, y);
    return (main + side) * visible;
}

// Blocks from the opening of a tunnel.
float beside(vec4 entrance) {
    if (entrance.z <= 0.0) {
        return 99.0;
    }
    float along = dot(spot.xz, entrance.xy);
    float across = max(abs(dot(spot.xz, vec2(-entrance.y, entrance.x))) - entrance.z, 0.0);
    return along <= 0.0 ? 99.0 : length(vec2(across, max(spot.y - entrance.w, 0.0)));
}

bool doorway(vec4 entrance) {
    float along = dot(spot.xz, entrance.xy);
    float across = dot(spot.xz, vec2(-entrance.y, entrance.x));
    return entrance.z > 0.0 && along > 0.0 && abs(across) < entrance.z && spot.y > -1.6 && spot.y < entrance.w;
}

// The leaves of a hidden door carry the sky with them as they slide into the wall.
bool gone(vec4 entrance, float opened) {
    return doorway(entrance) && abs(dot(spot.xz, vec2(-entrance.y, entrance.x))) < entrance.z * opened;
}

// The outline of a hidden door, and the edges of its leaves while they move.
float outline(vec4 entrance, float opened, float noticed) {
    float along = dot(spot.xz, entrance.xy);
    float across = abs(dot(spot.xz, vec2(-entrance.y, entrance.x)));
    if (entrance.z <= 0.0 || along <= 0.0 || across > entrance.z + 0.04 || spot.y > entrance.w + 0.04 || spot.y < -0.1) {
        return 0.0;
    }
    float frame = min(abs(across - entrance.z), abs(spot.y - entrance.w));
    float leaf = across - entrance.z * opened;
    float line = noticed * (1.0 - smoothstep(0.02, 0.05, min(frame, leaf)));
    return opened > 0.0 && opened < 1.0 ? max(line, 1.0 - smoothstep(0.03, 0.09, leaf)) : line;
}

void main() {
    if (gone(Entrance0, Opened.x) || gone(Entrance1, Opened.y)) {
        discard;
    }
    // Unrolled from the top of the dome, so the panels keep their size all the way down.
    float polar = atan(length(spot.xz) / Size.x, max(spot.y - Wall, 0.0) / Size.y);
    float reach = (Size.x + Size.y) * 0.5;
    vec2 flat2 = normalize(spot.xz + vec2(1e-5)) * (polar * reach + max(Wall - spot.y, 0.0));
    float panel = max(3.5, reach / 7.0);
    vec4 hex = hexagon(flat2 / panel);
    vec2 middle = flat2 / panel - hex.xy;
    float edge = 0.5 - max(dot(abs(hex.xy), vec2(0.5, 0.8660254)), abs(hex.x));
    float own = hash(hex.zw * 7.0 + 3.0);

    // Panels light up from the top down, and take over a new climate from one side to the other.
    float down = length(middle) * panel / (reach * 1.5708);
    if (Power < 0.999 && min(down, 1.0) * 0.7 + own * 0.25 > Power) {
        discard;
    }
    float side = clamp(0.5 + 0.5 * dot(middle * panel, vec2(0.86, 0.51)) / (reach * 1.5708), 0.0, 1.0);
    float start = side * 0.80 + own * 0.10;
    float turned = Change >= 0.999 ? 1.0 : smoothstep(start, start + 0.10, Change);

    vec3 dir = normalize(spot - CameraSpot);
    vec3 color = vec3(0.0);
    if (turned < 1.0) {
        color += (1.0 - turned) * sky(dir, ZenithA, HorizonA, CloudsA, GroundA, AirA, Scenery.x);
    }
    if (turned > 0.0) {
        color += turned * sky(dir, ZenithB, HorizonB, CloudsB, GroundB, AirB, Scenery.y);
    }
    if (Flash > 0.0) {
        color = mix(color, vec3(0.80, 0.86, 1.0), Flash * 0.38);
        color = mix(color, vec3(0.95, 0.97, 1.0), clamp(bolt(dir), 0.0, 1.0) * Flash);
    }

    // What gives it away: seams, faint lines, and no two panels quite alike. They show only while the
    // panels are at work, or around a hidden door that somebody comes near.
    float shown = smoothstep(0.0, 0.06, Change) * (1.0 - smoothstep(0.90, 1.0, Change));
    shown = max(shown, 1.0 - smoothstep(0.7, 1.0, Power));
    shown = max(shown, Noticed.x * (1.0 - smoothstep(4.0, 9.0, beside(Entrance0))));
    shown = max(shown, Noticed.y * (1.0 - smoothstep(4.0, 9.0, beside(Entrance1))));
    float light = dot(color, vec3(0.3, 0.6, 0.1));
    float width = 0.028 / panel + 0.8 * fwidth(edge);
    float seam = 1.0 - smoothstep(width * 0.6, width * 1.4, edge);
    float thick = mix(AirA.y, AirB.y, turned); // Seams disappear in a storm, like everything else.
    color = mix(color, color + vec3(0.10, 0.12, 0.13) * (0.35 + light), shown * seam * 0.5 * (1.0 - 0.9 * smoothstep(0.4, 0.85, thick)));
    color *= 1.0 + (0.03 * own - 0.015) * shown;
    color *= 1.0 - 0.022 * shown * step(0.5, fract(gl_FragCoord.y / 3.0));
    float drawn = max(outline(Entrance0, Opened.x, Noticed.x), outline(Entrance1, Opened.y, Noticed.y));
    color = mix(color, vec3(0.62, 0.95, 1.0) * (0.35 + light), drawn * 0.6);
    float turning = 4.0 * turned * (1.0 - turned);
    color = mix(color, color * 0.35, turning * 0.8);
    color += vec3(0.25, 0.75, 0.85) * turning * (0.12 + 0.6 * seam);
    fragColor = vec4(color, 1.0);
}
