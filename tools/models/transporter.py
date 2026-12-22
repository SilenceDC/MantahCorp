"""The transporter: an original many-wheeled flatbed shaped after the notes in docs/DESIGN.md.

    python3 tools/models/transporter.py            writes the model, texture and animation
    python3 tools/models/transporter.py <folder>   also draws previews there
"""
import sys
from pathlib import Path

import numpy as np

import kit
from kit import Model, armor, flat, metal, rubber
from motion import disc

SHELL = (196, 200, 202)
CHASSIS = (52, 56, 64)
DECK = (120, 127, 134)
DARK = (30, 32, 37)
ACCENT = (178, 62, 44)
AMBER = {"eyes": (255, 184, 32)}
AXLES = (-43, -23, -3, 17, 37)
WHEEL = 7.2
TOP = 19  # Height of the deck; TransporterEntity.DECK is the same in blocks.


def plating(art, face, w, h):
    """The deck: seams, raised grips and a hazard edge."""
    if face != "up":
        return
    art[:, w // 2 - 1:w // 2 + 1, :3] *= .55
    for y in range(h // 5, h - 4, h // 5):
        art[y:y + 2, :, :3] *= .55
    yy, xx = np.mgrid[0:h, 0:w]
    grip = ((xx // 6 + yy // 6) % 2 == 0) & (xx % 6 > 1) & (xx % 6 < 4) & (yy % 6 > 1) & (yy % 6 < 4)
    art[grip, :3] *= 1.13
    edge = np.minimum(np.minimum(xx, w - 1 - xx), np.minimum(yy, h - 1 - yy))
    band = (edge >= 2) & (edge < 9)
    art[band & ((xx + yy) // 9 % 2 == 0), :3] = (214, 170, 52)
    art[band & ((xx + yy) // 9 % 2 == 1), :3] = DARK


def hub(art, face, w, h):
    if face in ("east", "west"):
        art[h // 2 - 1:h // 2 + 1, :, :3] *= .7


def slats(art, face, w, h):
    if face in ("north", "south"):
        for y in range(4, h - 3, 5):
            art[y:y + 2, 4:-4, :3] *= .5


def build():
    kit.TEXELS = 2  # It is as large as eight B.R.A.D.s.
    m = Model("transporter")
    m.bone("root", None, (0, 0, 0))
    m.bone("body", "root", (0, 10, 0))
    m.bone("eyes", "body", (0, 10, 0))
    shell, chassis, steel, dark = armor(SHELL), metal(CHASSIS), metal((92, 98, 106)), rubber(DARK, 3)

    # Deck on a deep spine, with beams out to every axle.
    m.box("body", (-29, TOP - 2.5, -52), (29, TOP, 54), metal(DECK, plating))
    m.box("body", (-9, 6, -48), (9, TOP - 2.5, 50), chassis)
    m.pair("body", (9, 11, -50), (27.5, TOP - 2.5, 52), metal((40, 43, 50)))
    for z in AXLES:
        m.box("body", (-20, WHEEL - 1.4, z - 1.4), (20, WHEEL + 1.4, z + 1.4), steel)
        m.pair("body", (15, 8.5, z - 3), (18, 13, z + 3), metal(ACCENT))
    # Skirts between the wheels carry the lights.
    for a, b in zip(AXLES, AXLES[1:]):
        middle = (a + b) / 2
        m.pair("body", (27, 9.5, middle - 2.6), (29.6, TOP - 1, middle + 2.6), shell)
        m.pair("eyes", (29.5, 13.5, middle - 1.6), (30, 15, middle + 1.6), flat((255, 255, 255)))
    for z in (-50.5, 48):
        m.pair("body", (24, 9, z), (29.8, TOP - 1, z + 4), shell)
    m.pair("body", (28.6, TOP - .6, -47), (29.6, TOP + 1, 53), steel)
    # Tie-down points.
    for z in (-26, 0, 26, 46):
        m.pair("body", (23, TOP - .1, z - 1.5), (26, TOP + .5, z + 1.5), metal(ACCENT))

    # Front: a low control unit where the driver stands, with a sensor bar.
    m.box("body", (-23, 5.5, -60), (23, TOP - 1, -52), shell)
    m.pair("body", (23, 7.5, -58), (28, TOP - 1, -52), shell)
    m.box("body", (-17, 8, -61.5), (17, 15.5, -60), metal((64, 69, 77), slats))
    m.pair("eyes", (18, 11.5, -60.6), (22, 14.5, -60), flat((255, 255, 255)))
    m.box("body", (-23, TOP - 1, -59.5), (23, TOP, -51), metal((78, 84, 92)))
    m.box("body", (2, TOP, -59), (21, TOP + 6, -55.5), shell)
    m.box("body", (4, TOP + 5.4, -58.6), (19, TOP + 7, -53.6), metal((44, 48, 56)), (-24, 0, 0))
    m.box("eyes", (6, TOP + 6.5, -57.2), (17, TOP + 7.3, -54.2), flat((255, 255, 255)), (-24, 0, 0))
    m.box("body", (-20, TOP, -58.5), (-4, TOP + 1, -51), metal((58, 63, 71)))
    # Rear: a hinged lip and the winch that pulls the load aboard.
    m.box("body", (-26, TOP - 4.5, 54), (26, TOP - 1, 57), metal(DECK))
    m.box("body", (-23, 6.5, 50), (23, TOP - 4.5, 54), shell)
    m.pair("eyes", (18, 9.5, 53.9), (22, 12.5, 54.5), flat((255, 255, 255)))
    m.box("body", (-6, TOP, -50), (6, TOP + 4, -45), chassis)
    m.box("body", (-7.5, TOP + .6, -48.8), (7.5, TOP + 3.4, -46.2), steel)

    for i, z in enumerate(AXLES):
        for side in ("l", "r"):
            m.bone(f"wheel_{side}{i}", "body", (0, WHEEL, z))
        disc(m, f"wheel_#{i}", (WHEEL, z), WHEEL, 18, 27, dark)
        disc(m, f"wheel_#{i}", (WHEEL, z), WHEEL * .66, 26.4, 27.8, metal((168, 173, 177), hub))
        disc(m, f"wheel_#{i}", (WHEEL, z), WHEEL * .24, 27.6, 28.5, metal(CHASSIS))
    m.bake()
    return m


if __name__ == "__main__":
    model = build()
    model.write({"idle": {"loop": True, "animation_length": 1, "bones": {"body": {"position": [0, 0, 0]}}}})
    model.icon("transporter", AMBER, scale=4.9, center=(0, 10, 0), light=1.25)
    print(f"transporter: {model.cube_count()} cubes, texture {model.texture.shape[1]}x{model.texture.shape[0]}, bounds {[a.round(1).tolist() for a in model.bounds()]}")
    if len(sys.argv) > 1:
        out = Path(sys.argv[1])
        out.mkdir(parents=True, exist_ok=True)
        view = {"size": (900, 520), "scale": 6.6, "center": (0, 11, 0), "tint": AMBER}
        for name, yaw, pitch in (("quarter", 40, 22), ("side", 90, 4), ("back", 215, 26), ("front", 8, 12)):
            model.preview(out / f"t_{name}.png", yaw=yaw, pitch=pitch, **view)
