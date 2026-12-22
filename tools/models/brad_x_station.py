"""The B.R.A.D.-X charging station: a pad with a tall spine that clamps the robot's back.

    python3 tools/models/brad_x_station.py [folder for a preview]
"""
import sys
from pathlib import Path

from brad import DARK, bolt
from brad_station import GREY, STEEL, preview_docked, tread
from brad_x import BRONZE, PLATE, animations, build as build_robot
from kit import RESOURCES, Model, _save, armor, flat, metal


def build(charging):
    m = Model("brad_x_station")
    glow = (110, 255, 140) if charging else (79, 227, 255)
    m.bone("base", None, (0, 0, 0))
    m.bone("lights", "base", (0, 0, 0))
    steel, grey, plate = metal(STEEL), metal(GREY), armor(PLATE)
    m.box("base", (-9, 0, -9), (9, 1.2, 12), steel)
    m.box("base", (-8, 1.2, -8), (8, 2, 8), metal((92, 98, 104), tread))
    m.box("lights", (-1, 1.95, -7), (1, 2.1, 5), flat(glow))
    m.box("base", (-6, 0, -10), (6, .8, -9), grey)
    # Spine behind the robot.
    m.box("base", (-7, 1.2, 7.5), (7, 6, 14), grey)
    m.box("base", (-3, 6, 9.5), (3, 30, 13), steel)
    m.pair("base", (3, 6, 10), (4.6, 28, 12.4), metal(DARK))
    for y in (9, 14, 19):
        m.box("base", (-3.6, y, 8.9), (3.6, y + 1.6, 9.6), metal((92, 98, 104)))
    m.box("lights", (-.8, 7, 9.2), (.8, 26, 9.6), flat(glow))
    # Shoulder clamps, reaching around the power pack.
    m.box("base", (-7, 27, 8.6), (7, 31.5, 13.4), plate)
    m.pair("base", (4.4, 28, 4.4), (6.4, 30.8, 8.8), metal(STEEL, bolt))
    m.pair("base", (4.0, 28.4, 2.6), (6.8, 30.4, 4.6), metal(BRONZE))
    m.pair("lights", (6.9, 28.4, 10), (7.15, 30.2, 12.2), flat(glow))
    m.pair("base", (7, 2, 9), (8.6, 12, 12.6), plate)
    m.bake()
    return m


if __name__ == "__main__":
    for charging in (False, True):
        station = build(charging)
        station.write_block("brad_x_station" + ("_charging" if charging else ""), {"lights"})
    _save(RESOURCES / "models/item/brad_x_station.json", {
        "parent": "mantahcorp:block/brad_x_station",
        "display": {"gui": {"rotation": [30, 225, 0], "translation": [0, -4, 0], "scale": [.32, .32, .32]}}})
    print(f"brad_x_station: {station.cube_count()} boxes, texture {station.texture.shape[1]}x{station.texture.shape[0]}")
    if len(sys.argv) > 1:
        out = Path(sys.argv[1])
        out.mkdir(parents=True, exist_ok=True)
        preview_docked(station, build_robot(), animations()["charge"], out, scale=12.5, center=(0, 20, 1), size=(600, 640))
