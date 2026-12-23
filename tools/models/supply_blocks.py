"""The supply depot, the feeding station, the water trough, the landing beacon, and the parts of a power grid.

    python3 tools/models/supply_blocks.py            writes models, textures and block states
    python3 tools/models/supply_blocks.py <folder>   also draws previews there
"""
import json
import sys
from pathlib import Path

import numpy as np

import kit
from kit import Model, armor, flat, metal, rubber

kit.TEXELS = 2

SHELL = (214, 208, 194)
DARK = (50, 55, 64)
STEEL = (126, 134, 142)
AMBER = (236, 172, 40)
CRATES = ((170, 62, 52), (84, 142, 66), (64, 122, 178))


def hazard(art, face, w, h):
    yy, xx = np.mgrid[0:h, 0:w]
    art[..., :3] = np.where(((xx + yy) // 4 % 2)[..., None], AMBER, (34, 35, 38))


def slats(color):
    def detail(art, face, w, h):
        for x in range(3, w - 2, 5):
            art[1:-1, x, :3] *= .72
        if face in ("north", "south") and w > 10 and h > 8:
            art[h // 2 - 2:h // 2 + 2, w // 2 - 4:w // 2 + 4, :3] = (230, 232, 228)
    return armor(color, wear=.6, detail=detail)


def heap(color, spread):
    def paint(face, w, h, rng):
        art = np.ones((h, w, 4)) * 255
        for y in range(h):
            for x in range(w):
                art[y, x, :3] = np.clip(np.array(color) * (1 + rng.uniform(-spread, spread)), 0, 255)
        return art.astype(np.uint8)
    return paint


def depot(fill):
    m = Model("depot")
    m.bone("all", None, (0, 0, 0))
    steel, dark = metal(STEEL), metal(DARK)
    m.box("all", (-8, 0, -8), (8, 1.5, 8), metal((92, 98, 106)))
    m.box("all", (-8, 14.5, -8), (8, 16, 8), armor(SHELL, rivets=True))
    m.box("all", (-8, 1.5, 7), (8, 14.5, 8), armor(SHELL))
    for x in (-8, 7):
        for z in (-8, 7):
            m.box("all", (x, 1.5, z), (x + 1, 14.5, z + 1), dark)
        m.box("all", (x + (.2 if x < 0 else .4), 1.5, -7), (x + (.6 if x < 0 else .8), 14.5, 7), armor(SHELL))
    m.box("all", (-7, 7.5, -7.4), (7, 8.3, 7), steel)
    places = [(-6.4, 1.5), (-1.9, 1.5), (2.6, 1.5), (-6.4, 8.3), (-1.9, 8.3), (2.6, 8.3)]
    for i, (x, y) in enumerate(places[:fill * 2]):
        m.box("all", (x, y, -6.6), (x + 4, y + (4.6 if i % 2 else 5.2), 5), slats(CRATES[(i * 2 + i // 3) % 3]))
    m.bake()
    return m


def station(fill):
    m = Model("station")
    m.bone("all", None, (0, 0, 0))
    shell, dark, steel = armor(SHELL, wear=1.4), metal(DARK), metal(STEEL)
    m.box("all", (-7, 0, -7), (7, 1.5, 7), rubber(DARK))
    m.box("all", (-8, 1.5, -8), (8, 3, 8), dark)
    for low, high in (((-8, 3, -8), (8, 8, -6.5)), ((-8, 3, 3), (8, 11, 8)), ((-8, 3, -6.5), (-6.5, 8, 3)), ((6.5, 3, -6.5), (8, 8, 3))):
        m.box("all", low, high, shell)
    m.box("all", (-8.2, 5.8, -8.2), (8.2, 6.8, -7.9), hazard_paint())
    m.box("all", (-5, 7, 2.6), (5, 9.5, 3.2), dark)
    m.box("all", (-6, 9.2, 4), (6, 11.4, 7), steel)
    if fill:
        m.box("all", (-6.5, 3, -6.5), (6.5, 3 + 1.3 * fill, 3), heap((150, 108, 62), .28))
        if fill > 1:
            m.box("all", (-4.5, 3 + 1.3 * fill, -5), (3.5, 3.9 + 1.3 * fill, 1), heap((164, 120, 70), .28))
    m.bake()
    return m


def hazard_paint():
    base = flat((0, 0, 0))

    def paint(face, w, h, rng):
        art = base(face, w, h, rng).astype(float)
        hazard(art, face, w, h)
        return art.astype(np.uint8)
    return paint


def trough():
    m = Model("trough")
    m.bone("all", None, (0, 0, 0))
    shell, dark, steel = armor(SHELL, wear=1.2), metal(DARK), metal(STEEL)
    m.box("all", (-7, 0, -7), (7, 2, 7), rubber(DARK))
    m.box("all", (-8, 2, -8), (8, 3.5, 8), shell)
    for low, high in (((-8, 3.5, -8), (8, 9, -6.5)), ((-8, 3.5, 6.5), (8, 9, 8)), ((-8, 3.5, -6.5), (-6.5, 9, 6.5)), ((6.5, 3.5, -6.5), (8, 9, 6.5))):
        m.box("all", low, high, shell)

    def water(face, w, h, rng):
        art = np.ones((h, w, 4)) * 255
        yy, xx = np.mgrid[0:h, 0:w]
        wave = .5 + .5 * np.sin(xx * .7 + 2 * np.sin(yy * .45))
        art[..., :3] = np.array((44, 104, 168)) + wave[..., None] * np.array((26, 40, 40))
        return art.astype(np.uint8)
    m.box("all", (-6.5, 3.5, -6.5), (6.5, 7.8, 6.5), water)
    m.box("all", (-1, 8, 5.4), (1, 10, 8), steel)
    m.box("all", (-.6, 8.4, 3.4), (.6, 9.4, 5.6), dark)
    m.bake()
    return m


def beacon():
    m = Model("beacon")
    m.bone("all", None, (0, 0, 0))
    m.bone("lamp", "all", (0, 0, 0))
    shell, dark, steel = armor(SHELL), metal(DARK), metal(STEEL)
    m.box("all", (-5, 0, -5), (5, 2, 5), dark)
    m.box("all", (-4, 2, -4), (4, 3, 4), hazard_paint())
    m.box("all", (-2.5, 3, -2.5), (2.5, 9, 2.5), shell)
    m.box("all", (-3, 5, -3), (3, 5.8, 3), steel)
    m.box("all", (-3.2, 9, -3.2), (3.2, 10, 3.2), dark)
    m.box("lamp", (-2.4, 10, -2.4), (2.4, 14, 2.4), flat((255, 178, 48)))
    for x in (-3, 2.4):
        for z in (-3, 2.4):
            m.box("all", (x, 10, z), (x + .6, 14, z + .6), dark)
    m.box("all", (-3.2, 14, -3.2), (3.2, 15, 3.2), dark)
    m.box("all", (-.3, 15, -.3), (.3, 20, .3), steel)
    m.bake()
    return m


def generator(fill):
    m = Model("generator")
    m.bone("all", None, (0, 0, 0))
    m.bone("lamp", "all", (0, 0, 0))
    shell, dark, steel = armor(SHELL, rivets=True), metal(DARK), metal(STEEL)

    def grille(art, face, w, h):
        if face in ("east", "west", "north", "south"):
            for y in range(2, h - 2, 3):
                art[y, 2:-2, :3] *= .4
    m.box("all", (-8, 0, -7), (8, 2, 7), rubber(DARK))
    m.box("all", (-7.5, 2, -6.5), (3, 11, 6.5), shell)
    m.box("all", (3, 2, -6), (7.5, 12.5, 6), metal((84, 90, 98), detail=grille))
    m.box("all", (-6.5, 3.5, -7), (-.5, 9.5, -6.5), dark)
    m.box("all", (-8, 4, -4), (-7.5, 9, 4), metal((84, 90, 98), detail=grille))
    m.box("all", (-5.5, 11, -4), (1, 12.5, 4), dark)
    m.box("all", (-3, 12.5, 1), (-1, 16, 3), steel)
    m.box("all", (4, 12.5, -4), (6.5, 13.5, 4), hazard_paint())
    for i in range(3):
        color = ((206, 60, 44), (236, 172, 40), (86, 200, 96))[i] if i < fill else (40, 44, 50)
        m.box("lamp" if i < fill else "all", (-5.8, 4.3 + 1.7 * i, -7.3), (-1.2, 5.4 + 1.7 * i, -7), flat(color))
    m.bake()
    return m


def battery(charge):
    m = Model("battery")
    m.bone("all", None, (0, 0, 0))
    m.bone("lamp", "all", (0, 0, 0))
    shell, dark, steel = armor(SHELL, rivets=True), metal(DARK), metal(STEEL)
    m.box("all", (-8, 0, -8), (8, 2, 8), rubber(DARK))
    m.box("all", (-6.5, 2, -6.5), (6.5, 14, 6.5), metal((70, 76, 86)))
    for x in (-8, 5.5):
        for z in (-8, 5.5):
            m.box("all", (x, 2, z), (x + 2.5, 14, z + 2.5), shell)
    m.box("all", (-8, 14, -8), (8, 16, 8), shell)
    for i in range(3):
        lit = i < charge
        for low, high in (((-4.5, 0, -7), (4.5, 0, 7)), ((-7, 0, -4.5), (7, 0, 4.5))):
            y = 3.6 + 3.4 * i
            m.box("lamp" if lit else "all", (low[0], y, low[2]), (high[0], y + 2, high[2]), flat((74, 196, 236) if lit else (34, 40, 48)))
    m.bake()
    return m


def distributor(on):
    m = Model("distributor")
    m.bone("all", None, (0, 0, 0))
    m.bone("lamp", "all", (0, 0, 0))
    shell, dark, steel = armor(SHELL), metal(DARK), metal(STEEL)
    m.box("all", (-7, 0, -7), (7, 3, 7), dark)
    m.box("all", (-5, 3, -5), (5, 5, 5), shell)
    m.box("all", (-2, 5, -2), (2, 15, 2), steel)
    for y in (6, 9, 12):
        m.box("all", (-4, y, -4), (4, y + 1.2, 4), rubber((128, 84, 48)))
    m.box("lamp" if on else "all", (-2.6, 14, -2.6), (2.6, 16, 2.6), flat((74, 196, 236) if on else (34, 40, 48)))
    m.box("lamp" if on else "all", (-5.3, 3.6, -5.3), (5.3, 4.4, 5.3), flat((74, 196, 236) if on else (34, 40, 48)))
    m.bake()
    return m


def solar():
    m = Model("solar")
    m.bone("all", None, (0, 0, 0))
    dark, steel = metal(DARK), metal(STEEL)

    def cells(face, w, h, rng):
        art = np.ones((h, w, 4)) * 255
        yy, xx = np.mgrid[0:h, 0:w]
        shine = .5 + .5 * np.sin((xx + yy) * .16)
        art[..., :3] = np.array((22, 44, 98)) + shine[..., None] * np.array((14, 30, 52))
        art[(xx % 8 == 0) | (yy % 8 == 0), :3] = (150, 170, 190)
        art[(xx % 8 == 4), :3] *= 1.18
        art[[0, -1], :, :3] = art[:, [0, -1], :3] = (196, 200, 204)
        return np.clip(art, 0, 255).astype(np.uint8)
    m.box("all", (-6, 0, -6), (6, 1.5, 6), dark)
    m.box("all", (-2, 1.5, -2), (2, 6.5, 2), steel)
    for x in (-5, 4):
        m.box("all", (x, 1.5, -.5), (x + 1, 6.5, .5), steel)
    m.box("all", (-8, 6.5, -8), (8, 8, 8), metal((168, 174, 180)))
    m.box("all", (-7.8, 8, -7.8), (7.8, 8.6, 7.8), cells)
    m.bake()
    return m


def cable():
    """Block models by hand: a core, and an arm to the north that the block state turns."""
    from PIL import Image
    rng = np.random.default_rng(5)
    art = np.ones((16, 16, 4)) * 255
    art[..., :3] = np.array((44, 48, 54)) * (1 + rng.normal(0, .06, (16, 16, 1)))
    art[:, [5, 10], :3] = (186, 134, 44)
    path = kit.RESOURCES / "textures/block/power_cable.png"
    Image.fromarray(np.clip(art, 0, 255).astype(np.uint8)).save(path)
    base = {"textures": {"all": "mantahcorp:block/power_cable", "particle": "mantahcorp:block/power_cable"}}

    def box(low, high, faces):
        return {"from": low, "to": high, "faces": {f: {"uv": [5, 0, 11, 6], "texture": "#all"} for f in faces}}
    every = ("north", "south", "east", "west", "up", "down")
    save("models/block/power_cable_core.json", {**base, "elements": [box([5, 5, 5], [11, 11, 11], every)]})
    save("models/block/power_cable_arm.json", {**base, "elements": [box([5.5, 5.5, 0], [10.5, 10.5, 5], ("north", "east", "west", "up", "down"))]})
    save("models/item/power_cable.json", {"parent": "minecraft:block/block", **base, "elements": [box([5, 5, 0], [11, 11, 16], every)]})
    arms = {"north": {}, "east": {"y": 90}, "south": {"y": 180}, "west": {"y": 270}, "up": {"x": 270}, "down": {"x": 90}}
    save("blockstates/power_cable.json", {"multipart": [{"apply": {"model": "mantahcorp:block/power_cable_core"}}] + [
        {"when": {side: "true"}, "apply": {"model": "mantahcorp:block/power_cable_arm", **turn}} for side, turn in arms.items()]})


def save(path, data):
    path = kit.RESOURCES / path
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2) + "\n")


if __name__ == "__main__":
    out = Path(sys.argv[1]) if len(sys.argv) > 1 else None
    if out:
        out.mkdir(parents=True, exist_ok=True)
    turns = {"north": 0, "east": 90, "south": 180, "west": 270}
    for name, make in (("supply_depot", depot), ("feeding_station", station)):
        for fill in range(4):
            model = make(fill)
            model.write_block(f"{name}_{fill}")
            if out:
                model.preview(out / f"{name}_{fill}.png", yaw=35, pitch=28, size=(400, 400), scale=13, center=(0, 7, 0))
        save(f"blockstates/{name}.json", {"variants": {f"facing={side},fill={fill}": {"model": f"mantahcorp:block/{name}_{fill}", "y": turn} for side, turn in turns.items() for fill in range(4)}})
        save(f"models/item/{name}.json", {"parent": f"mantahcorp:block/{name}_{2 if name == 'supply_depot' else 3}"})
    for name, make, glowing in (("water_trough", trough, ()), ("landing_beacon", beacon, ("lamp",))):
        model = make()
        model.write_block(name, glowing)
        save(f"blockstates/{name}.json", {"variants": {"": {"model": f"mantahcorp:block/{name}"}}})
        save(f"models/item/{name}.json", {"parent": f"mantahcorp:block/{name}"})
        if out:
            model.preview(out / f"{name}.png", yaw=35, pitch=28, size=(400, 400), scale=13, center=(0, 7, 0))
    for fill in range(4):
        model = generator(fill)
        model.write_block(f"power_generator_{fill}", ("lamp",))
        if out:
            model.preview(out / f"power_generator_{fill}.png", yaw=35, pitch=28, size=(400, 400), scale=13, center=(0, 7, 0))
        model = battery(fill)
        model.write_block(f"battery_bank_{fill}", ("lamp",))
        if out:
            model.preview(out / f"battery_bank_{fill}.png", yaw=35, pitch=28, size=(400, 400), scale=13, center=(0, 7, 0))
    for on in (0, 1):
        model = distributor(on)
        model.write_block(f"power_distributor_{on}", ("lamp",))
        if out:
            model.preview(out / f"power_distributor_{on}.png", yaw=35, pitch=28, size=(400, 400), scale=13, center=(0, 7, 0))
    save("blockstates/power_generator.json", {"variants": {f"facing={side},fill={fill}": {"model": f"mantahcorp:block/power_generator_{fill}", "y": turn} for side, turn in turns.items() for fill in range(4)}})
    save("blockstates/battery_bank.json", {"variants": {f"charge={i}": {"model": f"mantahcorp:block/battery_bank_{i}"} for i in range(4)}})
    save("blockstates/power_distributor.json", {"variants": {f"charge={i}": {"model": f"mantahcorp:block/power_distributor_{min(i, 1)}"} for i in range(4)}})
    save("models/item/power_generator.json", {"parent": "mantahcorp:block/power_generator_3"})
    save("models/item/battery_bank.json", {"parent": "mantahcorp:block/battery_bank_3"})
    save("models/item/power_distributor.json", {"parent": "mantahcorp:block/power_distributor_1"})
    model = solar()
    model.write_block("solar_panel")
    if out:
        model.preview(out / "solar_panel.png", yaw=35, pitch=28, size=(400, 400), scale=13, center=(0, 7, 0))
    save("blockstates/solar_panel.json", {"variants": {"": {"model": "mantahcorp:block/solar_panel"}}})
    save("models/item/solar_panel.json", {"parent": "mantahcorp:block/solar_panel"})
    cable()
