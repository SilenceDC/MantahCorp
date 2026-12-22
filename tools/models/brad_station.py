"""The B.R.A.D. charging station: a low pad with an induction arm on each side.

    python3 tools/models/brad_station.py [folder for a preview]
"""
import sys
from pathlib import Path

import numpy as np

from brad import CREAM, DARK, bolt, build as build_brad, animations
from kit import RESOURCES, Model, _save, armor, flat, metal
from motion import pose_at

GREY = (150, 158, 164)
STEEL = (66, 68, 75)


def tread(art, face, w, h):
    """Pad surface: anti-slip lines and a hazard stripe along both long edges."""
    if face != "up":
        return
    art[4:-4:4, 12:-12, :3] *= .82
    yy, xx = np.mgrid[0:h, 0:w]
    edge = (xx >= 3) & (xx < 9) | (xx >= w - 9) & (xx < w - 3)
    edge &= (yy > 2) & (yy < h - 3)
    art[edge & ((xx + yy) // 5 % 2 == 0), :3] = (214, 170, 52)
    art[edge & ((xx + yy) // 5 % 2 == 1), :3] = DARK


def build(charging):
    m = Model("brad_station")
    glow = (110, 255, 140) if charging else (79, 227, 255)
    m.bone("base", None, (0, 0, 0))
    m.bone("lights", "base", (0, 0, 0))
    steel, grey = metal(STEEL), metal(GREY)
    m.box("base", (-8, 0, -13), (8, 1.2, 17), steel)
    m.box("base", (-7, 1.2, -12), (7, 2, 16), metal((92, 98, 104), tread))
    m.box("lights", (-1, 1.95, -10), (1, 2.1, 14), flat(glow))
    for z in (-13.5, 16.5):
        m.box("base", (-6, 0, z), (6, .8, z + 1), grey)
    # Induction arms beside the shoulders and thighs.
    for z in (-5, 7):
        m.pair("base", (8, 0, z - 2.5), (11.5, 3, z + 2.5), grey)
        m.pair("base", (9, 3, z - 1.5), (11, 9.5, z + 1.5), metal(STEEL, bolt))
        m.pair("base", (7.4, 7.5, z - 2.2), (9.4, 12.5, z + 2.2), armor(CREAM))
        m.pair("lights", (7.2, 8.6, z - 1.2), (7.5, 11.4, z + 1.2), flat(glow))
        m.pair("base", (8.6, 12.5, z - 1.2), (10.4, 13.3, z + 1.2), steel)
    m.pair("base", (9.4, 1, -2.5), (10.6, 2, 4.5), metal((40, 41, 46)))
    m.bake()
    return m


def preview_docked(station, robot, clip, out, **view):
    """Draws a robot on the station, to check the fit."""
    down = station.texture.shape[0]
    for bone in robot.bones.values():
        for cube in bone.cubes:
            cube.uv = {f: (u, v + down, w, h) for f, (u, v, w, h) in cube.uv.items()}
    both = Model("both")
    both.bones = {**station.bones, **robot.bones}
    both.texture = np.zeros((down + robot.texture.shape[0], max(station.texture.shape[1], robot.texture.shape[1]), 4), np.uint8)
    both.texture[:down, :station.texture.shape[1]] = station.texture
    both.texture[down:, :robot.texture.shape[1]] = robot.texture
    pose = {**pose_at(clip, .5), "root": {"position": (0, 2, 0)}}
    for name, yaw, pitch in (("dock_a", 40, 18), ("dock_b", 215, 18)):
        both.preview(out / f"{name}.png", pose, yaw, pitch, tint={"lights": (110, 255, 140), "eyes": (92, 255, 122)}, **{"scale": 15, **view})


if __name__ == "__main__":
    for charging in (False, True):
        station = build(charging)
        station.write_block("brad_station" + ("_charging" if charging else ""), {"lights"})
    _save(RESOURCES / "models/item/brad_station.json", {"parent": "mantahcorp:block/brad_station"})
    print(f"brad_station: {station.cube_count()} boxes, texture {station.texture.shape[1]}x{station.texture.shape[0]}")
    if len(sys.argv) > 1:
        out = Path(sys.argv[1])
        out.mkdir(parents=True, exist_ok=True)
        preview_docked(station, build_brad(), animations()["charge"], out)
