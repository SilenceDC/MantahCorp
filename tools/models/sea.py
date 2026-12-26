"""What works in the water: buoys, the water drone and its dock. All of it is a design of our own.

    python3 tools/models/sea.py            writes the models, textures, icons and block states
    python3 tools/models/sea.py <folder>   also draws previews there
"""
import math
import sys
from pathlib import Path

import numpy as np

import kit
from kit import Model, armor, flat, metal, rubber
from supply_blocks import save

ORANGE = (226, 104, 34)
GREEN = (44, 158, 96)
WHITE = (228, 230, 226)
DARK = (44, 48, 55)
STEEL = (140, 148, 157)
CYAN = (96, 224, 250)
LIME = (120, 255, 150)
NAVY = (38, 66, 92)
YELLOW = (232, 178, 40)


def octagon(m, bone, y0, y1, radius, paint):
    """Three boxes that look round from above. Block models cannot be turned."""
    r, s = radius, radius * .42
    m.box(bone, (-r, y0, -s), (r, y1, s), paint)
    m.box(bone, (-s, y0 + .01, -r), (s, y1 - .01, r), paint)
    d = radius * .74
    m.box(bone, (-d, y0 + .02, -d), (d, y1 - .02, d), paint)


def buoy(color, lamp, gate):
    kit.TEXELS = 4
    m = Model("buoy")
    m.bone("all", None, (0, 0, 0))
    m.bone("lamp", "all", (0, 0, 0))
    paint, white, dark = armor(color), armor(WHITE), metal(DARK)
    octagon(m, "all", -7, -4, 4.4, dark)
    octagon(m, "all", -4, -1, 6.4, paint)
    octagon(m, "all", -1, 1, 7, rubber(DARK))
    octagon(m, "all", 1, 3, 6.2, white)
    octagon(m, "all", 3, 5, 4.8, paint)
    # The mast: four posts, a ring, and the emitter in the middle.
    for x in (-2.9, 2.1):
        for z in (-2.9, 2.1):
            m.box("all", (x, 5, z), (x + .8, 11, z + .8), metal(STEEL))
    m.box("lamp", (-1.2, 5, -1.2), (1.2, 10.4, 1.2), flat(CYAN if not gate else LIME))
    m.box("all", (-3.4, 7.4, -3.4), (3.4, 8.2, 3.4), dark)
    m.box("all", (-3.4, 11, -3.4), (3.4, 12, 3.4), paint)
    m.box("lamp", (-1.5, 12, -1.5), (1.5, 14, 1.5), flat(lamp))
    if gate:
        for x in (-7.6, 6.4):
            m.box("all", (x, 1, -1.4), (x + 1.2, 7, 1.4), dark)
            m.box("lamp", (x + .2, 7, -1), (x + 1, 8, 1), flat(LIME))
    m.bake()
    return m


def lens(art, face, w, h):
    if face == "north":
        yy, xx = np.mgrid[0:h, 0:w]
        r = np.hypot(xx - (w - 1) / 2, yy - (h - 1) / 2) / (min(w, h) / 2)
        art[r < .85, :3] = (20, 30, 44)
        art[r < .5, :3] = (52, 110, 150)


def drone():
    """A small torpedo with a wide wing like a manta, two thrusters, and lamps in front."""
    kit.TEXELS = 4
    m = Model("water_drone")
    m.bone("root", None, (0, 0, 0))
    m.bone("tilt", "root", (0, 5, 0))
    m.bone("body", "tilt", (0, 5, 0))
    m.bone("eyes", "body", (0, 5, 0))
    m.bone("emitters", "body", (0, 5, 0))
    m.bone("tail", "body", (0, 5, 9))
    for hand, sign in (("l", 1), ("r", -1)):
        m.bone(f"wing_{hand}", "body", (4 * sign, 5, 0))
        m.bone(f"prop_{hand}", "body", (6.4 * sign, 4.2, 9.4))
    navy, yellow, dark, steel = armor(NAVY, rivets=True), armor(YELLOW), metal(DARK), metal(STEEL)
    m.box("body", (-3.4, 2.6, -8), (3.4, 7.4, 7), navy)
    m.box("body", (-2.6, 7.4, -6), (2.6, 8.4, 6), yellow)
    m.box("body", (-2.6, 1.8, -6), (2.6, 2.6, 6), dark)
    m.pair("body", (3.4, 3.4, -6.4), (4.4, 6.6, 6), navy)
    m.box("body", (-2.6, 3.2, -10), (2.6, 6.8, -8), dark)
    m.box("body", (-1.7, 3.3, -11), (1.7, 6.7, -10), metal(STEEL, lens))
    m.pair("eyes", (1.9, 5.5, -10.4), (2.9, 6.5, -9.9), flat((255, 255, 255)))
    m.pair("eyes", (4.3, 4.8, -5.6), (4.6, 5.3, 5), flat((255, 255, 255)))
    m.box("eyes", (-.5, 8.3, -4), (.5, 8.6, 4), flat((255, 255, 255)))
    # A dorsal fin with an antenna.
    m.box("body", (-.6, 8.2, 1), (.6, 11.4, 5), navy, (24, 0, 0), (0, 8.4, 3))
    m.box("body", (-.2, 9.4, 4.6), (.2, 14, 5), rubber(DARK), (18, 0, 0), (0, 9.4, 4.8))
    # Wings in three steps, each a little shorter and thinner.
    m.pair("wing_#", (4, 4.2, -4.6), (8, 5.8, 5), navy)
    m.pair("wing_#", (8, 4.4, -3), (11.4, 5.6, 4.6), navy)
    m.pair("wing_#", (11.4, 4.6, -.8), (14, 5.4, 4.2), yellow)
    m.pair("wing_#", (4, 5.8, -3), (9, 6.1, 2.6), yellow)
    m.pair("emitters", (12.4, 3.8, .4), (13.6, 6.2, 2.8), flat((130, 236, 255)))
    # Thrusters.
    m.pair("body", (4.8, 2.6, 4), (8, 5.8, 9), dark)
    m.pair("body", (4.2, 5.8, 7), (8.6, 6.4, 11), yellow)
    m.pair("body", (4.2, 2, 7), (8.6, 2.6, 11), yellow)
    m.pair("body", (4.2, 2.6, 7), (4.7, 5.8, 11), yellow)
    m.pair("body", (8.1, 2.6, 7), (8.6, 5.8, 11), yellow)
    m.pair("prop_#", (6, 3.8, 9), (6.8, 4.6, 10.6), steel)
    for a in (0, 90):
        m.pair("prop_#", (4.9, 3.9, 9.6), (7.9, 4.5, 10.1), steel, (0, 0, a), (6.4, 4.2, 9.8))
    m.box("tail", (-.6, 4.4, 7), (.6, 5.6, 12.4), navy)
    m.box("tail", (-.5, 2.2, 11), (.5, 8.4, 13.6), yellow)
    # The arm for samples and darts.
    m.box("body", (-1, .8, -6.4), (1, 1.9, -3), steel)
    m.box("body", (-.5, 1, -9), (.5, 1.6, -6.4), dark)
    m.bake()
    return m


def drone_clips():
    def clip(length, bones):
        return {"loop": True, "animation_length": length, "bones": bones}

    def wave(length, wing, sway, lift):
        steps = 12
        times = [length * i / steps for i in range(steps + 1)]
        phase = [2 * math.pi * i / steps for i in range(steps + 1)]
        frames = lambda make: {f"{t:.4f}": [round(v, 3) for v in make(p)] for t, p in zip(times, phase)}
        return {"wing_l": {"rotation": frames(lambda p: (0, 0, wing * math.sin(p)))}, "wing_r": {"rotation": frames(lambda p: (0, 0, -wing * math.sin(p)))},
                "tail": {"rotation": frames(lambda p: (0, sway * math.sin(p + .6), 0))},
                "body": {"position": frames(lambda p: (0, lift * math.sin(p - .5), 0)), "rotation": frames(lambda p: (lift * 1.6 * math.sin(p), 0, 0))}}

    spin = {f"prop_{hand}": {"rotation": {f"{.5 * i / 4:.4f}": [0, 0, 720 * way * i / 4] for i in range(5)}} for hand, way in (("l", 1), ("r", -1))}
    return {"hover": clip(4, wave(4, 5, 5, .5)), "swim": clip(1.6, wave(1.6, 13, 14, .35)), "barrier": clip(1.2, wave(1.2, 4, 6, .15)),
            "landed": clip(1, {"wing_l": {"rotation": [0, 0, -4]}, "wing_r": {"rotation": [0, 0, 4]}}), "spin": clip(.5, spin)}


def dock(charging):
    """Three ribs around a plate, open at the front, with lights along them."""
    kit.TEXELS = 4
    m = Model("water_drone_station")
    glow = (110, 255, 140) if charging else (110, 214, 250)
    m.bone("base", None, (0, 0, 0))
    m.bone("lights", "base", (0, 0, 0))
    navy, steel, dark = armor(NAVY), metal(STEEL), metal(DARK)

    def edge(art, face, w, h):
        if face == "up":
            yy, xx = np.mgrid[0:h, 0:w]
            rim = np.minimum(np.minimum(xx, w - 1 - xx), np.minimum(yy, h - 1 - yy))
            art[(rim >= 2) & (rim < 6) & ((xx + yy) // 6 % 2 == 0), :3] = YELLOW

    m.box("base", (-9, 0, -11), (9, 1, 13), dark)
    m.box("base", (-10.5, .8, -12.5), (10.5, 2, 14), metal((86, 96, 106), edge))
    m.box("lights", (-1, 1.95, -9), (1, 2.1, 10), flat(glow))
    for z in (-7, 2, 11):
        for x0, x1, y0, y1 in ((10.5, 12.5, 0, 6), (12.5, 14.5, 5, 9)):
            m.pair("base", (x0, y0, z - 1), (x1, y1, z + 1), navy)
        m.pair("lights", (14.5, 6, z - .5), (14.8, 8.4, z + .5), flat(glow))
    m.pair("base", (13, 6.4, -7), (14, 7.6, 11), steel)
    m.box("base", (-5, 2, 14), (5, 8, 15.8), navy)
    m.box("lights", (-3, 5, 13.8), (3, 6.4, 14), flat(glow))
    m.bake()
    return m


if __name__ == "__main__":
    out = Path(sys.argv[1]) if len(sys.argv) > 1 else None
    if out:
        out.mkdir(parents=True, exist_ok=True)
    for name, model in (("sea_buoy", buoy(ORANGE, (255, 196, 70), False)), ("gate_buoy", buoy(GREEN, LIME, True))):
        model.write_block(name, ("lamp",))
        save(f"blockstates/{name}.json", {"variants": {"": {"model": f"mantahcorp:block/{name}"}}})
        save(f"models/item/{name}.json", {"parent": f"mantahcorp:block/{name}"})
        if out:
            model.preview(out / f"{name}.png", yaw=35, pitch=20, size=(500, 500), scale=20, center=(0, 3, 0))
    robot = drone()
    robot.write(drone_clips())
    robot.icon("water_drone", {"eyes": CYAN}, scale=20, center=(0, 5.4, 1), light=1.25)
    save("models/item/water_drone.json", {"parent": "minecraft:item/generated", "textures": {"layer0": "mantahcorp:item/water_drone"}})
    if out:
        for name, yaw, pitch in (("front", 20, 12), ("back", 215, 25)):
            robot.preview(out / f"water_drone_{name}.png", yaw=yaw, pitch=pitch, size=(700, 420), scale=21, center=(0, 5.5, 0), tint={"eyes": CYAN, "emitters": CYAN})
    turns = {"north": 0, "east": 90, "south": 180, "west": 270}
    for charging in (False, True):
        station = dock(charging)
        station.write_block("water_drone_station" + ("_charging" if charging else ""), {"lights"})
    if out:
        station.preview(out / "dock.png", yaw=35, pitch=28, size=(600, 420), scale=16, center=(0, 4, 0))
    save("blockstates/water_drone_station.json", {"variants": {f"charging={str(c).lower()},facing={f}": {"model": "mantahcorp:block/water_drone_station" + ("_charging" if c else ""), **({"y": y} if y else {})}
                                                               for c in (False, True) for f, y in turns.items()}})
    save("models/item/water_drone_station.json", {"parent": "mantahcorp:block/water_drone_station"})
