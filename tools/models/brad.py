"""The normal B.R.A.D.: an original quadruped shaped after the notes in docs/DESIGN.md.

    python3 tools/models/brad.py            writes the model, texture and animations
    python3 tools/models/brad.py <folder>   also draws previews there
"""
import math
import sys
from pathlib import Path

import numpy as np

import kit
from kit import Model, armor, flat, metal, rubber

CREAM = (226, 212, 186)
BLACK = (40, 41, 46)
STEEL = (66, 68, 75)
DARK = (27, 28, 32)

# Joints as (y, z), measured from the side view.
FRONT = {"hip": (14.4, -2.9), "knee": (8.3, -2.3), "ankle": (2.7, -3.9)}
REAR = {"hip": (15.6, 8.8), "knee": (10.0, 8.6), "hock": (5.3, 13.0), "ankle": (1.9, 11.6)}
LEG_X = 4.0


def slots(count, vertical, sides=("east", "west")):
    """Dark ventilation slots in the middle of a face."""
    def detail(art, face, w, h):
        if face not in sides:
            return
        if vertical:
            step = 3
            left = (w - count * step) // 2
            for i in range(count):
                art[int(h * .3):int(h * .75), left + i * step:left + i * step + 2, :3] = DARK
        else:
            step = 4
            top = (h - count * step) // 2
            for i in range(count):
                art[top + i * step:top + i * step + 2, int(w * .15):int(w * .85), :3] = np.array(CREAM) * .42
                art[top + i * step + 2, int(w * .15):int(w * .85), :3] *= 1.06
    return detail


def bolt(art, face, w, h):
    if face in ("east", "west") and min(w, h) >= 7:
        yy, xx = np.mgrid[0:h, 0:w]
        r = np.hypot(xx - (w - 1) / 2, yy - (h - 1) / 2)
        size = min(w, h) / 2 - 1.2
        art[(r < size) & (r >= size - 1.3), :3] *= .5
        art[r < size - 1.3, :3] *= 1.25
        art[r < 1.2, :3] *= .4


def grille(art, face, w, h):
    if face == "north":
        for y in range(2, h - 1, 2):
            art[y, 2:-2, :3] *= .45


def seam(art, face, w, h):
    if face == "up" and h > 12:
        art[h // 2, :, :3] *= .62
    if face in ("east", "west") and w > 24:
        art[1:-1, int(w * .62), :3] *= .66
        art[1:-1, int(w * .62) + 1, :3] *= 1.05


def build():
    m = Model("brad")
    cream = armor(CREAM)
    black, ribbed = rubber(BLACK), rubber(BLACK, ribs=4, direction="x")
    steel, joint = metal(STEEL), metal(STEEL, bolt)

    m.bone("root", None, (0, 0, 0))
    m.bone("body", "root", (0, 15, 2))
    m.bone("neck", "body", (0, 16.5, -7.5))
    m.bone("neck_look", "neck", (0, 16.5, -7.5))
    m.bone("head", "neck_look", (0, 18.2, -13.0))
    m.bone("head_look", "head", (0, 18.2, -13.0))
    m.bone("jaw", "head_look", (0, 18.0, -13.8))
    m.bone("eyes", "head_look", (0, 19.4, -18.5))

    # Torso: black segments with cut corners, seen between the plates.
    for z0, z1, top, bottom, half in ((-9.5, -5.8, 20.0, 12.2, 3.0), (-5.8, -.8, 20.4, 11.4, 3.5), (-.8, 4.2, 20.2, 12.1, 3.3),
                                      (4.2, 8.2, 19.8, 13.2, 2.9), (8.2, 12.8, 19.2, 14.6, 2.4)):
        m.box("body", (-half, bottom + 1.3, z0), (half, top - 1, z1), ribbed)
        m.box("body", (-half + 1.2, bottom, z0 + .05), (half - 1.2, top, z1 - .05), ribbed)

    # Back plates, stepping down toward the tail.
    m.box("body", (-2.9, 20.2, -4.6), (2.9, 21.5, 3.6), armor(CREAM, detail=seam), (-1, 0, 0))
    m.box("body", (-1.7, 21.3, -3.4), (1.7, 21.95, 3.8), cream, (-1, 0, 0))
    m.box("body", (-2.6, 19.8, 3.4), (2.6, 21.2, 9.0), cream, (-6, 0, 0))
    m.box("body", (-1.5, 20.9, 3.6), (1.5, 21.55, 9.2), cream, (-6, 0, 0))
    m.box("body", (-2.1, 18.9, 8.6), (2.1, 20.3, 13.2), cream, (-13, 0, 0))

    # Flank plates: a broad curved shell, a forward point, and a lower lip.
    m.pair("body", (3.3, 16.2, -3.6), (4.5, 19.7, 5.2), armor(CREAM, detail=seam))
    m.pair("body", (2.35, 19.4, -4.4), (4.35, 20.6, 5.0), cream, (0, 0, 32))
    m.pair("body", (3.2, 17.7, -6.8), (4.2, 19.9, -3.3), cream, (4, 0, 0))
    m.pair("body", (2.9, 18.6, -9.0), (3.7, 19.8, -6.5), cream, (4, 0, 0))
    m.pair("body", (3.2, 14.9, .4), (4.2, 16.4, 4.6), cream, (0, 0, -8))

    # Neck: tapering black core, tendons along the sides, ridge on top.
    for z0, z1, top, bottom, half in ((-10.2, -7.0, 20.0, 13.2, 2.7), (-12.0, -9.8, 19.8, 14.8, 2.3), (-13.9, -11.7, 19.6, 16.6, 1.8)):
        m.box("neck_look", (-half, bottom, z0), (half, top, z1), ribbed)
    for start, end in (((18.6, -13.4), (17.4, -6.8)), ((17.8, -13.4), (15.4, -7.0)), ((17.0, -13.2), (13.6, -7.4))):
        m.beam("neck_look", start, end, (2.0, 3.05), .9, black)
    for z, height in ((-12.4, .8), (-10.4, 1.2), (-8.2, 1.0)):
        m.box("neck_look", (-.7, 19.4, z - .7), (.7, 20.0 + height, z + .7), black, (-12, 0, 0))

    # Head: a flat wedge with a split jaw.
    side_vents = armor(CREAM, detail=slots(5, True))
    m.box("head_look", (-2.5, 18.9, -17.2), (2.5, 20.5, -13.0), side_vents, (2, 0, 0))
    m.box("head_look", (-2.6, 18.85, -20.4), (2.6, 20.2, -17.0), cream, (4, 0, 0))
    m.box("head_look", (-1.7, 20.2, -18.6), (1.7, 20.8, -13.4), cream, (3, 0, 0))
    m.box("head_look", (-2.1, 18.0, -19.4), (2.1, 19.0, -13.2), black)
    m.box("head_look", (-1.3, 17.3, -13.9), (1.3, 19.4, -12.6), joint)
    m.pair("head_look", (1.75, 18.75, -20.55), (2.75, 19.85, -18.5), flat(DARK))
    m.pair("eyes", (1.95, 19.0, -20.7), (2.85, 19.6, -18.9), flat((255, 255, 255)))
    m.box("jaw", (-2.3, 16.7, -19.4), (2.3, 18.1, -13.4), cream, (-2, 0, 0))
    m.box("jaw", (-1.9, 16.2, -18.2), (1.9, 16.9, -13.8), cream, (-5, 0, 0))
    m.box("jaw", (-1.8, 16.8, -20.3), (1.8, 18.35, -19.2), metal((150, 143, 128), grille))
    m.box("jaw", (-1.9, 17.9, -19.2), (1.9, 18.2, -13.6), flat(DARK))

    # Tail: overlapping plates over a dark spine.
    parent, y, z = "body", 19.2, 12.4
    for i, (length, half, thick) in enumerate(((2.9, 1.8, 1.3), (2.6, 1.5, 1.15), (2.4, 1.15, 1.0), (2.2, .75, .8))):
        name = m.bone(f"tail{i + 1}", parent, (0, y, z))
        slope = math.radians(12 + 4 * i)
        y1, z1 = y - length * math.sin(slope), z + length * math.cos(slope)
        turn = (-(12 + 4 * i), 0, 0)
        middle = np.array([0, (y + y1) / 2, (z + z1) / 2])
        m.box(name, middle - (half, thick * .1, length / 2), middle + (half, thick * .9, length / 2 + .35), cream, turn, middle)
        m.box(name, middle - (half * .7, thick * .8, length / 2 + .2), middle + (half * .7, 0, length / 2), ribbed, turn, middle)
        parent, y, z = name, y1, z1

    rim = armor(tuple(c * .87 for c in CREAM), edge=False, wear=0, shade=False)
    shell = armor(CREAM, edge=False, wear=0, shade=False)
    # Front legs.
    hip, knee, ankle = FRONT["hip"], FRONT["knee"], FRONT["ankle"]
    m.bone("front_l_upper", "body", (LEG_X, *hip))
    m.bone("front_r_upper", "body", (-LEG_X, *hip))
    for s, x in (("l", LEG_X), ("r", -LEG_X)):
        m.bone(f"front_{s}_lower", f"front_{s}_upper", (x, *knee))
        m.bone(f"front_{s}_foot", f"front_{s}_lower", (x, *ankle))
    m.pair("front_#_upper", (2.9, 13.2, -4.3), (4.6, 15.8, -1.5), joint)
    m.beam("front_#_upper", hip, knee, (3.2, 4.7), 2.1, steel)
    pod(m, "front_#_upper", (13.5, -2.9), 3.0, (7.9, -1.9), 4.4, rim, shell, armor(CREAM, edge=False, detail=slots(3, False), wear=0, shade=False))
    m.pair("front_#_lower", (2.95, 7.2, -3.4), (4.95, 9.3, -1.3), joint)
    m.beam("front_#_lower", knee, ankle, (3.3, 4.7), 1.5, steel)
    m.beam("front_#_lower", (7.0, -2.85), (4.6, -3.55), (3.0, 5.0), 2.5, metal((52, 54, 60)))
    m.beam("front_#_lower", (7.4, -1.2), (3.4, -2.7), (3.75, 4.25), .5, metal((120, 122, 128)))
    foot(m, "front_#_foot", ankle, steel, joint)

    # Rear legs.
    hip, knee, hock, ankle = (REAR[k] for k in ("hip", "knee", "hock", "ankle"))
    for s, x in (("l", LEG_X), ("r", -LEG_X)):
        m.bone(f"rear_{s}_upper", "body", (x, *hip))
        m.bone(f"rear_{s}_lower", f"rear_{s}_upper", (x, *knee))
        m.bone(f"rear_{s}_hock", f"rear_{s}_lower", (x, *hock))
        m.bone(f"rear_{s}_foot", f"rear_{s}_hock", (x, *ankle))
    m.pair("rear_#_upper", (2.3, 14.2, 7.4), (4.4, 17.0, 10.2), joint)
    m.beam("rear_#_upper", hip, knee, (3.1, 4.7), 2.4, steel)
    pod(m, "rear_#_upper", (16.0, 9.1), 3.7, (10.4, 9.4), 4.2, rim, shell)
    m.pair("rear_#_lower", (2.95, 9.0, 7.5), (4.95, 11.1, 9.7), joint)
    m.beam("rear_#_lower", knee, hock, (3.25, 4.75), 1.9, steel)
    m.beam("rear_#_lower", (9.0, 9.4), (6.3, 12.0), (3.0, 5.0), 2.5, metal((52, 54, 60)))
    m.pair("rear_#_hock", (3.05, 4.4, 12.1), (4.95, 6.2, 13.9), joint)
    m.beam("rear_#_hock", hock, ankle, (3.4, 4.6), 1.4, steel)
    foot(m, "rear_#_foot", ankle, steel, joint)
    m.bake()
    return m


def disc(m, bone, center, radius, x0, x1, paint):
    """A clean octagon seen from the side: four crossed bars whose corners share one circle."""
    (cy, cz), long, short = center, radius * math.cos(math.pi / 8), radius * math.sin(math.pi / 8)
    for i, angle in enumerate((0, 45, 90, -45)):
        m.pair(bone, (x0, cy - long, cz - short), (x1 - i * .02, cy + long, cz + short), paint, (angle, 0, 0))


def pod(m, bone, center, radius, tip, x, rim, paint, detail=None):
    """A rounded shell: an octagon that tapers to a tip, with a smaller raised octagon on top."""
    cy, cz = center
    disc(m, bone, center, radius, x - .3, x + 1.0, rim)
    for i, sign in enumerate((-1, 1)):
        m.beam(bone, (cy, cz + sign * radius * .50), (tip[0], tip[1] + sign * .55), (x - .3, x + .96 - i * .02), radius * .84, rim)
    disc(m, bone, (cy - radius * .1, cz), radius * .72, x + .8, x + 1.65, paint)
    if detail:
        m.pair(bone, (x + 1, cy - 1.7, cz - .75), (x + 1.7, cy + 1.3, cz + .75), detail)


def foot(m, bone, ankle, steel, joint):
    y, z = ankle
    m.pair(bone, (3.2, y - 1.1, z - 1.0), (4.8, y + .7, z + .8), joint)
    m.pair(bone, (2.9, .35, z - 2.6), (5.1, 1.55, z + .9), steel, (4, 0, 0))
    for x, spread in ((2.75, 12), (3.65, 0), (4.55, -12)):
        m.pair(bone, (x, .3, z - 4.3), (x + .7, 1.1, z - 2.2), steel, (6, spread, 0))
        m.pair(bone, (x + .1, 0, z - 5.3), (x + .6, .6, z - 3.9), metal((112, 106, 98)), (12, spread, 0), (x + .35, .3, z - 3.6))
    m.pair(bone, (3.6, 0, z + .5), (4.4, .8, z + 1.7), steel)


# --- Leg solving, in the (y, z) plane ---

def heading(a, b):
    """The file rotation that turns 'up' onto the direction from b to a."""
    return math.degrees(math.atan2(-(a[1] - b[1]), a[0] - b[0]))


def two_bones(start, end, upper, lower, bend):
    """The middle joint of a two-part limb. bend is +1 to fold it toward +z, -1 toward -z."""
    dy, dz = end[0] - start[0], end[1] - start[1]
    reach = min(math.hypot(dy, dz), (upper + lower) * .999)
    along = (upper ** 2 - lower ** 2 + reach ** 2) / (2 * reach)
    out = math.sqrt(max(0, upper ** 2 - along ** 2))
    scale = math.hypot(dy, dz)
    uy, uz = dy / scale, dz / scale
    ny, nz = (-uz, uy) if uy > 0 else (uz, -uy)
    if nz * bend < 0:
        ny, nz = -ny, -nz
    return start[0] + uy * along + ny * out, start[1] + uz * along + nz * out


def distance(a, b):
    return math.hypot(a[0] - b[0], a[1] - b[1])


def solve(kind, dy, dz, foot_pitch, lift, lean=0.0):
    """Bone rotations that put the ankle dy above and dz behind its rest place, seen from the body.

    lift bends the hock while the foot is in the air. foot_pitch is the foot's angle to the ground.
    """
    joints = FRONT if kind == "front" else REAR
    target = (joints["ankle"][0] + dy, joints["ankle"][1] + dz)
    if kind == "front":
        middle = two_bones(joints["hip"], target, distance(joints["hip"], joints["knee"]), distance(joints["knee"], joints["ankle"]), 1)
        chain = [("upper", "hip", "knee", joints["hip"], middle), ("lower", "knee", "ankle", middle, target)]
    else:
        # The hock swings with the leg: it follows the foot back and folds when lifted.
        rest = heading(joints["hock"], joints["ankle"])
        angle = math.radians(rest + dz * 2.2 - lift * 30 + lean)
        size = distance(joints["hock"], joints["ankle"])
        hock = (target[0] + size * math.cos(angle), target[1] - size * math.sin(angle))
        middle = two_bones(joints["hip"], hock, distance(joints["hip"], joints["knee"]), distance(joints["knee"], joints["hock"]), -1)
        chain = [("upper", "hip", "knee", joints["hip"], middle), ("lower", "knee", "hock", middle, hock), ("hock", "hock", "ankle", hock, target)]
    result, before = {}, 0.0
    for name, a, b, now_a, now_b in chain:
        turn = heading(now_a, now_b) - heading(joints[a], joints[b])
        turn = (turn + 180) % 360 - 180
        result[name] = (turn - before, 0, 0)
        before = turn
    result["foot"] = (foot_pitch - before, 0, 0)
    return result


# --- Animations ---

def smooth(t):
    t = min(1, max(0, t))
    return t * t * (3 - 2 * t)


def step_path(phase, stance, travel, height):
    """Foot offset (up, back) and swing amount. In stance the foot moves back at a constant speed."""
    phase %= 1
    if phase < stance:
        return 0.0, -travel / 2 + travel * phase / stance, 0.0
    t = (phase - stance) / (1 - stance)
    return height * math.sin(math.pi * t) ** 1.2, travel / 2 - travel * smooth(t), math.sin(math.pi * t)


def gait(length, stance, travel, height, offsets, body, samples=24, extra=None):
    """A looping gait. body(p) returns (height change, pitch) at cycle position p."""
    frames = []
    for i in range(samples):
        p = i / samples
        rise, pitch = body(p)
        pose = {"body": {"position": (0, rise, 0), "rotation": (pitch, 0, 0)}}
        for leg, offset in offsets.items():
            kind, side = leg.split("_")
            up, back, swing = step_path(p + offset, stance, travel, height)
            dy, dz = to_body(kind, up, back, rise, pitch)
            for part, turn in solve(kind, dy, dz, swing * 28 - pitch, swing).items():
                pose[f"{leg}_{part}"] = {"rotation": turn}
        if extra:
            for bone, change in extra(p).items():
                pose[bone] = change
        frames.append(pose)
    return animation(frames, length)


def to_body(kind, up, back, rise, pitch):
    """A ground-space ankle offset as the tilted and raised body sees it."""
    ankle = (FRONT if kind == "front" else REAR)["ankle"]
    pivot = np.array([0, 15, 2])
    point = np.array([0, ankle[0] + up - rise, ankle[1] + back])
    local = kit.rotation((pitch, 0, 0)).T @ (point - pivot) + pivot
    return local[1] - ankle[0], local[2] - ankle[1]


def animation(frames, length, loop=True):
    bones = {}
    for name in sorted({b for f in frames for b in f}):
        for channel in ("rotation", "position"):
            samples = [np.array(f.get(name, {}).get(channel, (0, 0, 0)), float) for f in frames]
            if any(np.any(np.abs(s) > .005) for s in samples):
                bones.setdefault(name, {})[channel] = kit.track(samples, length)
    return {"loop": loop, "animation_length": length, "bones": bones}


def stand(rise, pitch, spread=0.0, front=0.0, rear=0.0):
    """A still pose with all feet on the ground."""
    pose = {"body": {"position": (0, rise, 0), "rotation": (pitch, 0, 0)}}
    for kind, back in (("front", front), ("rear", rear)):
        dy, dz = to_body(kind, 0, back, rise, pitch)
        for side in "lr":
            for part, turn in solve(kind, dy, dz, -pitch, 0).items():
                pose[f"{kind}_{side}_{part}"] = {"rotation": turn}
    return pose


def tail(p, sway, droop=0.0, beats=1):
    return {f"tail{i}": {"rotation": (droop, sway * math.sin(2 * math.pi * (p * beats - .1 * i)), 0)} for i in range(1, 5)}


WAVE = lambda p, shift=0.0: math.sin(2 * math.pi * (p + shift))

# Ground covered per loop, in model pixels. BradEntity's speeds are set to match.
WALK = {"length": .70, "stance": .62, "travel": 11.0}
RUN = {"length": .45, "stance": .40, "travel": 14.0}


def ground_speed(gait_):
    """Blocks per tick at which the planted feet do not slide."""
    return gait_["travel"] / gait_["stance"] / 16 / (gait_["length"] * 20)


def animations():
    walk = gait(WALK["length"], WALK["stance"], WALK["travel"], 2.6,
                {"rear_l": 0, "front_l": .75, "rear_r": .5, "front_r": .25},
                lambda p: (-.35 + .22 * WAVE(2 * p), .6 * WAVE(2 * p, .2)),
                extra=lambda p: {**tail(p, 3.5), "neck": {"rotation": (1.6 * WAVE(2 * p, .35), 0, 0)}, "head": {"rotation": (-1.6 * WAVE(2 * p, .3), 0, 0)}})
    run = gait(RUN["length"], RUN["stance"], RUN["travel"], 4.0,
               {"rear_l": 0, "rear_r": .12, "front_l": .52, "front_r": .64},
               lambda p: (-.9 + .9 * WAVE(p, .1), 4.0 * WAVE(p, .33)),
               extra=lambda p: {**tail(p, 1.5, 4 + 4 * WAVE(p)), "neck": {"rotation": (6 - 4 * WAVE(p, .33), 0, 0)}, "head": {"rotation": (-6, 0, 0)}})
    turn = gait(.6, .6, 1.5, 2.0, {"rear_l": 0, "front_r": 0, "rear_r": .5, "front_l": .5},
                lambda p: (-.4 + .15 * WAVE(2 * p), 0), extra=lambda p: tail(p, 4))

    def breathing(base, length, depth, beats, extra):
        frames = []
        for i in range(32):
            p = i / 32
            pose = stand(base[0] + depth * WAVE(p * beats), *base[1:])
            pose.update(extra(p))
            frames.append(pose)
        return animation(frames, length)

    scan = lambda p: 13 * smooth(p * 8 - .8) - 26 * smooth(p * 8 - 3.2) + 13 * smooth(p * 8 - 6)
    idle = breathing((-.25, 0), 6.4, .16, 3, lambda p: {
        **tail(p, 5), "neck": {"rotation": (1.2 * WAVE(p, .2), scan(p) * .4, 0)}, "head": {"rotation": (-1.2 * WAVE(p, .2), scan(p) * .6, 0)},
        "jaw": {"rotation": (1.2 + 1.2 * WAVE(p * 3), 0, 0)}})
    # Sitting: hindquarters down, chest up, neck and head level again.
    sit = breathing((-5.2, -27, 0, .6, -4.2), 4.0, .10, 1, lambda p: {
        **tail(p, 6, 12), "neck": {"rotation": (15, 0, 0)}, "head": {"rotation": (12 + .8 * WAVE(p), 0, 0)}})
    # Charging: crouched low and still, with a slow pulse.
    charge = breathing((-6.6, 0, 0, -2.2, 1.0), 3.2, .18, 1, lambda p: {
        **tail(p, 0, -5), "neck": {"rotation": (17, 0, 0)}, "head": {"rotation": (-10 + 1.0 * WAVE(p, .25), 0, 0)}})
    alert = {"loop": True, "animation_length": .8, "bones": {
        "jaw": {"rotation": {"0.0": [22, 0, 0], "0.4": [26, 0, 0], "0.8": [22, 0, 0]}}}}
    return {"walk": walk, "run": run, "turn": turn, "idle": idle, "sit": sit, "charge": charge, "alert": alert}


def pose_at(anim, time):
    pose = {}
    for bone, channels in anim["bones"].items():
        for channel, keys in channels.items():
            if isinstance(keys, dict):
                times = [float(k) for k in keys]
                values = np.array(list(keys.values()), float)
                keys = [np.interp(time, times, values[:, i]) for i in range(3)]
            pose.setdefault(bone, {})[channel] = keys
    return pose


if __name__ == "__main__":
    model, clips = build(), animations()
    model.write(clips)
    model.icon("brad", {"eyes": (90, 225, 255)})
    print(f"brad: {model.cube_count()} cubes, texture {model.texture.shape[1]}x{model.texture.shape[0]}, bounds {[a.round(1).tolist() for a in model.bounds()]}")
    print(f"ground speed: walk {ground_speed(WALK):.4f}, run {ground_speed(RUN):.4f} blocks/tick")
    if len(sys.argv) > 1:
        out = Path(sys.argv[1])
        out.mkdir(parents=True, exist_ok=True)
        eyes = {"eyes": (90, 225, 255)}
        for name, yaw, pitch in (("side", 90, 0), ("front", 0, 5), ("quarter", 40, 18), ("back", 215, 25)):
            model.preview(out / f"{name}.png", yaw=yaw, pitch=pitch, tint=eyes)
        for clip in ("walk", "run"):
            for i in range(4):
                model.preview(out / f"{clip}{i}.png", pose_at(clips[clip], clips[clip]["animation_length"] * i / 4), 90, 0, (560, 330), 11, tint=eyes)
        for clip in ("idle", "sit", "charge", "alert"):
            model.preview(out / f"{clip}.png", pose_at(clips[clip], .3), 65, 10, (560, 330), 11, tint=eyes)
