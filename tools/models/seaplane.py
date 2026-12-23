"""The supply plane: an original high-wing seaplane on two floats, with two engines and a cargo hatch.

    python3 tools/models/seaplane.py            writes the model, texture and animations
    python3 tools/models/seaplane.py <folder>   also draws previews there
"""
import math
import sys
from pathlib import Path

import numpy as np

import kit
from kit import Model, armor, flat, metal, rubber

kit.TEXELS = 2  # It is large. Finer paint would need a sheet of 2048 pixels.

SHELL = (222, 212, 190)
DARK = (52, 57, 66)
TRIM = (38, 118, 138)
STEEL = (128, 136, 144)
AMBER = (255, 184, 32)
LENS = (26, 40, 58)


def stripe(art, face, w, h):
    """The band of the company along both sides."""
    if face in ("east", "west") and h > 16:
        art[int(h * .52):int(h * .68), :, :3] = art[int(h * .52):int(h * .68), :, :3] / np.array(SHELL) * TRIM
        art[int(h * .70):int(h * .73), :, :3] *= .5


def seams(art, face, w, h):
    stripe(art, face, w, h)
    for x in range(18, w - 6, 22):
        art[:, x, :3] *= .82


def ribs(art, face, w, h):
    if face in ("up", "down"):
        for x in range(12, w - 4, 16):
            art[:, x, :3] *= .84


def glass(art, face, w, h):
    yy, xx = np.mgrid[0:h, 0:w]
    art[..., :3] = LENS
    art[(xx + yy) % max(8, w) < max(2, w // 5), :3] = (70, 104, 134)
    art[[0, -1], :, :3] = DARK
    art[:, [0, -1], :3] = DARK


def build():
    m = Model("seaplane")
    m.bone("root", None, (0, 0, 0))
    m.bone("hull", "root", (0, 22, 0))
    m.bone("hatch", "hull", (19, 32, 10))
    m.bone("lights", "hull", (0, 40, 0))
    shell, trim, dark, steel = armor(SHELL, detail=seams), armor(TRIM, wear=.5), metal(DARK), metal(STEEL)
    window = flat(LENS)

    # Fuselage. The nose points to -Z.
    m.box("hull", (-14, 20, -34), (14, 46, 30), shell)
    m.box("hull", (-11, 17, -30), (11, 20, 26), metal(DARK))
    m.box("hull", (-12, 21, -46), (12, 40, -34), shell)
    m.box("hull", (-9, 22, -54), (9, 34, -46), armor(SHELL))
    m.box("hull", (-6, 24, -58), (6, 31, -54), dark)
    # Cockpit: a slanted windscreen in a dark frame, and side windows.
    m.box("hull", (-10.5, 38, -45), (10.5, 41, -35), dark)
    m.box("hull", (-10, 39, -44), (10, 48, -42.5), lambda f, w, h, r: _glass(w, h), (-42, 0, 0), (0, 39, -44))
    m.pair("hull", (12.05, 32, -44), (12.6, 39, -36), lambda f, w, h, r: _glass(w, h))
    for z in (-26, -16, -6):
        m.pair("hull", (14.05, 36, z), (14.6, 42, z + 6), lambda f, w, h, r: _glass(w, h))
    # Tail: narrower and rising, with a tall fin.
    m.box("hull", (-11, 25, 30), (11, 45, 48), shell)
    m.box("hull", (-8, 30, 48), (8, 44, 66), armor(SHELL, detail=stripe))
    m.box("hull", (-5, 34, 66), (5, 43, 80), armor(SHELL))
    m.box("hull", (-1.5, 43, 58), (1.5, 72, 78), trim, (-14, 0, 0), (0, 43, 68))
    m.box("hull", (-1, 45, 76), (1, 70, 82), dark, (-14, 0, 0), (0, 43, 68))
    m.pair("hull", (1, 58, 64), (30, 60.5, 76), armor(SHELL, detail=ribs))
    m.pair("hull", (2, 58.4, 76), (28, 60, 80), trim)

    # Wing on top, braced to the floats.
    m.pair("hull", (0, 46, -20), (44, 50, 6), armor(SHELL, detail=ribs))
    m.pair("hull", (44, 46.6, -17), (78, 49.4, 4), armor(SHELL, detail=ribs), (0, 0, -3), (44, 48, 0))
    m.pair("hull", (78, 48.4, -15), (82, 51.2, 3), trim, (0, 0, -3), (44, 48, 0))
    m.pair("hull", (16, 46.8, 6), (70, 49, 11), trim)
    m.box("hull", (-10, 50, -18), (10, 52, 4), dark)
    for z in (-14, 0):
        m.pair("hull", (27, 7, z), (29, 47, z + 2), steel, (0, 0, 5), (28, 46, z + 1))

    # Engines hang in front of the wing.
    m.pair("hull", (25, 41, -34), (37, 53, -4), armor(SHELL, detail=stripe))
    m.pair("hull", (26, 42, -38), (36, 52, -34), dark)
    m.pair("hull", (28, 39.5, -30), (34, 41, -10), metal((74, 66, 58)))
    for hand, sign in (("l", 1), ("r", -1)):
        x = 31 * sign
        rotor = m.bone(f"propeller_{hand}", "hull", (x, 47, -40))
        m.box(rotor, (x - 2, 45, -43), (x + 2, 49, -38), metal(STEEL))
        for turn in (0, 60, 120):
            m.box(rotor, (x - 1.1, 33, -40.6), (x + 1.1, 61, -39.6), _blade(), (0, 0, turn), (x, 47, -40))

    # Floats, stepped underneath like real ones, with struts to the hull.
    m.pair("hull", (19, -4, -44), (31, 7, 24), armor((196, 190, 174), detail=seams))
    m.pair("hull", (20.5, -2, -54), (29.5, 6, -44), armor((196, 190, 174)))
    m.pair("hull", (22, 0, -59), (28, 5, -54), dark)
    m.pair("hull", (20.5, 0, 24), (29.5, 7, 40), armor((196, 190, 174)))
    m.pair("hull", (24.3, 5, 34), (25.7, 13, 42), trim)
    m.pair("hull", (20, 7, -40), (30, 8, 20), rubber((44, 46, 50), ribs=4))
    for z in (-26, 10):
        m.pair("hull", (12, 4, z), (14, 23, z + 3), steel, (0, 0, -33), (13, 22, z + 1))
        m.box("hull", (-22, 5, z + .5), (22, 6.5, z + 2), steel)

    # The cargo hatch in the left side opens upward over the float. Behind it the hold is dark.
    m.box("hull", (13.6, 22, 2), (14.3, 40, 22), flat((22, 24, 28)))
    m.box("hatch", (14.2, 22, 2), (15.4, 40, 22), armor(SHELL, detail=_hatch, rivets=True))
    m.bones["hatch"].pivot = np.array((14.5, 40, 12), float)

    # Lights: wing tips, beacon on the fin, and landing lights in the nose.
    m.pair("lights", (79, 53, -8), (81, 54.6, -4), flat(AMBER))
    m.box("lights", (-1, 72.5, 74), (1, 74.5, 77), flat((255, 70, 50)))
    m.pair("lights", (6, 26, -54.6), (8.5, 28.5, -54), flat((255, 244, 214)))
    m.bake()
    return m


def _glass(w, h):
    art = np.ones((h, w, 4)) * 255
    glass(art, "", w, h)
    return np.clip(art, 0, 255).astype(np.uint8)


def _blade():
    base = metal((44, 47, 53))

    def paint(face, w, h, rng):
        art = base(face, w, h, rng)
        if h > 20:
            art[:4, :, :3] = art[-4:, :, :3] = (236, 178, 44)
        return art
    return paint


def _hatch(art, face, w, h):
    if face in ("east", "west"):
        stripe(art, face, w, h)
        art[h // 2 - 2:h // 2 + 2, w - 9:w - 4, :3] = DARK


def animations():
    def clip(length, bones):
        return {"loop": True, "animation_length": length, "bones": bones}

    def sway(length, height, roll, pitch):
        steps = 12
        phase = [2 * math.pi * i / steps for i in range(steps + 1)]
        times = [f"{length * i / steps:.4f}" for i in range(steps + 1)]
        return {"position": {t: [0, round(height * math.sin(p), 3), 0] for t, p in zip(times, phase)},
                "rotation": {t: [round(pitch * math.sin(p + 1), 3), 0, round(roll * math.cos(p), 3)] for t, p in zip(times, phase)}}

    def spin(length, turns):
        return {f"propeller_{hand}": {"rotation": {f"{length * i / 4:.4f}": [0, 0, 360 * turns * way * i / 4] for i in range(5)}} for hand, way in (("l", 1), ("r", -1))}

    shut = {"hatch": {"rotation": [0, 0, 0]}}
    return {
        "engine": clip(.4, spin(.4, 2)),
        "idling": clip(2.4, spin(2.4, 1)),
        "flying": clip(3.2, {"root": sway(3.2, .8, 1.3, .5), **shut}),
        "afloat": clip(4.0, {"root": sway(4.0, .7, 1.0, .7), **shut}),
        "hatch": clip(4.0, {"root": sway(4.0, .7, 1.0, .7), "hatch": {"rotation": [0, 0, -105]}}),
    }


if __name__ == "__main__":
    model, clips = build(), animations()
    model.write(clips)
    print(f"seaplane: {model.cube_count()} cubes, texture {model.texture.shape[1]}x{model.texture.shape[0]}, bounds {[a.round(1).tolist() for a in model.bounds()]}")
    if len(sys.argv) > 1:
        out = Path(sys.argv[1])
        out.mkdir(parents=True, exist_ok=True)
        view = {"size": (1000, 640), "scale": 5, "center": (0, 30, 8)}
        for name, yaw, pitch, pose in (("front", 0, 6, None), ("quarter", 38, 20, None), ("side", 90, 4, None), ("back", 215, 22, None),
                                       ("hatch", -70, 14, {"hatch": {"rotation": (0, 0, -105)}})):
            model.preview(out / f"{name}.png", yaw=yaw, pitch=pitch, pose=pose, **view)
