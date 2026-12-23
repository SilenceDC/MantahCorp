"""The B.R.A.D.-X: an original guard that walks upright and runs on all fours, shaped after the notes in docs/DESIGN.md.

    python3 tools/models/brad_x.py            writes the model, texture and animations
    python3 tools/models/brad_x.py <folder>   also draws previews there
"""
import math
import sys
from pathlib import Path

import numpy as np

import kit
from brad import bolt
from kit import Model, armor, flat, metal, rubber
from motion import WAVE, animation, disc, ground_speed, pod, pose_at, smooth, solve_limb, step_path

PLATE = (76, 79, 88)
RIM = (55, 58, 65)
BLACK = (33, 34, 39)
STEEL = (88, 92, 100)
DARK = (17, 18, 21)
BRONZE = (140, 112, 80)
RED = (214, 44, 34)

LEG = {"hip": (20.5, .4), "knee": (13.4, -2.8), "hock": (7.0, 3.6), "ankle": (2.1, .6)}
LEG_X = 3.6
SHOULDER, ELBOW, WRIST = (31.0, -2.2), (23.6, -.4), (17.0, -3.0)
ARM_X = 6.3
ARM = {"hip": SHOULDER, "knee": ELBOW, "ankle": WRIST}
WAIST = np.array([0, 23.5, .4])
PIVOT = np.array([0, 20.5, .4])
MOUTH = (0, 34.6, -10.6)


def lamp(art, face, w, h):
    """A small red status light."""
    if face == "north" and w > 8 and h > 5:
        art[2:4, 2:7, :3] = RED


def status(art, face, w, h):
    """A small light at the back of each cheek."""
    if face in ("east", "west") and w > 12 and h > 7:
        at = slice(w - 7, w - 4) if face == "east" else slice(4, 7)
        art[3:5, at, :3] = RED


def ribs(art, face, w, h):
    if face == "north":
        for y in range(1, h - 1, 4):
            art[y:y + 2, int(w * .12):int(w * .88), :3] *= .5


def build():
    m = Model("brad_x")
    plate, rim = armor(PLATE, rivets=True), armor(RIM)
    shell = armor(PLATE, edge=False, wear=0, shade=False)
    edge = armor(RIM, edge=False, wear=0, shade=False)
    black, ribbed = rubber(BLACK), rubber(BLACK, ribs=4)
    steel, joint, bronze = metal(STEEL), metal(STEEL, bolt), metal(BRONZE)

    m.bone("root", None, (0, 0, 0))
    m.bone("body", "root", PIVOT)
    m.bone("chest", "body", (0, 23.5, .4))
    m.bone("neck", "chest", (0, 32.0, -2.4))
    m.bone("neck_look", "neck", (0, 32.0, -2.4))
    m.bone("head", "neck_look", (0, 36.4, -7.0))
    m.bone("head_look", "head", (0, 36.4, -7.0))
    m.bone("jaw", "head_look", (0, 35.7, -7.6))
    m.bone("eyes", "head_look", (0, 37.4, -9.4))
    m.bone("mouth", "head_look", MOUTH)
    m.bone("lights", "chest", (0, 29, 0))  # In the color of the eyes, so its state can be seen from every side.

    # Pelvis and waist.
    m.box("body", (-2.6, 18.6, -1.8), (2.6, 22.0, 2.4), steel)
    m.box("body", (-1.7, 17.2, -1.5), (1.7, 19.2, 1.9), black)
    m.box("body", (-2.1, 18.4, -2.5), (2.1, 21.2, -1.5), plate, (8, 0, 0))
    m.box("body", (-1.6, 19.0, 2.0), (1.6, 22.4, 3.1), plate, (-8, 0, 0))
    for y, half in ((21.6, 2.2), (23.0, 2.35), (24.4, 2.6)):
        m.box("chest", (-half, y, -1.7 - (y - 21.6) * .15), (half, y + 1.2, 1.9), ribbed)
    for x in (1.2,):
        m.pair("chest", (x, 21.4, 1.6), (x + .8, 27.0, 2.5), steel)

    # Chest: broad at the shoulders, leaning forward.
    m.box("chest", (-3.6, 25.4, -2.8), (3.6, 28.4, 2.4), black, (4, 0, 0))
    m.box("chest", (-4.5, 27.8, -3.6), (4.5, 32.0, 2.6), black, (4, 0, 0))
    m.box("chest", (-3.0, 25.2, -3.6), (3.0, 27.7, -2.5), armor(RIM, detail=ribs), (-9, 0, 0))
    m.pair("chest", (.15, 27.6, -4.7), (4.6, 31.4, -3.2), armor(PLATE, detail=lamp), (4, -10, 0))
    m.pair("chest", (.5, 31.0, -4.2), (4.2, 32.5, -1.2), plate, (22, -6, 0))
    m.pair("chest", (3.2, 25.6, -2.4), (4.4, 28.6, 1.8), plate, (0, 0, -10))
    # Power pack on the back.
    m.box("chest", (-3.4, 26.4, 2.2), (3.4, 31.8, 3.9), plate, (4, 0, 0))
    m.box("chest", (-1.9, 27.2, 3.6), (1.9, 31.0, 4.8), rim, (4, 0, 0))
    m.pair("chest", (2.2, 27.0, 3.6), (2.9, 30.8, 4.4), bronze, (4, 0, 0))
    m.box("chest", (-2.6, 31.4, -1.8), (2.6, 33.0, 2.6), rim, (8, 0, 0))

    # Light strips: one down the pack, one on each side of the chest.
    white, chrome = flat((255, 255, 255)), metal((138, 142, 150))
    m.box("chest", (-.6, 27.6, 4.7), (.6, 30.7, 4.95), flat(DARK), (4, 0, 0))
    m.box("lights", (-.25, 27.9, 4.75), (.25, 30.4, 5.1), white, (4, 0, 0))
    m.pair("chest", (4.35, 28.3, -1.9), (4.75, 29.1, 1.7), flat(DARK), (4, 0, 0))
    m.pair("lights", (4.4, 28.55, -1.6), (4.85, 28.85, 1.4), white, (4, 0, 0))
    # Exhausts and hoses.
    m.pair("chest", (2.0, 31.2, 2.6), (3.0, 33.3, 3.7), rim, (-14, 0, 0))
    m.pair("chest", (2.2, 33.1, 3.0), (2.8, 33.6, 3.6), flat(DARK), (-14, 0, 0))
    m.pair("chest", (2.4, 22.0, -1.9), (3.0, 26.4, -1.3), black, (-6, 0, -8))
    m.pair("chest", (.9, 21.8, 2.3), (1.5, 26.8, 2.9), bronze, (4, 0, 0))
    # Abdominal plates that slide over each other when it bends.
    for y, half in ((21.7, 1.5), (23.1, 1.8), (24.5, 2.1)):
        m.box("chest", (-half, y, -2.6 - (y - 21.6) * .2), (half, y + 1.1, -1.5), plate, (-10, 0, 0))
    # Hip guards.
    m.pair("body", (2.3, 19.8, -2.6), (3.1, 22.4, -.6), plate, (6, 0, -8))

    # Neck: as wide as the head, rising out of a collar.
    for y, z, half, tall in ((31.8, -2.4, 3.0, 4.6), (33.4, -4.0, 2.9, 4.6), (35.0, -5.6, 2.75, 4.2)):
        m.box("neck_look", (-half, y - tall / 2, z - 1.6), (half, y + tall / 2, z + 1.6), ribbed, (42, 0, 0))
        m.box("neck_look", (-half + .9, y - tall / 2 - .5, z - 1.5), (half - .9, y + tall / 2 + .5, z + 1.5), black, (42, 0, 0), (0, y, z))
    for y, z in ((34.6, -2.2), (36.4, -3.9)):
        m.box("neck_look", (-1.0, y - .5, z - 1.0), (1.0, y + .5, z + 1.0), plate, (42, 0, 0))
    m.pair("chest", (3.0, 31.4, -4.0), (4.3, 33.4, 1.6), plate, (6, 0, -14))
    m.box("chest", (-3.0, 31.8, 1.2), (3.0, 34.0, 2.6), plate, (-10, 0, 0))

    # Head: a broad, heavy wedge. The upper half overhangs a deep jaw.
    side = armor(PLATE, detail=status)
    m.box("head_look", (-3.1, 35.8, -10.2), (3.1, 38.4, -5.0), side, (2, 0, 0))
    m.box("head_look", (-2.4, 37.9, -9.9), (2.4, 39.3, -4.8), plate, (5, 0, 0))
    m.box("head_look", (-2.95, 35.75, -13.0), (2.95, 37.9, -9.8), plate, (9, 0, 0))
    m.box("head_look", (-2.3, 37.0, -13.2), (2.3, 38.5, -9.4), plate, (17, 0, 0))
    m.box("head_look", (-2.45, 35.7, -15.0), (2.45, 37.1, -12.6), plate, (13, 0, 0))
    m.pair("head_look", (1.9, 35.8, -14.3), (3.0, 37.05, -11.4), plate, (9, 14, 0))
    m.box("head_look", (-.35, 38.9, -8.6), (.35, 40.1, -5.2), rim, (8, 0, 0))
    m.pair("head_look", (.9, 39.0, -8.2), (1.5, 39.5, -5.2), bronze, (5, 0, 0))
    # Cheek plates over the hinge of the jaw, and tendons behind them.
    m.pair("head_look", (2.9, 34.4, -8.2), (3.4, 37.0, -5.2), rim, (4, 0, 5))
    m.pair("head_look", (3.25, 35.2, -7.4), (3.6, 36.2, -6.4), chrome, (45, 0, 0))
    m.pair("neck_look", (2.7, 32.4, -5.4), (3.2, 35.6, -4.8), chrome, (42, 0, 0))
    # Eyes sit high at the outer corners, in round housings that look ahead and sideways.
    for turn in (0, 45):
        m.pair("head_look", (2.35, 37.75, -10.3), (3.65, 39.05, -8.2), metal(RIM), (0, 0, turn))
        m.pair("eyes", (2.6, 38.0, -10.55), (3.4, 38.8, -9.9), flat((255, 255, 255)), (0, 0, turn))
    m.pair("eyes", (3.6, 38.05, -10.1), (4.05, 38.75, -9.4), flat((255, 255, 255)))
    m.box("head_look", (-2.5, 35.2, -14.4), (2.5, 35.9, -6.0), flat(DARK))
    m.box("jaw", (-2.95, 33.3, -10.6), (2.95, 35.0, -5.6), rim, (-2, 0, 0))
    m.box("jaw", (-2.6, 33.5, -13.0), (2.6, 35.0, -10.2), rim, (-5, 0, 0))
    m.box("jaw", (-2.3, 33.8, -14.6), (2.3, 35.0, -12.4), rim, (-8, 0, 0))
    m.box("jaw", (-1.9, 32.7, -11.4), (1.9, 33.7, -6.6), rim, (-6, 0, 0))
    m.box("jaw", (-2.4, 34.8, -14.0), (2.4, 35.15, -6.4), flat(DARK))
    # The EMP charge. The game shows it only while a pulse builds up.
    glow = flat((255, 255, 255))
    for turn in (0, 45):
        m.box("mouth", np.array(MOUTH) - (1.15, 1.15, .5), np.array(MOUTH) + (1.15, 1.15, .5), glow, (0, 0, turn))
        m.box("mouth", np.array(MOUTH) - (.5, 1.15, 1.15), np.array(MOUTH) + (.5, 1.15, 1.15), glow, (turn, 0, 0))
    m.bone("mouth_lining", "head_look", MOUTH)
    m.bone("jaw_lining", "jaw", (0, 35.2, -10))
    lining = flat((92, 150, 190))
    m.box("mouth_lining", (-2.55, 35.1, -14.2), (2.55, 35.4, -6.3), lining)
    m.box("mouth_lining", (-2.5, 32.2, -7.6), (2.5, 35.3, -7.0), lining)
    m.box("jaw_lining", (-2.5, 35.0, -14.0), (2.5, 35.25, -6.6), lining)
    tooth = flat((122, 126, 134))
    for i in range(6):
        z = -13.6 + i * 1.2
        x = 2.4 + min(i, 3) * .14
        m.pair("head_look", (x, 34.95, z), (x + .3, 35.75, z + .5), tooth)
        m.pair("jaw", (x - .1, 34.9, z + .6), (x + .2, 35.6, z + 1.1), tooth)
    for x in (.15, .85, 1.55):
        m.pair("head_look", (x, 34.95, -14.7), (x + .4, 35.75, -14.4), tooth)

    # A short tail that balances it when it runs. Upright, it hangs behind the legs.
    parent, point, slope = "body", np.array([0, 19.4, 2.2]), 58
    for i, (length, half, thick) in enumerate(((3.6, 1.9, 2.4), (3.2, 1.45, 1.9), (2.8, .95, 1.3))):
        name = m.bone(f"tail{i + 1}", parent, point)
        end = point + np.array([0, -math.sin(math.radians(slope)), math.cos(math.radians(slope))]) * length
        middle = (point + end) / 2
        m.box(name, middle - (half, -.1, length / 2 + .3), middle + (half, thick / 2, length / 2), plate, (-slope, 0, 0), middle)
        m.box(name, middle - (half * .75, thick / 2, length / 2 + .4), middle + (half * .75, 0, length / 2 - .1), ribbed, (-slope, 0, 0), middle)
        parent, point, slope = name, end, slope - 6

    # Arms.
    for s, x in (("l", ARM_X), ("r", -ARM_X)):
        m.bone(f"arm_{s}_upper", "chest", (x, *SHOULDER))
        m.bone(f"arm_{s}_lower", f"arm_{s}_upper", (x, *ELBOW))
        m.bone(f"arm_{s}_hand", f"arm_{s}_lower", (x, *WRIST))
    m.pair("chest", (4.0, 29.8, -3.2), (5.6, 32.0, -1.0), steel)
    disc(m, "arm_#_upper", SHOULDER, 2.1, 5.1, 7.5, edge)
    m.pair("arm_#_upper", (5.0, 31.9, -4.2), (8.1, 33.2, .0), plate, (0, 0, -12))
    m.pair("arm_#_upper", (7.3, 28.6, -3.9), (8.3, 32.4, -.3), plate, (0, 0, 6))
    m.beam("arm_#_upper", SHOULDER, ELBOW, (5.6, 7.0), 1.5, steel)
    m.beam("arm_#_upper", (28.4, -1.6), (24.9, -.8), (5.3, 7.3), 2.1, plate)
    m.pair("arm_#_lower", (5.4, 22.7, -1.3), (7.2, 24.6, .6), joint)
    m.beam("arm_#_lower", ELBOW, WRIST, (5.7, 6.9), 1.4, steel)
    m.beam("arm_#_lower", (22.2, -.9), (18.4, -2.4), (5.2, 7.5), 2.5, bronze)
    m.beam("arm_#_lower", (22.6, .6), (18.8, -.8), (5.8, 6.8), .9, plate)
    m.beam("arm_#_upper", (29.6, -3.3), (25.0, -2.0), (6.0, 6.5), .5, chrome)
    m.pair("arm_#_lower", (7.3, 19.4, -2.9), (7.75, 21.6, -.9), plate, (12, 0, 0))
    m.pair("arm_#_hand", (5.4, 15.2, -4.1), (7.2, 17.3, -2.2), joint)
    for x, z in ((5.3, -4.4), (6.1, -4.6), (6.9, -4.4)):
        m.pair("arm_#_hand", (x, 13.2, z), (x + .55, 15.5, z + .7), steel, (-8, 0, 0))
        m.pair("arm_#_hand", (x + .06, 11.7, z + .1), (x + .49, 13.4, z + .6), rim, (12, 0, 0))
    m.pair("arm_#_hand", (5.0, 13.6, -2.9), (5.6, 15.6, -2.2), steel, (0, 0, -14))

    # Legs.
    for s, x in (("l", LEG_X), ("r", -LEG_X)):
        m.bone(f"leg_{s}_upper", "body", (x, *LEG["hip"]))
        m.bone(f"leg_{s}_lower", f"leg_{s}_upper", (x, *LEG["knee"]))
        m.bone(f"leg_{s}_hock", f"leg_{s}_lower", (x, *LEG["hock"]))
        m.bone(f"leg_{s}_foot", f"leg_{s}_hock", (x, *LEG["ankle"]))
    m.pair("leg_#_upper", (2.3, 19.2, -1.1), (4.0, 21.8, 1.9), joint)
    m.beam("leg_#_upper", LEG["hip"], LEG["knee"], (2.7, 4.5), 2.2, steel)
    pod(m, "leg_#_upper", (18.7, -.1), 3.4, (13.8, -2.3), 3.7, edge, shell)
    m.pair("leg_#_upper", (5.2, 17.0, -1.3), (5.5, 19.8, .9), metal(RIM, bolt))
    m.pair("leg_#_lower", (2.6, 12.3, -3.9), (4.6, 14.5, -1.7), joint)
    m.beam("leg_#_lower", LEG["knee"], LEG["hock"], (2.9, 4.3), 1.8, steel)
    m.beam("leg_#_lower", (12.6, -2.9), (9.0, .7), (2.5, 4.7), 2.3, plate)
    m.beam("leg_#_lower", (11.6, -.2), (8.4, 3.0), (3.2, 4.0), .7, bronze)
    m.pair("leg_#_hock", (2.7, 6.1, 2.7), (4.5, 7.9, 4.5), joint)
    m.beam("leg_#_hock", LEG["hock"], LEG["ankle"], (3.0, 4.2), 1.5, steel)
    m.beam("leg_#_hock", (6.4, 4.1), (3.6, 2.4), (2.8, 4.4), 1.3, rim)
    # Knee caps, thigh pistons and a guard on the shin.
    m.pair("leg_#_lower", (2.8, 12.5, -4.7), (4.4, 14.6, -3.7), plate, (-10, 0, 0))
    m.beam("leg_#_upper", (17.4, 2.0), (13.9, -.6), (3.3, 3.9), .6, chrome)
    m.beam("leg_#_hock", (6.9, 4.9), (3.4, 2.2), (3.4, 3.8), .45, chrome)
    foot(m, steel, joint, rim)
    m.bake()
    return m


def foot(m, steel, joint, claw):
    y, z = LEG["ankle"]
    bone, x = "leg_#_foot", LEG_X
    m.pair(bone, (x - .85, y - 1.0, z - .9), (x + .85, y + .8, z + .9), joint)
    m.pair(bone, (x - 1.3, .4, z - 2.7), (x + 1.3, 1.7, z + 1.0), steel, (4, 0, 0))
    for dx, spread in ((-1.35, 14), (-.4, 0), (.55, -14)):
        m.pair(bone, (x + dx, .25, z - 5.0), (x + dx + .8, 1.15, z - 2.3), steel, (6, spread, 0))
        m.pair(bone, (x + dx + .1, 0, z - 6.4), (x + dx + .7, .65, z - 4.6), claw, (10, spread, 0), (x + dx + .4, .3, z - 4.2))
    m.pair(bone, (x - .45, 0, z + .6), (x + .45, .85, z + 2.1), steel)


# --- Animations ---

# Ground covered per loop, in model pixels. BradXEntity's speeds are set to match.
WALK = {"length": .95, "stance": .60, "travel": 13.5}
RUN = {"length": .50, "stance": .36, "travel": 14.0}


def legs(rise, pitch, left, right):
    """Leg rotations for two feet given as (up, back, swing) over the ground."""
    pose = {}
    for side, (up, back, swing) in (("l", left), ("r", right)):
        target = (LEG["ankle"][0] + up, LEG["ankle"][1] + back)
        for part, turn in solve_limb(LEG, (LEG["hip"][0] + rise, LEG["hip"][1]), target, swing * 32, swing, pitch).items():
            pose[f"leg_{side}_{part}"] = {"rotation": turn}
    return pose


HAND_HEIGHT, HAND_PITCH = 3.6, -48


def forelegs(rise, pitch, bend, reach, left, right):
    """Arm rotations that use the hands as front feet. bend is the pitch of the chest on the body."""
    turn = kit.rotation((pitch, 0, 0))
    shoulder = kit.rotation((bend, 0, 0)) @ (np.array([0, *SHOULDER]) - WAIST) + WAIST
    shoulder = turn @ (shoulder - PIVOT) + PIVOT + (0, rise, 0)
    pose = {}
    for side, (up, back, swing) in (("l", left), ("r", right)):
        target = (HAND_HEIGHT + up, shoulder[2] - reach + back)
        limb = solve_limb(ARM, (shoulder[1], shoulder[2]), target, HAND_PITCH + swing * 55, 0, pitch + bend)
        for part, bone in (("upper", "upper"), ("lower", "lower"), ("foot", "hand")):
            pose[f"arm_{side}_{bone}"] = {"rotation": limb[part]}
    return pose


def tail(p, sway, lift=0.0):
    return {f"tail{i}": {"rotation": (-lift, sway * WAVE(p, -.1 * i), 0)} for i in (1, 2, 3)}


def arms(swing_l, swing_r, bend=16, out=3):
    """Positive swing brings the hand back."""
    return {"arm_l_upper": {"rotation": (-swing_l, 0, -out)}, "arm_r_upper": {"rotation": (-swing_r, 0, out)},
            "arm_l_lower": {"rotation": (bend * -1, 0, 0)}, "arm_r_lower": {"rotation": (bend * -1, 0, 0)}}


def gait(clip, height, body, extra, samples=24):
    frames = []
    for i in range(samples):
        p = i / samples
        rise, pitch, roll = body(p)
        feet = [step_path(p + offset, clip["stance"], clip["travel"], height) for offset in (0, .5)]
        # The hips do not roll, because that would lift the planted foot; the chest carries the sway.
        frames.append({"body": {"position": (0, rise, 0), "rotation": (pitch, 0, 0)}, **legs(rise, pitch, *feet), **extra(p, roll)})
    return animation(frames, clip["length"])


def still(rise, pitch, length, depth, extra, spread=0.0, samples=32):
    frames = []
    for i in range(samples):
        p = i / samples
        lift = rise + depth * WAVE(p * 2)
        frames.append({"body": {"position": (0, lift, 0), "rotation": (pitch, 0, 0)}, **legs(lift, pitch, (0, spread, 0), (0, -spread, 0)), **extra(p)})
    return animation(frames, length)


def emp_clip(moves, low):
    """Samples the moves often enough that hands and feet never leave their spot."""
    bones, times = {}, [move[0] for move in moves]
    for i in range(29):
        t = i * .05
        k = max(0, min(len(moves) - 2, sum(t >= x for x in times) - 1))
        u = smooth((t - times[k]) / (times[k + 1] - times[k]))
        _, rise, pitch, bend, neck, head, jaw, power, back = (x + (y - x) * u for x, y in zip(moves[k], moves[k + 1]))
        pose = {"body": {"position": (0, rise, 0), "rotation": (pitch, 0, 0)}, "chest": {"rotation": (bend, 0, 0)},
                "neck": {"rotation": (neck, 0, 0)}, "head": {"rotation": (head, 0, 0)}, "jaw": {"rotation": (jaw, 0, 0)},
                "mouth": {"scale": (power,) * 3}, **legs(rise, pitch, (0, 1.5, 0), (0, -2.5, 0)), **tail(0, 0, 8 if low else 0),
                **(forelegs(rise, pitch, bend, 1.5, (0, -1.0, 0), (0, 2.0, 0)) if low else arms(back, back, 18 + back, 4 + back * .4))}
        for bone, change in pose.items():
            for channel, value in change.items():
                bones.setdefault(bone, {}).setdefault(channel, {})[f"{t:.2f}"] = [round(float(v), 3) for v in value]
    return {"loop": False, "animation_length": 1.4, "bones": bones}


def animations():
    walk = gait(WALK, 3.2, lambda p: (-1.0 + .35 * WAVE(2 * p, .05), 3, 2.2 * WAVE(p, .2)), lambda p, roll: {
        "chest": {"rotation": (2, 5 * WAVE(p, .25), roll)}, "neck": {"rotation": (-3 + 1.2 * WAVE(2 * p), -3 * WAVE(p, .25), -roll * .6)},
        "head": {"rotation": (-2, -2 * WAVE(p, .25), -roll * .4)}, **arms(-17 * WAVE(p, .25), 17 * WAVE(p, .25), 18), **tail(p, 5)})
    # A gallop: the hind legs push off nearly together, then the hands catch the ground.
    frames = []
    for i in range(24):
        p = i / 24
        rise, pitch, bend = -6.0 + 1.0 * WAVE(p, .12), 62 + 4 * WAVE(p, .35), 5 + 6 * WAVE(p, .6)
        step = lambda offset, height: step_path(p + offset, RUN["stance"], RUN["travel"], height)
        frames.append({"body": {"position": (0, rise, 0), "rotation": (pitch, 0, 0)}, "chest": {"rotation": (bend, 0, 0)},
                       **legs(rise, pitch, step(0, 5.0), step(.12, 5.0)),
                       **forelegs(rise, pitch, bend, -.5, step(.50, 4.2), step(.62, 4.2)),
                       "neck": {"rotation": (-34 - bend * .6, 0, 0)}, "head": {"rotation": (-(pitch + bend) + 34 + bend * .6 + 4, 0, 0)},
                       **tail(p, 3, 4 + 4 * WAVE(p, .2))})
    run = animation(frames, RUN["length"])
    turn = gait({"length": .7, "stance": .6, "travel": 1.5}, 2.4, lambda p: (-.7 + .2 * WAVE(2 * p), 1, 0), lambda p, roll: arms(0, 0, 20, 4))

    scan = lambda p: 16 * smooth(p * 8 - .8) - 32 * smooth(p * 8 - 3.2) + 16 * smooth(p * 8 - 6)
    idle = still(-.7, 1, 6.4, .12, lambda p: {
        "chest": {"rotation": (1.0 * WAVE(p * 2, .1), scan(p) * .15, 0)}, "neck": {"rotation": (0, scan(p) * .4, 0)},
        "head": {"rotation": (-1.2 * WAVE(p * 2), scan(p) * .5, 0)}, **arms(1.5 * WAVE(p * 2), -1.5 * WAVE(p * 2), 18, 4), **tail(p, 4)}, 1.2)
    # Now and then it raises a hand and looks at it while the fingers are tested.
    up = lambda p: smooth(p * 6) - smooth(p * 6 - 5)
    check = still(-.7, 1, 5.0, .10, lambda p: {
        "chest": {"rotation": (0, 6 * up(p), 0)}, "neck": {"rotation": (6 * up(p), 12 * up(p), 0)}, "head": {"rotation": (12 * up(p), 14 * up(p) + 2 * WAVE(p * 3), 0)},
        "arm_l_upper": {"rotation": (-24 * up(p), 0, -4)}, "arm_r_upper": {"rotation": (0, 0, 4)},
        "arm_l_lower": {"rotation": (-18 - 72 * up(p), 0, 0)}, "arm_r_lower": {"rotation": (-18, 0, 0)},
        "arm_l_hand": {"rotation": (14 * WAVE(p * 4) * up(p), 40 * WAVE(p * 2) * up(p), 0)}, **tail(p, 4)}, 1.2)
    # Standby: folded into a low crouch, hands almost on the ground.
    sit = still(-8.2, 16, 4.0, .08, lambda p: {
        "chest": {"rotation": (12, 0, 0)}, "neck": {"rotation": (-6, 0, 0)}, "head": {"rotation": (4 + WAVE(p), 0, 0)}, **arms(8, 8, 30, 8)}, 1.0)
    # Charging: upright against the dock with the head bowed.
    charge = still(-.3, -1, 3.2, .06, lambda p: {
        "chest": {"rotation": (-1, 0, 0)}, "neck": {"rotation": (16, 0, 0)}, "head": {"rotation": (22 + 1.2 * WAVE(p), 0, 0)}, **arms(2, 2, 6, 2)})
    alert = {"loop": True, "animation_length": .9, "bones": {
        "jaw": {"rotation": {"0.0": [16, 0, 0], "0.45": [21, 0, 0], "0.9": [16, 0, 0]}}}}
    # EMP: rear back with the jaw wide open while the charge grows, then snap forward. It can do this
    # upright or on all fours. The pulse leaves at 0.8 seconds, BradXEntity.CHARGE_TICKS.
    #                    time  rise pitch bend neck head  jaw  charge arms
    blast = emp_clip(((0.00,  -.7,   1,  0,   0,   0, 10,  .2,   0),
                      (0.35, -1.6,  -4, -7, -12,   8, 44,  .7,  22),
                      (0.55, -1.7,  -5, -8, -13,   9, 48,  .6,  24),
                      (0.75, -1.9,  -6, -9, -14,  10, 50, 1.2,  28),
                      (0.85, -1.4,   9, 10,   8, -24, 56, 1.6,  40),
                      (1.05,  -.9,   5,  6,   4, -14, 32,  .4,  22),
                      (1.40,  -.7,   1,  0,   0,   0, 10,  .2,   0)), False)
    blast_low = emp_clip(((0.00, -6.0, 62,  5, -37, -28, 14,  .2, 0),
                          (0.35, -7.4, 55, -4, -44, -16, 48,  .7, 0),
                          (0.55, -7.5, 54, -5, -45, -14, 52,  .6, 0),
                          (0.75, -7.7, 53, -6, -46, -12, 54, 1.2, 0),
                          (0.85, -5.6, 67,  9, -30, -44, 60, 1.6, 0),
                          (1.05, -5.9, 64,  7, -34, -36, 34,  .4, 0),
                          (1.40, -6.0, 62,  5, -37, -28, 14,  .2, 0)), True)
    return {"walk": walk, "run": run, "turn": turn, "idle": idle, "idle_check": check, "sit": sit, "charge": charge, "alert": alert, "blast": blast, "blast_low": blast_low}


def check_feet(model, clips):
    """Every planted foot must stay at its height and move back evenly, or the script fails."""
    ankle, hand = np.array([LEG_X, *LEG["ankle"]]), np.array([ARM_X, *WRIST])
    for name, clip, limbs in (("walk", WALK, [("leg_l_foot", ankle, 0)]), ("run", RUN, [("leg_l_foot", ankle, 0), ("arm_l_hand", hand, .5)])):
        for bone, point, offset in limbs:
            places = []
            for i in range(24):
                phase = (i / 24 + offset) % 1
                if phase < clip["stance"]:
                    turn, move = model.matrices(pose_at(clips[name], i / 24 * clip["length"]))[bone]
                    place = turn @ point + move
                    places.append((place[1], place[2] - clip["travel"] * phase / clip["stance"]))
            drift = max(np.ptp([p[0] for p in places]), np.ptp([p[1] for p in places]))
            print(f"{name}: planted {bone} drifts {drift:.2f} px")
            assert drift < (.3 if bone.startswith("leg") else 2.0), "a planted foot slides"


if __name__ == "__main__":
    model, clips = build(), animations()
    model.write(clips)
    lit = ("mouth", "mouth_lining", "jaw_lining")
    hidden = {name: model.bones[name].cubes for name in lit}
    for name in ("blast", "blast_low"):
        turn, move = model.matrices(pose_at(clips[name], .8))["mouth"]
        print(f"{name}: pulse leaves at (up, ahead) {((turn @ np.array(MOUTH) + move)[1:] * (1, -1) / 16).round(2).tolist()} blocks")
    for name in lit:
        model.bones[name].cubes = []  # Off in portraits.
    cyan = {"eyes": (90, 225, 255), "lights": (90, 225, 255)}
    model.icon("brad_x", cyan, 14, (0, 19.5, -4), 1.6)
    print(f"brad_x: {model.cube_count()} cubes, texture {model.texture.shape[1]}x{model.texture.shape[0]}, bounds {[a.round(1).tolist() for a in model.bounds()]}")
    print(f"ground speed: walk {ground_speed(WALK):.4f}, run {ground_speed(RUN):.4f} blocks/tick")
    check_feet(model, clips)
    if len(sys.argv) > 1:
        out = Path(sys.argv[1])
        out.mkdir(parents=True, exist_ok=True)
        view = {"size": (520, 640), "scale": 13.5, "center": (0, 19.5, -2), "tint": cyan}
        for name, yaw, pitch in (("side", 90, 0), ("front", 0, 5), ("quarter", 40, 12), ("back", 215, 18)):
            model.preview(out / f"{name}.png", clips and pose_at(clips["idle"], 0), yaw=yaw, pitch=pitch, **view)
        for clip in ("walk", "run"):
            for i in range(4):
                part = 8 if clip == "walk" else 4
                model.preview(out / f"{clip}{i}.png", pose_at(clips[clip], clips[clip]["animation_length"] * i / part), 90, 0, **view)
        model.preview(out / "face.png", pose_at(clips["idle"], 0), 25, 8, **{**view, "scale": 40, "center": (0, 36, -9)})
        for clip, time in (("idle_check", 1.6), ("sit", .3), ("charge", .3), ("alert", .3), ("blast", .8), ("blast_low", .8)):
            for name in lit:
                model.bones[name].cubes = hidden[name] if clip.startswith("blast") else []
            view["tint"] = {"eyes": (255, 50, 40), "lights": (255, 50, 40), "mouth": (190, 245, 255), "mouth_lining": (40, 130, 190), "jaw_lining": (40, 130, 190)}
            pose = {**pose_at(clips["idle"], 0), **pose_at(clips[clip], time)}
            model.preview(out / f"{clip}.png", pose, 65, 8, **view)
