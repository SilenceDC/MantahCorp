"""The containment drone: an original quadcopter shaped after the notes in docs/DESIGN.md.

    python3 tools/models/drone.py            writes the model, texture and animations
    python3 tools/models/drone.py <folder>   also draws previews there
"""
import math
import sys
from pathlib import Path

import numpy as np

from kit import Model, armor, flat, metal, rubber
from motion import pose_at

HULL = (58, 64, 74)
PANEL = (82, 90, 102)
CARBON = (34, 36, 41)
STEEL = (96, 102, 110)
LENS = (24, 30, 44)
AMBER = {"eyes": (255, 184, 32)}
MOTOR = (9.2, 9.2)  # Distance of each motor from the middle, sideways and lengthwise.
GUARD = 6.6
HEIGHT = 6.0


def vents(art, face, w, h):
    if face == "up" and w > 12:
        for y in range(h // 2, h - 4, 3):
            art[y, int(w * .3):int(w * .7), :3] *= .45


def intake(art, face, w, h):
    if face in ("east", "west"):
        for x in range(2, w - 2, 3):
            art[1:-1, x, :3] *= .35


def lens(art, face, w, h):
    if face == "north":
        yy, xx = np.mgrid[0:h, 0:w]
        r = np.hypot(xx - (w - 1) / 2, yy - (h - 1) / 2) / (min(w, h) / 2)
        art[r < .85, :3] = LENS
        art[r < .5, :3] = (52, 84, 130)
        art[(r < .85) & (xx + yy < (w + h) / 2 - 3), :3] *= 1.6


def build():
    m = Model("drone")
    m.bone("root", None, (0, 0, 0))
    m.bone("tilt", "root", (0, HEIGHT, 0))
    m.bone("body", "tilt", (0, HEIGHT, 0))
    m.bone("eyes", "body", (0, HEIGHT, 0))
    m.bone("camera", "body", (0, 4, -3.4))
    m.bone("emitters", "body", (0, HEIGHT, 0))
    hull, panel, carbon, steel = armor(HULL, rivets=True), armor(PANEL, detail=vents), rubber(CARBON), metal(STEEL)

    # Hull: a long spine with stepped shoulders, so the top reads as a ridge and not a box.
    m.box("body", (-2.6, 4.6, -5.6), (2.6, 7.4, 5.6), hull)
    m.pair("body", (2.4, 5, -4), (4.4, 6.8, 4), hull)
    m.box("body", (-2, 7.4, -4.4), (2, 8.3, 4.6), panel)
    m.box("body", (-.6, 8.3, -2.6), (.6, 9, 4), metal(CARBON))
    m.box("body", (-1.8, 5, -6.6), (1.8, 6.8, -5.6), metal(CARBON))
    m.box("eyes", (-1.3, 5.6, -6.8), (1.3, 6.2, -6.5), flat((255, 255, 255)))
    m.box("eyes", (-1, 5.6, 5.5), (1, 6.1, 5.8), flat((255, 255, 255)))
    # Air intakes, a sensor dome, whip antennas and skids along the belly.
    m.pair("body", (4.3, 5.35, -2.6), (4.75, 6.45, 2.6), metal(CARBON, detail=intake))
    m.box("body", (-1.1, 8.2, -4.0), (1.1, 8.9, -2.9), metal(STEEL))
    m.box("body", (-.7, 8.8, -3.8), (.7, 9.25, -3.1), flat(LENS))
    m.pair("body", (1.5, 8.0, 3.4), (1.75, 11.2, 3.65), rubber(CARBON), (-24, 0, -10))
    m.pair("body", (2.4, 4.3, -3.6), (3.0, 5.0, 3.6), metal(STEEL))
    m.box("body", (-1.6, 7.9, 4.2), (1.6, 8.7, 5.4), hull, (-12, 0, 0))
    # Gas tanks and the nozzle between them.
    m.pair("body", (1, 3.2, .4), (2.8, 4.8, 4.8), metal((150, 128, 74)))
    m.box("body", (-.7, 2.8, 1.6), (.7, 4.6, 3), steel)

    x, z = MOTOR
    for side, end in (("f", -1), ("b", 1)):
        turn = math.degrees(math.atan2(x, z)) * end
        middle = (x * .55, 0, z * .55 * end)
        half = math.hypot(x, z) * .42
        # The arm lies along Z and is turned toward its motor.
        m.pair("body", (middle[0] - .9, 5.3, middle[2] - half), (middle[0] + .9, 6.7, middle[2] + half), hull, (0, turn, 0))
        m.pair("eyes", (middle[0] - .5, 6.65, middle[2] - half * .62), (middle[0] + .5, 6.95, middle[2] + half * .5), flat((255, 255, 255)), (0, turn, 0))
        m.pair("eyes", (middle[0] - .5, 5.05, middle[2] - half * .62), (middle[0] + .5, 5.35, middle[2] + half * .5), flat((255, 255, 255)), (0, turn, 0))
        m.pair("body", (x - 1.3, 4.6, z * end - 1.3), (x + 1.3, 7.2, z * end + 1.3), steel)
        # Landing leg, and the emitter that folds down from it when the barrier is raised.
        m.pair("body", (x - .5, 1.2, z * end - .5), (x + .5, 4.6, z * end + .5), metal(CARBON))
        m.pair("body", (x - .9, 0, z * end - .9), (x + .9, 1.2, z * end + .9), rubber(CARBON))
        m.pair("emitters", (x - .7, 3.2, z * end - .7), (x + .7, 4.4, z * end + .7), flat((255, 164, 40)))
        # The guard: an open ring around the outer side of the rotor.
        out = math.atan2(z * end, x)
        count, span = 7, math.radians(230)
        step = span / count
        length = 2 * GUARD * math.sin(step / 2) + .35
        for i in range(count):
            a = out - span / 2 + step * (i + .5)
            cx, cz = x + GUARD * math.cos(a), z * end + GUARD * math.sin(a)
            yaw = math.degrees(math.atan2(-math.cos(a), -math.sin(a)))
            m.pair("body", (cx - length / 2, 6.4, cz - .3), (cx + length / 2, 7.9, cz + .3), carbon, (0, yaw, 0))
        for a in (out - 1.25, out, out + 1.25):
            reach = GUARD - 1
            cx, cz = x + (1 + reach / 2) * math.cos(a), z * end + (1 + reach / 2) * math.sin(a)
            m.pair("body", (cx - reach / 2, 6.6, cz - .25), (cx + reach / 2, 7, cz + .25), metal(CARBON), (0, -math.degrees(a), 0))
        for hand, sign in (("l", 1), ("r", -1)):
            rotor = m.bone(f"rotor_{side}{hand}", "body", (x * sign, 7.2, z * end))
            m.box(rotor, (x * sign - .7, 7.2, z * end - .7), (x * sign + .7, 8.4, z * end + .7), metal(STEEL))
            for blade in (-1, 1):
                m.box(rotor, (x * sign + .4 * blade, 7.75, z * end - .55), (x * sign + 5.8 * blade, 8, z * end + .55), metal((52, 55, 61)), (12 * blade, 0, 0))

    # Camera on a gimbal. It looks at whatever the drone watches.
    m.box("body", (-1.5, 3.8, -4.6), (1.5, 4.7, -2.2), metal(CARBON))
    m.box("camera", (-1.4, 1.9, -4.8), (1.4, 4.1, -2.2), hull)
    m.box("camera", (-.9, 2.2, -5.5), (.9, 3.9, -4.8), metal(CARBON, lens))
    m.bake()
    return m


def animations():
    def clip(length, bones):
        return {"loop": True, "animation_length": length, "bones": bones}

    def bob(length, height, roll):
        """Drifts gently, as if held by four busy rotors."""
        steps = 12
        times = [length * i / steps for i in range(steps + 1)]
        phase = [2 * math.pi * i / steps for i in range(steps + 1)]
        return {"position": {f"{t:.4f}": [0, round(height * math.sin(p), 3), 0] for t, p in zip(times, phase)},
                "rotation": {f"{t:.4f}": [round(roll * math.sin(p + 1), 3), 0, round(roll * math.cos(p), 3)] for t, p in zip(times, phase)}}

    turns = {"fl": 1, "br": 1, "fr": -1, "bl": -1}  # Neighbours turn against each other, like real ones.
    spin = {f"rotor_{name}": {"rotation": {f"{.6 * i / 4:.4f}": [0, 720 * way * i / 4, 0] for i in range(5)}} for name, way in turns.items()}
    folded = {"emitters": {"position": [0, 1.2, 0]}}
    return {
        "hover": clip(3.0, {"body": bob(3.0, .7, 1.4), **folded}),
        "barrier": clip(1.5, {"body": bob(1.5, .25, .5), "emitters": {"position": [0, -1.4, 0]}}),
        "landed": clip(1.0, {"camera": {"rotation": [28, 0, 0]}, **folded}),
        "spin": clip(.6, spin),
    }


if __name__ == "__main__":
    model, clips = build(), animations()
    model.write(clips)
    model.icon("drone", AMBER, scale=17, center=(0, 6, 0), light=1.35)
    print(f"drone: {model.cube_count()} cubes, texture {model.texture.shape[1]}x{model.texture.shape[0]}, bounds {[a.round(1).tolist() for a in model.bounds()]}")
    if len(sys.argv) > 1:
        out = Path(sys.argv[1])
        out.mkdir(parents=True, exist_ok=True)
        view = {"size": (800, 520), "scale": 22, "center": (0, 6, 0), "tint": AMBER}
        for name, yaw, pitch in (("front", 0, 5), ("quarter", 38, 24), ("below", 30, -28), ("top", 0, 80)):
            model.preview(out / f"{name}.png", yaw=yaw, pitch=pitch, **view)
