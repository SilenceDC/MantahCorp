"""What a vet carries: the scanner and the medicine injector, as item models.

The scanner looks north and shows its screen to whoever holds it. Run with a folder to get previews.
"""
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

from kit import FACES, RESOURCES, Model, _save, _tidy, armor, flat, metal, rubber

SHELL, CHASSIS, ACCENT, TEAL = (226, 231, 234), (58, 64, 73), (150, 158, 166), (40, 140, 160)
FRAMES = 16


def scanner():
    m = Model("veterinary_scanner")
    for bone in ("body", "glow", "screen"):
        m.bone(bone, None, (0, 0, 0))
    shell, dark, steel = armor(SHELL, wear=0), metal(CHASSIS), metal(ACCENT)
    m.box("body", (-1.2, -7, -.6), (1.2, 0, 1.6), rubber((44, 49, 57), 3))
    m.box("body", (-1.5, -7.6, -.9), (1.5, -7, 1.9), dark)
    m.box("body", (-.6, -1.8, -1.4), (.6, -.4, -.6), metal(TEAL))
    m.box("body", (-1.8, 0, -1.2), (1.8, 1.4, 1.8), dark)
    # The head: a wide frame, stepped corners, and a screen on the near side.
    m.box("body", (-5, 2, -1), (5, 7.6, 1.4), shell)
    m.box("body", (-4, 1.2, -1), (4, 8.6, 1.3), shell)
    m.box("body", (-4.5, 2.2, 1.2), (4.5, 7.5, 1.9), dark)
    m.box("screen", (-4, 2.6, 1.9), (4, 7.1, 2), flat((255, 255, 255)))
    # The far side sends out the light: a dark ring with four lamps.
    m.box("body", (-3, 2.4, -2), (3, 7.6, -1), dark)
    m.box("glow", (-2.4, 3, -2.3), (2.4, 3.6, -2), flat((130, 240, 255)))
    m.box("glow", (-2.4, 6.4, -2.3), (2.4, 7, -2), flat((130, 240, 255)))
    m.box("glow", (-2.4, 3.6, -2.3), (-1.8, 6.4, -2), flat((130, 240, 255)))
    m.box("glow", (1.8, 3.6, -2.3), (2.4, 6.4, -2), flat((130, 240, 255)))
    m.box("body", (-1, 4, -2.7), (1, 6, -2), steel)
    for x in (-5.6, 5):
        m.box("body", (x, 3, -.6), (x + .6, 6.6, 1), metal(TEAL))
    m.box("body", (-3.4, 8.6, -.4), (-2.8, 10.6, .2), steel)
    m.box("glow", (-3.5, 10.6, -.5), (-2.7, 11.2, .3), flat((130, 240, 255)))
    m.bake()
    return m


def injector():
    m = Model("medicine_injector")
    for bone in ("body", "glow", "screen"):
        m.bone(bone, None, (0, 0, 0))
    shell, dark, steel = armor(SHELL, wear=0), metal(CHASSIS), metal(ACCENT)
    m.box("body", (-1.1, -6, 1), (1.1, .4, 3.6), rubber((44, 49, 57), 3))
    m.box("body", (-1.4, -6.6, .8), (1.4, -6, 3.9), dark)
    m.box("body", (-.4, -2.4, -.4), (.4, -.2, .2), metal(TEAL))
    m.box("body", (-1.6, .4, -5), (1.6, 3.6, 5), shell)
    m.box("body", (-1.8, 1.2, -4), (1.8, 2.2, 4.2), dark)
    m.box("body", (-1.3, .8, 5), (1.3, 3.2, 6), dark)
    # The dose lies on top, in two clamps.
    m.box("glow", (-1, 3.8, -3), (1, 5.8, 3), flat((70, 214, 190)))
    for z in (-3.6, 2.6):
        m.box("body", (-1.4, 3.5, z), (1.4, 6.1, z + 1), steel)
    m.box("body", (-1, 1, -7), (1, 3, -5), dark)
    m.box("body", (-.6, 1.4, -9), (.6, 2.6, -7), steel)
    m.box("body", (-.15, 1.85, -12), (.15, 2.15, -9), steel)
    m.bake()
    return m


def write(model, middle, display):
    """An item model whose middle is in the middle of the slot. Glowing parts are drawn at full brightness."""
    size = max(model.texture.shape[:2])
    sheet = np.zeros((size, size, 4), np.uint8)
    sheet[:model.texture.shape[0], :model.texture.shape[1]] = model.texture
    elements = []
    for bone in model.bones.values():
        for cube in bone.cubes:
            move = np.array((8, 8, 8)) - middle
            element = {"from": _tidy(cube.low + move), "to": _tidy(cube.high + move)}
            if bone.name != "body":
                element["shade"] = False
                element["neoforge_data"] = {"block_light": 15, "sky_light": 15, "ambient_occlusion": False}
            element["faces"] = {}
            for face in FACES:
                u, v, w, h = (value * 16 / size for value in cube.uv[face])
                screen = bone.name == "screen" and face == "south"
                element["faces"][face] = {"uv": [0, 0, 16, 16] if screen else _tidy((u, v, u + w, v + h)), "texture": "#screen" if screen else "#all"}
            elements.append(element)
    textures = {"all": f"mantahcorp:item/{model.name}", "particle": f"mantahcorp:item/{model.name}"}
    if model.bones["screen"].cubes:
        textures["screen"] = "mantahcorp:item/scanner_screen"
    _save(RESOURCES / f"models/item/{model.name}.json", {"gui_light": "front", "textures": textures, "elements": elements, "display": display})
    Image.fromarray(sheet).save(RESOURCES / f"textures/item/{model.name}.png", optimize=True)


def screens():
    """The screen at rest, and a film of a line that sweeps over a figure while it scans."""
    def base(back):
        image = Image.new("RGB", (32, 32), back)
        d = ImageDraw.Draw(image)
        for i in range(4, 32, 6):
            d.line([(i, 0), (i, 31)], fill="#1d4d86")
            d.line([(0, i), (31, i)], fill="#1d4d86")
        return image

    rest = base("#0f2c55")
    ImageDraw.Draw(rest).line([(2, 17), (10, 17), (12, 11), (15, 25), (18, 14), (20, 17), (29, 17)], fill="#5fd0ea")
    rest.save(RESOURCES / "textures/item/scanner_screen.png")
    film = Image.new("RGB", (32, 32 * FRAMES))
    for i in range(FRAMES):
        frame = base("#134a80")
        d = ImageDraw.Draw(frame)
        # A long-necked animal in a few strokes.
        d.line([(4, 19), (10, 16), (21, 16), (25, 8), (28, 9)], fill="#8fe9ff", width=2)
        for x in (12, 20):
            d.line([(x, 17), (x, 25)], fill="#8fe9ff", width=2)
        y = round(3 + 25 * (.5 - .5 * np.cos(2 * np.pi * i / FRAMES)))
        d.line([(0, y), (31, y)], fill="#ffffff")
        d.line([(0, y + 1), (31, y + 1)], fill="#6fe6ff")
        film.paste(frame, (0, 32 * i))
    film.save(RESOURCES / "textures/item/scanner_screen_active.png")
    (RESOURCES / "textures/item/scanner_screen_active.png.mcmeta").write_text('{"animation": {"frametime": 2}}\n')


if __name__ == "__main__":
    hands = {"thirdperson_righthand": {"rotation": [0, 0, 0], "translation": [0, 3, -1], "scale": [.6, .6, .6]},
             "thirdperson_lefthand": {"rotation": [0, 0, 0], "translation": [0, 3, -1], "scale": [.6, .6, .6]},
             "ground": {"translation": [0, 2, 0], "scale": [.5, .5, .5]}, "fixed": {"rotation": [0, 0, 0], "scale": [.8, .8, .8]}}
    scan, gun = scanner(), injector()
    write(scan, (0, 1.8, 0), {**hands, "gui": {"rotation": [12, 28, 0], "scale": [.82, .82, .82]},
                              "firstperson_righthand": {"rotation": [-8, 12, 0], "translation": [-2, 4.5, 0], "scale": [.62, .62, .62]},
                              "firstperson_lefthand": {"rotation": [-8, -12, 0], "translation": [-2, 4.5, 0], "scale": [.62, .62, .62]}})
    write(gun, (0, 0, -3), {**hands, "gui": {"rotation": [18, 235, 0], "scale": [.85, .85, .85]},
                            "firstperson_righthand": {"rotation": [4, 6, 0], "translation": [0, 3.5, 0], "scale": [.62, .62, .62]},
                            "firstperson_lefthand": {"rotation": [4, -6, 0], "translation": [0, 3.5, 0], "scale": [.62, .62, .62]}})
    screens()
    active = {"parent": "mantahcorp:item/veterinary_scanner", "textures": {"screen": "mantahcorp:item/scanner_screen_active"}}
    _save(RESOURCES / "models/item/veterinary_scanner_active.json", active)
    path = RESOURCES / "models/item/veterinary_scanner.json"
    import json
    data = json.loads(path.read_text())
    data["overrides"] = [{"predicate": {"mantahcorp:scanning": 1}, "model": "mantahcorp:item/veterinary_scanner_active"}]
    _save(path, data)
    if len(sys.argv) > 1:
        out = Path(sys.argv[1])
        out.mkdir(parents=True, exist_ok=True)
        scan.preview(out / "scan_far.png", yaw=30, pitch=15, size=(500, 500), scale=22, center=(0, 2, 0), tint={"screen": (60, 160, 220)})
        scan.preview(out / "scan_near.png", yaw=205, pitch=15, size=(500, 500), scale=22, center=(0, 2, 0), tint={"screen": (60, 160, 220)})
        gun.preview(out / "gun.png", yaw=60, pitch=15, size=(500, 500), scale=22, center=(0, 0, -3))
