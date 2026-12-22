"""The treatment arm of a medical bay: a foot, a turning shoulder and two long parts, all pointing up.

The game bends the bones turret, upper and fore, see ArmPose. Run with a folder to get preview pictures.
"""
import math
import sys
from pathlib import Path

from kit import Model, armor, flat, metal, rubber

SHELL, CHASSIS, ACCENT, TEAL = (224, 229, 232), (62, 68, 77), (150, 158, 166), (44, 132, 152)
SHOULDER, ELBOW, TIP = 20, 56, 96  # The same lengths as in ArmPose.


def stripe(art, face, w, h):
    if face in ("east", "west", "north", "south") and h > 24:
        art[h // 6:h // 6 + 5, 2:-2, :3] = TEAL


def build():
    m = Model("treatment_arm")
    m.bone("base", None, (0, 0, 0))
    m.bone("glow_base", "base", (0, 0, 0))
    m.bone("turret", "base", (0, 14, 0))
    m.bone("upper", "turret", (0, SHOULDER, 0))
    m.bone("fore", "upper", (0, ELBOW, 0))
    m.bone("glow_fore", "fore", (0, ELBOW, 0))
    shell, dark, steel, hose = armor(SHELL, detail=stripe), metal(CHASSIS), metal(ACCENT), rubber((38, 42, 48), 3)

    m.box("base", (-7, 0, -7), (7, 3, 7), dark)
    m.box("base", (-5.5, 3, -5.5), (5.5, 11, 5.5), armor(SHELL))
    m.box("base", (-6, 6, -4), (6, 9.5, 4), dark)
    m.box("glow_base", (-5.7, 3.6, -5.7), (5.7, 4.6, 5.7), flat((255, 255, 255)))
    m.box("base", (-4.5, 11, -4.5), (4.5, 13, 4.5), steel)
    # Shoulder: a fork that turns.
    m.box("turret", (-6, 13, -5), (6, 15, 5), dark)
    m.pair("turret", (3.6, 15, -3.5), (6, SHOULDER + 3, 3.5), armor(SHELL))
    m.pair("turret", (6, SHOULDER - 1.8, -1.8), (6.7, SHOULDER + 1.8, 1.8), steel)

    m.box("upper", (-3.4, SHOULDER - 3, -3), (3.4, SHOULDER + 3, 3), dark)
    m.box("upper", (-3, SHOULDER + 3, -2.7), (3, ELBOW - 5, 2.7), shell)
    m.box("upper", (-1.6, SHOULDER + 5, 2.7), (1.6, ELBOW - 7, 3.6), hose)
    m.pair("upper", (2.6, ELBOW - 7, -2.6), (4.6, ELBOW + 2.6, 2.6), armor(SHELL))
    m.pair("upper", (4.6, ELBOW - 1.6, -1.6), (5.2, ELBOW + 1.6, 1.6), steel)

    m.box("fore", (-2.5, ELBOW - 2.6, -2.6), (2.5, ELBOW + 2.6, 2.6), dark)
    m.box("fore", (-2.3, ELBOW + 2.6, -2.2), (2.3, TIP - 13, 2.2), shell)
    m.box("fore", (-1.2, ELBOW + 4, 2.2), (1.2, TIP - 14, 3), hose)
    # Hand: a wrist, a ring of light and three thin tools.
    m.box("fore", (-1.7, TIP - 13, -1.7), (1.7, TIP - 9, 1.7), dark)
    m.box("fore", (-3.2, TIP - 9, -3.2), (3.2, TIP - 6, 3.2), armor(SHELL))
    m.box("glow_fore", (-3.4, TIP - 7, -3.4), (3.4, TIP - 6.2, 3.4), flat((255, 255, 255)))
    m.pair("fore", (1.4, TIP - 6, -.5), (2.4, TIP - 1.5, .5), steel)
    m.box("fore", (-.6, TIP - 6, -2.4), (.6, TIP - 2.5, -1.4), steel)
    m.box("glow_fore", (-.5, TIP - 6, -.5), (.5, TIP, .5), flat((255, 255, 255)))
    m.bake()
    return m


def pose(upper, fore):
    return {"upper": {"rotation": (math.degrees(upper), 0, 0)}, "fore": {"rotation": (math.degrees(fore), 0, 0)}}


if __name__ == "__main__":
    model = build()
    model.write({"idle": {"loop": True, "animation_length": 1, "bones": {"base": {"position": [0, 0, 0]}}}})
    glow = {"glow_base": (111, 240, 255), "glow_fore": (111, 240, 255)}
    # The icon shows it bent, because it is far too tall upright.
    picture = model.preview(None, pose(.1, 1.75), yaw=60, pitch=16, size=(640, 640), scale=11, center=(0, 32, -13), tint=glow, clear=True)
    from PIL import Image
    from kit import RESOURCES
    small = picture.resize((32, 32), Image.BOX)
    small.putalpha(small.getchannel("A").point(lambda v: 255 if v > 90 else 0))
    small.save(RESOURCES / "textures/item/treatment_arm.png")
    print(f"treatment_arm: {model.cube_count()} cubes, texture {model.texture.shape[1]}x{model.texture.shape[0]}")
    if len(sys.argv) > 1:
        out = Path(sys.argv[1])
        out.mkdir(parents=True, exist_ok=True)
        model.preview(out / "arm_up.png", yaw=35, pitch=15, size=(500, 800), scale=7, center=(0, 48, 0), tint=glow)
        model.preview(out / "arm_work.png", pose(.1, 1.9), yaw=60, pitch=12, size=(700, 700), scale=8, center=(0, 34, -14), tint=glow)
