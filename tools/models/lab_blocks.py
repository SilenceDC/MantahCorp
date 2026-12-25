"""The sample analyzer and the robot workbench.

    python3 tools/models/lab_blocks.py            writes models, textures and block states
    python3 tools/models/lab_blocks.py <folder>   also draws previews there
"""
import sys
from pathlib import Path

import kit
from kit import Model, armor, flat, metal, rubber
from supply_blocks import AMBER, DARK, SHELL, STEEL, hazard_paint, save

kit.TEXELS = 2

CYAN = (96, 214, 240)
BLOOD = (176, 36, 44)


def analyzer(fill):
    """Fill is how far the analysis is: no lamp while it waits, three at the end."""
    m = Model("analyzer")
    m.bone("all", None, (0, 0, 0))
    m.bone("lamp", "all", (0, 0, 0))
    shell, dark, steel = armor(SHELL), metal(DARK), metal(STEEL)
    m.box("all", (-7.5, 0, -7), (7.5, 1.5, 7.5), rubber(DARK))
    m.box("all", (-8, 1.5, -7.5), (8, 7, 8), shell)
    m.box("all", (-8, 7, 2), (8, 14, 8), shell)
    m.box("all", (-7, 14, 3), (7, 15, 7.5), dark)
    # The screen on the back part, with a curve.
    m.box("all", (-7, 8, 1.4), (1.5, 13.4, 2), dark)
    m.box("lamp" if fill else "all", (-6.4, 8.6, 1.1), (.9, 12.8, 1.4), flat((20, 78, 92) if fill else (18, 26, 32)))
    for i, height in enumerate((1.2, 2.6, .8, 3.2, 1.8, 2.3)):
        if fill:
            m.box("lamp", (-5.9 + 1.1 * i, 8.9, .9), (-5.3 + 1.1 * i, 8.9 + height, 1.1), flat(CYAN))
    # The tray with the tubes, under an arm.
    m.box("all", (-7, 7, -6.5), (7, 7.8, 1), dark)
    m.box("all", (-6, 7.8, -5.5), (2, 8.8, -.5), steel)
    for i in range(3):
        for z in (-4.6, -2.4):
            full = fill and i < 2
            m.box("all", (-5 + 2.4 * i, 8.8, z), (-3.8 + 2.4 * i, 11 if full else 9.4, z + 1.2), flat(BLOOD if full else (208, 222, 228)))
    m.box("all", (4, 7.8, -4.5), (6, 13, -2.5), steel)
    m.box("all", (-1, 12, -4), (6, 13.2, -3), dark)
    m.box("all", (-1.4, 10.4 if fill else 11.4, -4), (-.4, 13.2, -3), steel)
    # Three lamps on the front, and the drawer.
    m.box("all", (-6.5, 2.6, -8), (1.5, 5.8, -7.5), dark)
    m.box("all", (-3.6, 3.8, -8.4), (-1.4, 4.4, -8), steel)
    for i in range(3):
        lit = i < fill
        m.box("lamp" if lit else "all", (2.8 + 1.7 * i, 3.6, -7.8), (4 + 1.7 * i, 4.8, -7.5), flat(CYAN if lit else (40, 48, 56)))
    m.box("all", (3, 8.6, 1.5), (6.6, 12.8, 2), metal((92, 98, 106)))
    m.bake()
    return m


def workbench(fill):
    """Fill is how many parts are left."""
    m = Model("workbench")
    m.bone("all", None, (0, 0, 0))
    m.bone("lamp", "all", (0, 0, 0))
    shell, dark, steel = armor(SHELL, rivets=True, wear=1.3), metal(DARK), metal(STEEL)
    for x in (-7.5, 5):
        m.box("all", (x, 0, -6.5), (x + 2.5, 8, 7), dark)
    m.box("all", (-5, 1.5, -5.5), (5, 2.5, 6.5), steel)
    m.box("all", (-8, 8, -8), (8, 9.5, 8), shell)
    m.box("all", (-8.1, 8.3, -8.2), (8.1, 9.2, -8), hazard_paint())
    # Drawers on the left, bins with parts below.
    m.box("all", (-5, 5, -6), (5, 8, 6), metal((92, 98, 106)))
    m.box("all", (-4.4, 5.6, -6.4), (4.4, 7.4, -6), dark)
    m.box("all", (-1.5, 6.3, -6.8), (1.5, 6.8, -6.4), steel)
    for i in range(3):
        x = -4.6 + 3.2 * i
        m.box("all", (x, 2.5, -4.5), (x + 2.8, 4 if i < fill else 2.9, 4), metal(((196, 130, 60), (150, 158, 166), (98, 124, 160))[i]) if i < fill else rubber(DARK))
    # A tool wall at the back with a lamp, a vise, and an arm.
    m.box("all", (-8, 9.5, 6.5), (8, 14, 8), dark)
    for i, (h, color) in enumerate(((3, STEEL), (2.2, AMBER), (3.2, STEEL), (2.6, (176, 60, 48)))):
        m.box("all", (-6.6 + 2.4 * i, 13.4 - h, 6), (-5.6 + 2.4 * i, 13.4, 6.5), metal(color))
    m.box("lamp", (3.6, 12, 6), (7.2, 13, 6.5), flat((255, 226, 160)))
    m.box("all", (-6.5, 9.5, -5), (-3, 11, -2.5), steel)
    m.box("all", (-6.5, 11, -5), (-5.4, 12.4, -2.5), dark)
    m.box("all", (-4.1, 11, -5), (-3, 12.4, -2.5), dark)
    m.box("all", (3.6, 9.5, 2), (6.4, 10.5, 4.8), dark)
    m.box("all", (4.4, 10.5, 2.8), (5.6, 13.6, 4), armor(AMBER))
    m.box("all", (4.5, 12.6, -3), (5.5, 13.6, 4), armor(AMBER))
    m.box("all", (4.6, 10.6, -3), (5.4, 12.6, -2.2), steel)
    m.box("all", (-1.8, 9.5, -4.5), (2.2, 10.3, -.5), rubber((34, 72, 82)))
    m.box("all", (-.8, 10.3, -3.4), (1.2, 11.3, -1.4), metal((150, 158, 166)))
    m.bake()
    return m


if __name__ == "__main__":
    out = Path(sys.argv[1]) if len(sys.argv) > 1 else None
    if out:
        out.mkdir(parents=True, exist_ok=True)
    turns = {"north": 0, "east": 90, "south": 180, "west": 270}
    for name, make, shown in (("sample_analyzer", analyzer, 2), ("robot_workbench", workbench, 3)):
        for fill in range(4):
            model = make(fill)
            model.write_block(f"{name}_{fill}", ("lamp",))
            if out:
                model.preview(out / f"{name}_{fill}.png", yaw=35, pitch=28, size=(400, 400), scale=13, center=(0, 7, 0))
        save(f"blockstates/{name}.json", {"variants": {f"facing={side},fill={fill}": {"model": f"mantahcorp:block/{name}_{fill}", "y": turn} for side, turn in turns.items() for fill in range(4)}})
        save(f"models/item/{name}.json", {"parent": f"mantahcorp:block/{name}_{shown}"})
