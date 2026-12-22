"""The drone dock: a landing plate on a low pedestal with a lit target and four guide posts.

    python3 tools/models/drone_station.py [folder for a preview]
"""
import sys
from pathlib import Path

import numpy as np

from brad_station import GREY, STEEL, preview_docked
from drone import CARBON, PANEL, animations, build as build_drone
from kit import RESOURCES, Model, _save, armor, flat, metal


def target(art, face, w, h):
    """Landing rings and a hazard edge."""
    if face != "up":
        return
    yy, xx = np.mgrid[0:h, 0:w]
    r = np.hypot(xx - (w - 1) / 2, yy - (h - 1) / 2) / 4
    art[(r > 5) & (r < 5.7) | (r > 2.6) & (r < 3), :3] = (236, 170, 48)
    edge = np.minimum(np.minimum(xx, w - 1 - xx), np.minimum(yy, h - 1 - yy))
    band = (edge >= 2) & (edge < 6)
    art[band & ((xx + yy) // 6 % 2 == 0), :3] = (214, 170, 52)
    art[band & ((xx + yy) // 6 % 2 == 1), :3] = CARBON


def build(charging):
    m = Model("drone_station")
    glow = (110, 255, 140) if charging else (255, 190, 60)
    m.bone("base", None, (0, 0, 0))
    m.bone("lights", "base", (0, 0, 0))
    steel, grey = metal(STEEL), metal(GREY)
    m.box("base", (-11, 0, -11), (11, 1, 11), steel)
    m.box("base", (-12.5, .8, -12.5), (12.5, 2, 12.5), metal((92, 98, 104), target))
    m.box("lights", (-1.2, 1.95, -1.2), (1.2, 2.1, 1.2), flat(glow))
    for x in (-1, 1):
        for z in (-1, 1):
            m.box("base", (x * 13, 0, z * 13), (x * 15.5, 4.2, z * 15.5), armor(PANEL))
            m.box("base", (x * 11.8, .4, z * 11.8), (x * 13.2, 1.6, z * 13.2), grey)
            m.box("lights", (x * 13.4, 4.2, z * 13.4), (x * 15.1, 4.7, z * 15.1), flat(glow))
    m.box("base", (-4, 0, 12.5), (4, 3.4, 15), armor(PANEL))
    m.box("lights", (-2.6, 1.4, 15), (2.6, 2.2, 15.2), flat(glow))
    m.bake()
    return m


if __name__ == "__main__":
    for charging in (False, True):
        station = build(charging)
        station.write_block("drone_station" + ("_charging" if charging else ""), {"lights"})
    _save(RESOURCES / "models/item/drone_station.json", {"parent": "mantahcorp:block/drone_station"})
    print(f"drone_station: {station.cube_count()} boxes, texture {station.texture.shape[1]}x{station.texture.shape[0]}")
    if len(sys.argv) > 1:
        out = Path(sys.argv[1])
        out.mkdir(parents=True, exist_ok=True)
        preview_docked(station, build_drone(), animations()["landed"], out, scale=17, center=(0, 5, 0))
