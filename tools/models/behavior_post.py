"""The behavior post: a pole with four loudspeakers, a screen and a lamp on top.

    python3 tools/models/behavior_post.py            writes the model, texture and block state
    python3 tools/models/behavior_post.py <folder>   also draws a preview there
"""
import sys
from pathlib import Path

import kit
from kit import Model, armor, flat, metal, rubber
from supply_blocks import AMBER, DARK, SHELL, STEEL, save

kit.TEXELS = 4

CYAN = (96, 214, 240)
LIME = (150, 230, 90)


def grille(art, face, w, h):
    """Holes of a loudspeaker."""
    for y in range(2, h - 2, 3):
        for x in range(2 + (y // 3) % 2, w - 2, 3):
            art[y, x, :3] = (14, 17, 21)


def post():
    m = Model("post")
    m.bone("all", None, (0, 0, 0))
    m.bone("lamp", "all", (0, 0, 0))
    shell, dark, steel = armor(SHELL), metal(DARK), metal(STEEL)
    m.box("all", (-5, 0, -5), (5, 1, 5), rubber(DARK))
    m.box("all", (-4, 1, -4), (4, 2, 4), armor(SHELL, rivets=True))
    m.box("all", (-1.5, 2, -1.5), (1.5, 8, 1.5), steel)
    m.box("all", (-2, 4.4, -2), (2, 5.4, 2), dark)
    m.box("lamp", (-2.1, 4.7, -2.1), (2.1, 5.1, 2.1), flat(AMBER))
    # The head: a box with a loudspeaker on each side.
    m.box("all", (-3.5, 8, -3.5), (3.5, 13.6, 3.5), shell)
    for low, high in (((-2.6, 8.8, -4.3), (2.6, 12.8, -3.5)), ((-2.6, 8.8, 3.5), (2.6, 12.8, 4.3)), ((-4.3, 8.8, -2.6), (-3.5, 12.8, 2.6)), ((3.5, 8.8, -2.6), (4.3, 12.8, 2.6))):
        m.box("all", low, high, metal((58, 64, 74), detail=grille))
    m.box("all", (-3, 13.6, -3), (3, 14.2, 3), dark)
    m.box("lamp", (-2.2, 14.2, -2.2), (2.2, 15.4, 2.2), flat(CYAN))
    m.box("all", (-2.5, 15.4, -2.5), (2.5, 16, 2.5), dark)
    for x in (-3.2, 2.2):
        for z in (-3.2, 2.2):
            m.box("lamp", (x, 13.6, z), (x + 1, 14.5, z + 1), flat(LIME))
    m.bake()
    return m


if __name__ == "__main__":
    model = post()
    model.write_block("behavior_post", ("lamp",))
    if len(sys.argv) > 1:
        out = Path(sys.argv[1])
        out.mkdir(parents=True, exist_ok=True)
        model.preview(out / "behavior_post.png", yaw=35, pitch=24, size=(500, 500), scale=22, center=(0, 8, 0))
    save("blockstates/behavior_post.json", {"variants": {"": {"model": "mantahcorp:block/behavior_post"}}})
    save("models/item/behavior_post.json", {"parent": "mantahcorp:block/behavior_post"})
