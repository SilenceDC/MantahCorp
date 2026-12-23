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
from motion import WAVE, animation, ground_speed, pod, pose_at, smooth, solve_hocked, solve_straight, step_path

CREAM = (226, 212, 186)
BLACK = (40, 41, 46)
STEEL = (66, 68, 75)
DARK = (27, 28, 32)

# Joints as (y, z), measured from the side view.
FRONT = {"hip": (14.4, -2.9), "knee": (8.3, -2.3), "ankle": (2.7, -3.9)}
REAR = {"hip": (15.6, 8.8), "knee": (10.0, 8.6), "hock": (5.3, 13.0), "ankle": (1.9, 11.6)}
LEG_X = 4.0
LEGS = {"front": lambda *a: solve_straight(FRONT, *a), "rear": lambda *a: solve_hocked(REAR, *a)}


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
    cream, riveted = armor(CREAM), armor(CREAM, rivets=True)
    chrome, white = metal((128, 130, 136)), flat((255, 255, 255))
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
    m.bone("lights", "body", (0, 18, 0))  # In the color of the eyes, so its state can be seen from every side.

    # Torso: black segments with cut corners, seen between the plates.
    for z0, z1, top, bottom, half in ((-9.5, -5.8, 20.0, 12.2, 3.0), (-5.8, -.8, 20.4, 11.4, 3.5), (-.8, 4.2, 20.2, 12.1, 3.3),
                                      (4.2, 8.2, 19.8, 13.2, 2.9), (8.2, 12.8, 19.2, 14.6, 2.4)):
        m.box("body", (-half, bottom + 1.3, z0), (half, top - 1, z1), ribbed)
        m.box("body", (-half + 1.2, bottom, z0 + .05), (half - 1.2, top, z1 - .05), ribbed)

    # Back plates, stepping down toward the tail.
    m.box("body", (-2.9, 20.2, -4.6), (2.9, 21.5, 3.6), armor(CREAM, detail=seam, rivets=True), (-1, 0, 0))
    m.box("body", (-1.7, 21.3, -3.4), (1.7, 21.95, 3.8), cream, (-1, 0, 0))
    m.box("body", (-2.6, 19.8, 3.4), (2.6, 21.2, 9.0), riveted, (-6, 0, 0))
    m.box("body", (-1.5, 20.9, 3.6), (1.5, 21.55, 9.2), cream, (-6, 0, 0))
    m.box("body", (-2.1, 18.9, 8.6), (2.1, 20.3, 13.2), cream, (-13, 0, 0))

    # Flank plates: a broad curved shell, a forward point, and a lower lip.
    m.pair("body", (3.3, 16.2, -3.6), (4.5, 19.7, 5.2), armor(CREAM, detail=seam, rivets=True))
    m.pair("body", (2.35, 19.4, -4.4), (4.35, 20.6, 5.0), cream, (0, 0, 32))
    m.pair("body", (3.2, 17.7, -6.8), (4.2, 19.9, -3.3), cream, (4, 0, 0))
    m.pair("body", (2.9, 18.6, -9.0), (3.7, 19.8, -6.5), cream, (4, 0, 0))
    m.pair("body", (3.2, 14.9, .4), (4.2, 16.4, 4.6), cream, (0, 0, -8))

    # Light strips along the flanks and one at the back of the spine.
    m.pair("body", (4.3, 18.05, -2.9), (4.62, 18.75, 1.9), flat(DARK))
    m.pair("lights", (4.35, 18.25, -2.6), (4.7, 18.55, 1.6), white)
    m.box("body", (-.9, 20.9, 7.9), (.9, 21.75, 9.5), flat(DARK), (-6, 0, 0))
    m.box("lights", (-.6, 21.2, 9.2), (.6, 21.55, 9.65), white, (-6, 0, 0))
    # Cooling fins on the back, and a short antenna.
    for z in (-2.4, -1.2, 0, 1.2, 2.4):
        m.box("body", (-1.15, 21.85, z - .22), (1.15, 22.25, z + .22), black, (-1, 0, 0))
    m.box("body", (1.75, 20.9, 6.2), (2.15, 23.4, 6.6), black, (-18, 0, 0))
    m.box("body", (1.65, 23.1, 6.95), (2.25, 23.6, 7.5), chrome, (-18, 0, 0))
    # Belly: a keel plate and hoses that run back to the hips.
    m.box("body", (-1.9, 11.0, -5.2), (1.9, 11.9, 1.0), cream, (-3, 0, 0))
    m.pair("body", (1.9, 12.2, -5.0), (2.5, 12.8, 5.4), black, (6, 0, 0))
    m.pair("body", (2.6, 13.3, -2.4), (3.1, 13.8, 6.8), black, (8, 0, 0))
    # Collar where the neck leaves the shoulders.
    m.pair("body", (1.2, 19.9, -8.6), (3.0, 20.7, -4.8), cream, (6, 0, 24))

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
    # Brow, cheek guards, a crest and sensors behind the eyes.
    m.pair("head_look", (1.2, 19.95, -20.2), (2.95, 20.5, -17.6), cream, (6, 0, -10))
    m.pair("head_look", (2.35, 17.6, -16.6), (2.95, 19.2, -13.4), cream, (4, 0, 6))
    m.pair("head_look", (.35, 20.7, -17.6), (.9, 21.15, -13.6), black, (3, 0, 0))
    m.pair("head_look", (2.4, 19.2, -13.6), (3.0, 20.2, -12.4), chrome)
    for y in (17.7, 18.3):
        m.box("head_look", (-1.5, y + .55, -20.6), (1.5, y + .85, -20.2), black)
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
    m.beam("front_#_upper", (12.4, -4.4), (8.5, -3.3), (3.6, 4.1), .55, chrome)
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
    m.beam("rear_#_upper", (14.0, 11.2), (10.0, 10.2), (3.5, 4.1), .6, chrome)
    hub(m, "rear_#_upper", (15.63, 9.1), 5.8, black, chrome)
    pod(m, "rear_#_upper", (16.0, 9.1), 3.7, (10.4, 9.4), 4.2, rim, shell)
    m.pair("rear_#_lower", (2.95, 9.0, 7.5), (4.95, 11.1, 9.7), joint)
    m.beam("rear_#_lower", knee, hock, (3.25, 4.75), 1.9, steel)
    m.beam("rear_#_lower", (9.0, 9.4), (6.3, 12.0), (3.0, 5.0), 2.5, metal((52, 54, 60)))
    m.pair("rear_#_hock", (3.05, 4.4, 12.1), (4.95, 6.2, 13.9), joint)
    m.beam("rear_#_hock", hock, ankle, (3.4, 4.6), 1.4, steel)
    m.beam("rear_#_hock", (5.6, 14.0), (2.4, 12.7), (3.8, 4.2), .4, chrome)
    foot(m, "rear_#_foot", ankle, steel, joint)
    m.bake()
    return m


def hub(m, bone, center, x, dark, bright):
    """The bearing a leg turns on: a dark ring with a bright cap."""
    y, z = center
    for turn in (0, 45):
        m.pair(bone, (x, y - 1.15, z - 1.15), (x + .22, y + 1.15, z + 1.15), dark, (turn, 0, 0))
    m.pair(bone, (x + .1, y - .6, z - .6), (x + .42, y + .6, z + .6), bright, (45, 0, 0))


def foot(m, bone, ankle, steel, joint):
    y, z = ankle
    m.pair(bone, (3.2, y - 1.1, z - 1.0), (4.8, y + .7, z + .8), joint)
    m.pair(bone, (2.9, .35, z - 2.6), (5.1, 1.55, z + .9), steel, (4, 0, 0))
    for x, spread in ((2.75, 12), (3.65, 0), (4.55, -12)):
        m.pair(bone, (x, .3, z - 4.3), (x + .7, 1.1, z - 2.2), steel, (6, spread, 0))
        m.pair(bone, (x + .1, 0, z - 5.3), (x + .6, .6, z - 3.9), metal((112, 106, 98)), (12, spread, 0), (x + .35, .3, z - 3.6))
    m.pair(bone, (3.6, 0, z + .5), (4.4, .8, z + 1.7), steel)


# --- Animations ---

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
            for part, turn in LEGS[kind](dy, dz, swing * 28 - pitch, swing).items():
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


def stand(rise, pitch, spread=0.0, front=0.0, rear=0.0):
    """A still pose with all feet on the ground."""
    pose = {"body": {"position": (0, rise, 0), "rotation": (pitch, 0, 0)}}
    for kind, back in (("front", front), ("rear", rear)):
        dy, dz = to_body(kind, 0, back, rise, pitch)
        for side in "lr":
            for part, turn in LEGS[kind](dy, dz, -pitch, 0).items():
                pose[f"{kind}_{side}_{part}"] = {"rotation": turn}
    return pose


def tail(p, sway, droop=0.0, beats=1):
    return {f"tail{i}": {"rotation": (droop, sway * math.sin(2 * math.pi * (p * beats - .1 * i)), 0)} for i in range(1, 5)}


# Ground covered per loop, in model pixels. BradEntity's speeds are set to match.
WALK = {"length": .70, "stance": .62, "travel": 11.0}
RUN = {"length": .45, "stance": .40, "travel": 14.0}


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
    # Now and then it puts its nose to the ground and follows a trace from side to side.
    down = lambda p: smooth(p * 6) - smooth(p * 6 - 5)
    sniff = breathing((-.25, 0), 5.0, .12, 2, lambda p: {
        **tail(p, 7, 3, 2), "neck": {"rotation": (34 * down(p), 16 * WAVE(p * 2) * down(p), 0)}, "head": {"rotation": (-6 * down(p) + 3 * WAVE(p * 5) * down(p), 12 * WAVE(p * 2, .06) * down(p), 0)},
        "jaw": {"rotation": (2 + 2 * WAVE(p * 5), 0, 0)}})
    alert = {"loop": True, "animation_length": .8, "bones": {
        "jaw": {"rotation": {"0.0": [22, 0, 0], "0.4": [26, 0, 0], "0.8": [22, 0, 0]}}}}
    return {"walk": walk, "run": run, "turn": turn, "idle": idle, "idle_check": sniff, "sit": sit, "charge": charge, "alert": alert}


if __name__ == "__main__":
    model, clips = build(), animations()
    model.write(clips)
    model.icon("brad", {"eyes": (90, 225, 255), "lights": (90, 225, 255)})
    print(f"brad: {model.cube_count()} cubes, texture {model.texture.shape[1]}x{model.texture.shape[0]}, bounds {[a.round(1).tolist() for a in model.bounds()]}")
    print(f"ground speed: walk {ground_speed(WALK):.4f}, run {ground_speed(RUN):.4f} blocks/tick")
    if len(sys.argv) > 1:
        out = Path(sys.argv[1])
        out.mkdir(parents=True, exist_ok=True)
        eyes = {"eyes": (90, 225, 255), "lights": (90, 225, 255)}
        for name, yaw, pitch in (("side", 90, 0), ("front", 0, 5), ("quarter", 40, 18), ("back", 215, 25)):
            model.preview(out / f"{name}.png", yaw=yaw, pitch=pitch, tint=eyes)
        for clip in ("walk", "run"):
            for i in range(4):
                model.preview(out / f"{clip}{i}.png", pose_at(clips[clip], clips[clip]["animation_length"] * i / 4), 90, 0, (560, 330), 11, tint=eyes)
        for clip in ("idle", "idle_check", "sit", "charge", "alert"):
            model.preview(out / f"{clip}.png", pose_at(clips[clip], 1.6 if clip == "idle_check" else .3), 65, 10, (560, 330), 11, tint=eyes)
