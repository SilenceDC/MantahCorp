"""The B.R.A.D.-X: an original two-legged guard shaped after the notes in docs/DESIGN.md.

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
from motion import WAVE, animation, disc, ground_speed, pod, pose_at, smooth, solve_hocked, step_path

PLATE = (90, 94, 104)
RIM = (62, 65, 73)
BLACK = (33, 34, 39)
STEEL = (88, 92, 100)
DARK = (17, 18, 21)
BRONZE = (140, 112, 80)
RED = (214, 44, 34)

LEG = {"hip": (20.5, .4), "knee": (13.4, -2.8), "hock": (7.0, 3.6), "ankle": (2.1, .6)}
LEG_X = 3.6
SHOULDER, ELBOW, WRIST = (31.0, -2.2), (23.6, -.4), (17.0, -3.0)
ARM_X = 6.3
PIVOT = np.array([0, 20.5, .4])


def lamp(art, face, w, h):
    """A small red status light."""
    if face == "north" and w > 8 and h > 5:
        art[2:4, 2:7, :3] = RED


def ribs(art, face, w, h):
    if face == "north":
        for y in range(1, h - 1, 4):
            art[y:y + 2, int(w * .12):int(w * .88), :3] *= .5


def build():
    m = Model("brad_x")
    plate, rim = armor(PLATE), armor(RIM)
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

    # Neck: hunched, three black segments under short plates.
    for y, z, half, tall in ((31.6, -3.0, 2.2, 2.9), (33.3, -4.6, 1.95, 2.8), (34.9, -6.2, 1.7, 2.6)):
        m.box("neck_look", (-half, y - tall / 2, z - 1.7), (half, y + tall / 2, z + 1.7), ribbed, (38, 0, 0))
        m.box("neck_look", (-half * .62, y + tall / 2 - .5, z - 1.0), (half * .62, y + tall / 2 + .45, z + 1.2), plate, (38, 0, 0), (0, y, z))
        m.pair("neck_look", (half - .3, y - .8, z - 1.2), (half + .35, y + .4, z + 1.2), steel, (38, 0, 0), (half, y, z))

    # Head: a long narrow wedge in three steps, over a toothed jaw.
    m.box("head_look", (-2.0, 36.0, -10.4), (2.0, 38.5, -6.2), plate, (3, 0, 0))
    m.box("head_look", (-1.85, 35.95, -13.6), (1.85, 37.9, -10.2), plate, (6, 0, 0))
    m.box("head_look", (-1.6, 35.9, -16.6), (1.6, 37.2, -13.4), plate, (7, 0, 0))
    m.box("head_look", (-1.1, 38.1, -10.0), (1.1, 39.0, -5.6), rim, (5, 0, 0))
    m.pair("head_look", (1.1, 37.6, -10.8), (2.3, 38.4, -7.4), rim, (6, 4, 0))
    m.box("head_look", (-1.5, 35.1, -8.2), (1.5, 36.6, -5.8), joint)
    m.box("head_look", (-1.2, 35.6, -16.2), (1.2, 36.1, -7.8), flat(DARK))
    m.pair("eyes", (1.5, 36.95, -10.1), (2.15, 37.55, -9.3), flat((255, 255, 255)))
    m.pair("head_look", (1.4, 36.7, -10.4), (2.08, 37.8, -9.0), flat(DARK))
    m.box("jaw", (-1.7, 34.2, -10.6), (1.7, 35.4, -7.0), rim, (-3, 0, 0))
    m.box("jaw", (-1.35, 34.4, -15.9), (1.35, 35.4, -10.4), rim, (-3, 0, 0))
    m.box("jaw", (-1.1, 35.2, -15.6), (1.1, 35.5, -8.0), flat(DARK))
    tooth = flat((196, 198, 200))
    for i in range(5):
        z = -15.7 + i * 1.25
        x = 1.05 + i * .09
        m.pair("head_look", (x, 35.35, z), (x + .28, 36.0, z + .45), tooth)
        m.pair("jaw", (x - .1, 35.2, z + .6), (x + .18, 35.8, z + 1.05), tooth)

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
    pod(m, "leg_#_upper", (18.9, -.2), 3.0, (14.4, -2.2), 3.7, edge, shell)
    m.pair("leg_#_upper", (5.2, 17.0, -1.3), (5.5, 19.8, .9), metal(RIM, bolt))
    m.pair("leg_#_lower", (2.6, 12.3, -3.9), (4.6, 14.5, -1.7), joint)
    m.beam("leg_#_lower", LEG["knee"], LEG["hock"], (2.9, 4.3), 1.8, steel)
    m.beam("leg_#_lower", (12.6, -2.9), (9.0, .7), (2.5, 4.7), 2.3, plate)
    m.beam("leg_#_lower", (11.6, -.2), (8.4, 3.0), (3.2, 4.0), .7, bronze)
    m.pair("leg_#_hock", (2.7, 6.1, 2.7), (4.5, 7.9, 4.5), joint)
    m.beam("leg_#_hock", LEG["hock"], LEG["ankle"], (3.0, 4.2), 1.5, steel)
    m.beam("leg_#_hock", (6.4, 4.1), (3.6, 2.4), (2.8, 4.4), 1.3, rim)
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
RUN = {"length": .60, "stance": .38, "travel": 18.0}


def legs(rise, pitch, left, right):
    """Leg rotations for two feet given as (up, back, swing) over the ground."""
    pose = {}
    for side, (up, back, swing) in (("l", left), ("r", right)):
        point = np.array([0, LEG["ankle"][0] + up - rise, LEG["ankle"][1] + back])
        local = kit.rotation((pitch, 0, 0)).T @ (point - PIVOT) + PIVOT
        for part, turn in solve_hocked(LEG, local[1] - LEG["ankle"][0], local[2] - LEG["ankle"][1], swing * 32 - pitch, swing).items():
            pose[f"leg_{side}_{part}"] = {"rotation": turn}
    return pose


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


def animations():
    walk = gait(WALK, 3.2, lambda p: (-1.0 + .35 * WAVE(2 * p, .05), 3, 2.2 * WAVE(p, .2)), lambda p, roll: {
        "chest": {"rotation": (2, 5 * WAVE(p, .25), roll)}, "neck": {"rotation": (-3 + 1.2 * WAVE(2 * p), -3 * WAVE(p, .25), -roll * .6)},
        "head": {"rotation": (-2, -2 * WAVE(p, .25), -roll * .4)}, **arms(-17 * WAVE(p, .25), 17 * WAVE(p, .25), 18)})
    run = gait(RUN, 5.2, lambda p: (-1.6 + 1.0 * WAVE(2 * p, .1), 14, 2 * WAVE(p, .2)), lambda p, roll: {
        "chest": {"rotation": (8, 8 * WAVE(p, .25), roll)}, "neck": {"rotation": (-14, -5 * WAVE(p, .25), -roll * .5)},
        "head": {"rotation": (-8, -3 * WAVE(p, .25), -roll * .5)}, **arms(-34 * WAVE(p, .25), 34 * WAVE(p, .25), 52, 6)})
    turn = gait({"length": .7, "stance": .6, "travel": 1.5}, 2.4, lambda p: (-.7 + .2 * WAVE(2 * p), 1, 0), lambda p, roll: arms(0, 0, 20, 4))

    scan = lambda p: 16 * smooth(p * 8 - .8) - 32 * smooth(p * 8 - 3.2) + 16 * smooth(p * 8 - 6)
    idle = still(-.7, 1, 6.4, .12, lambda p: {
        "chest": {"rotation": (1.0 * WAVE(p * 2, .1), scan(p) * .15, 0)}, "neck": {"rotation": (0, scan(p) * .4, 0)},
        "head": {"rotation": (-1.2 * WAVE(p * 2), scan(p) * .5, 0)}, **arms(1.5 * WAVE(p * 2), -1.5 * WAVE(p * 2), 18, 4)}, 1.2)
    # Standby: folded into a low crouch, hands almost on the ground.
    sit = still(-8.2, 16, 4.0, .08, lambda p: {
        "chest": {"rotation": (12, 0, 0)}, "neck": {"rotation": (-6, 0, 0)}, "head": {"rotation": (4 + WAVE(p), 0, 0)}, **arms(8, 8, 30, 8)}, 1.0)
    # Charging: upright against the dock with the head bowed.
    charge = still(-.3, -1, 3.2, .06, lambda p: {
        "chest": {"rotation": (-1, 0, 0)}, "neck": {"rotation": (16, 0, 0)}, "head": {"rotation": (22 + 1.2 * WAVE(p), 0, 0)}, **arms(2, 2, 6, 2)})
    alert = {"loop": True, "animation_length": .9, "bones": {
        "jaw": {"rotation": {"0.0": [16, 0, 0], "0.45": [21, 0, 0], "0.9": [16, 0, 0]}}}}
    # One blow with the right arm: wind up, hit, recover.
    blow = {"loop": False, "animation_length": .6, "bones": {
        "arm_r_upper": {"rotation": {"0.0": [0, 0, 0], "0.15": [38, 0, 10], "0.3": [-88, -14, 0], "0.6": [0, 0, 0]}},
        "arm_r_lower": {"rotation": {"0.0": [-16, 0, 0], "0.15": [-70, 0, 0], "0.3": [-6, 0, 0], "0.6": [-16, 0, 0]}},
        "chest": {"rotation": {"0.0": [0, 0, 0], "0.15": [-4, -18, 0], "0.3": [12, 24, 0], "0.6": [0, 0, 0]}}}}
    return {"walk": walk, "run": run, "turn": turn, "idle": idle, "sit": sit, "charge": charge, "alert": alert, "strike": blow}


def check_feet(model, clips):
    """The lowest point of each planted foot must stay on the ground and move back evenly."""
    for name, clip in (("walk", WALK), ("run", RUN)):
        heights = []
        for i in range(24):
            p = i / 24
            if p < clip["stance"]:
                turn, offset = model.matrices(pose_at(clips[name], p * clip["length"]))["leg_l_foot"]
                ankle = turn @ np.array([LEG_X, *LEG["ankle"]]) + offset
                expected = (LEG["ankle"][0], LEG["ankle"][1] - clip["travel"] / 2 + clip["travel"] * p / clip["stance"])
                heights.append(math.hypot(ankle[1] - expected[0], ankle[2] - expected[1]))
        print(f"{name}: planted foot is off by at most {max(heights):.2f} px")


if __name__ == "__main__":
    model, clips = build(), animations()
    model.write(clips)
    cyan = {"eyes": (90, 225, 255)}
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
                model.preview(out / f"{clip}{i}.png", pose_at(clips[clip], clips[clip]["animation_length"] * i / 8), 90, 0, **view)
        for clip, time in (("sit", .3), ("charge", .3), ("alert", .3), ("strike", .3)):
            pose = {**pose_at(clips["idle"], 0), **pose_at(clips[clip], time)}
            model.preview(out / f"{clip}.png", pose, 65, 8, **view)
