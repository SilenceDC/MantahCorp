"""Draws MantahCorp's original textures. Run after changing it: python3 tools/make_textures.py"""
import math
import random
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter

OUT = Path(__file__).resolve().parent.parent / "src/main/resources/assets/mantahcorp/textures"


def command_tablet():
    image = Image.new("RGBA", (32, 32))
    d = ImageDraw.Draw(image)
    d.polygon([(8, 1), (23, 1), (26, 4), (26, 27), (23, 30), (8, 30), (5, 27), (5, 4)], fill="#171c23")
    d.polygon([(9, 2), (22, 2), (25, 5), (25, 26), (22, 29), (9, 29), (6, 26), (6, 5)], fill="#5d6a75")
    d.line([(9, 2), (22, 2)], fill="#a9b5be")
    d.line([(6, 5), (6, 26)], fill="#8b98a3")
    d.rectangle((8, 5, 23, 26), fill="#123a86")
    for x in (12, 16, 20):
        d.line([(x, 6), (x, 25)], fill="#1a4a9e")
    for y in (10, 15, 20):
        d.line([(9, y), (22, y)], fill="#1a4a9e")
    d.rectangle((8, 5, 23, 26), outline="#6fe3fb")
    d.line([(10, 8), (15, 8)], fill="#dff8ff")
    d.polygon([(10, 12), (14, 11), (18, 13), (20, 17), (16, 19), (11, 17)], outline="#4fb8e8", fill="#1f5fb8")
    d.point([(13, 14)], fill="#6cf0a0")
    d.point([(17, 16)], fill="#ff7a70")
    d.line([(10, 22), (18, 22)], fill="#6cf0a0")
    d.line([(10, 24), (15, 24)], fill="#ffc857")
    d.point([(15, 28), (16, 28)], fill="#cfd8de")
    path = OUT / "item/command_tablet.png"
    path.parent.mkdir(parents=True, exist_ok=True)
    image.save(path)


def patrol_planner():
    image = Image.new("RGBA", (32, 32))
    d = ImageDraw.Draw(image)
    d.line([(5, 27), (17, 15)], fill="#15191f", width=7)
    d.line([(5, 27), (17, 15)], fill="#6b7883", width=4)
    d.line([(5, 25), (15, 15)], fill="#a9b5be")
    d.line([(7, 27), (9, 25)], fill="#ffc857", width=2)
    d.polygon([(14, 12), (20, 18), (17, 21), (11, 15)], fill="#e2d4ba", outline="#15191f")
    d.ellipse((15, 3, 28, 16), fill="#15191f")
    d.ellipse((16, 4, 27, 15), fill="#123a86")
    d.ellipse((18, 6, 25, 13), outline="#6fe3fb")
    d.rectangle((21, 9, 22, 10), fill="#dff8ff")
    d.point([(18, 5), (19, 5)], fill="#dff8ff")
    image.save(OUT / "item/patrol_planner.png")


def emp():
    """The pulse: a soft core and a jagged bolt, on black because they are drawn as light."""
    size, out = 64, OUT / "entity"
    out.mkdir(parents=True, exist_ok=True)
    core = Image.new("RGBA", (size, size))
    for y in range(size):
        for x in range(size):
            r = min(1, math.hypot(x - 31.5, y - 31.5) / 31.5)
            glow, heart = (1 - r) ** 1.6, max(0, 1 - r / .38) ** .7
            core.putpixel((x, y), tuple(round(min(1, c * glow + heart) * 255) for c in (.10, .62, .95)) + (255,))
    core.save(out / "emp_core.png")

    # A jagged tongue of electricity, pointing right. Four versions are flipped through in flight.
    bolt = Image.new("RGB", (64, 32 * 4))
    for frame in range(4):
        tile = Image.new("RGB", (64, 32))
        for width, color in ((9, "#062f4c"), (6, "#0f77a8"), (3, "#4fdcf5"), (1, "#f2ffff")):
            state = random.Random(100 + frame)
            d = ImageDraw.Draw(tile)
            spine = [(x, 16 + state.uniform(-1, 1) * (1.5 + 5 * math.sin(math.pi * min(1, x / 62)))) for x in range(2, 63, 6)]
            d.line(spine, fill=color, width=width, joint="curve")
            for _ in range(4):
                x, y = spine[state.randrange(3, len(spine) - 1)]
                tip = (x - state.uniform(8, 18), y + state.choice((-1, 1)) * state.uniform(6, 12))
                middle = ((x + tip[0]) / 2 + state.uniform(-2, 2), (y + tip[1]) / 2 + state.uniform(-3, 3))
                d.line([(x, y), middle, tip], fill=color, width=max(1, width - 2))
        bolt.paste(tile.filter(ImageFilter.GaussianBlur(.6)), (0, 32 * frame))
    bolt.convert("RGBA").save(out / "emp_bolt.png")

    (OUT / "particle").mkdir(parents=True, exist_ok=True)
    for frame in range(4):
        spark, state = Image.new("RGBA", (16, 16)), random.Random(40 + frame)
        d = ImageDraw.Draw(spark)
        spine = [(x, 8 + state.uniform(-4.5, 4.5)) for x in range(0, 17, 4)]
        fork = [spine[2], (spine[2][0] + state.uniform(2, 5), spine[2][1] + state.choice((-1, 1)) * state.uniform(4, 7))]
        for width, color in ((3, "#1f9ad6a0"), (1, "#e4fdff")):
            d.line(spine, fill=color, width=width)
            d.line(fork, fill=color, width=width)
        spark.save(OUT / f"particle/arc_{frame}.png")

    icon = Image.new("RGBA", (18, 18))
    ImageDraw.Draw(icon).polygon([(10, 1), (4, 10), (8, 10), (6, 17), (14, 7), (10, 7), (12, 1)], fill="#6fcbff", outline="#174a8c")
    (OUT / "mob_effect").mkdir(parents=True, exist_ok=True)
    icon.save(OUT / "mob_effect/electrified.png")


def control():
    image = Image.new("RGBA", (32, 32))
    d = ImageDraw.Draw(image)
    for i in range(4):
        for x0, x1 in ((3, 8), (23, 28)):
            d.rectangle((x0, 8 + i * 5, x1, 9 + i * 5), fill="#c9a24a")
        d.point([(3, 8 + i * 5), (28, 8 + i * 5)], fill="#8a6a26")
    d.rectangle((7, 5, 24, 26), fill="#15191f")
    d.rectangle((8, 6, 23, 25), fill="#2b323c")
    d.line([(8, 6), (23, 6)], fill="#4c5765")
    d.rectangle((11, 10, 20, 20), fill="#0c2350", outline="#1f5fb8")
    d.polygon([(16, 11), (13, 15), (15, 15), (14, 19), (18, 14), (16, 14), (17, 11)], fill="#6fe3fb")
    d.rectangle((11, 23, 13, 23), fill="#6cf0a0")
    image.save(OUT / "item/control_chip.png")

    image = Image.new("RGBA", (32, 32))
    d = ImageDraw.Draw(image)
    d.line([(23, 1), (23, 8)], fill="#15191f", width=3)
    d.line([(23, 2), (23, 8)], fill="#8d99a3")
    d.rectangle((21, 0, 25, 2), fill="#ff7a70", outline="#15191f")
    d.polygon([(8, 7), (25, 7), (27, 10), (25, 30), (9, 30), (6, 10)], fill="#15191f")
    d.polygon([(9, 8), (24, 8), (26, 11), (24, 29), (10, 29), (7, 11)], fill="#3a434e")
    d.line([(9, 8), (24, 8)], fill="#6b7883")
    d.rectangle((10, 11, 23, 18), fill="#0c2350", outline="#6fe3fb")
    d.ellipse((13, 12, 20, 17), outline="#4fe3ff")
    d.point([(16, 14), (17, 15)], fill="#ffffff")
    for x, y, c in ((11, 21, "#e2d4ba"), (16, 21, "#e2d4ba"), (21, 21, "#e2d4ba"), (11, 25, "#6cf0a0"), (16, 25, "#ffc857"), (21, 25, "#ff5a50")):
        d.rectangle((x, y, x + 2, y + 1), fill=c)
    image.save(OUT / "item/control_remote.png")


def tracking():
    image = Image.new("RGBA", (32, 32))
    d = ImageDraw.Draw(image)
    # A capsule with a ring of light, and the waves it sends.
    d.line([(7, 25), (17, 15)], fill="#15191f", width=11)
    d.ellipse((2, 20, 12, 30), fill="#15191f")
    d.ellipse((12, 10, 22, 20), fill="#15191f")
    d.line([(7, 25), (17, 15)], fill="#d5dbe0", width=8)
    d.ellipse((3, 21, 11, 29), fill="#d5dbe0")
    d.ellipse((13, 11, 21, 19), fill="#6fe3fb")
    d.line([(9, 17), (16, 24)], fill="#1f5fb8", width=3)
    d.line([(5, 24), (12, 17)], fill="#ffffff")
    d.arc((9, 7, 25, 23), 285, 345, fill="#6fe3fb", width=2)
    d.arc((5, 3, 29, 27), 285, 345, fill="#4fb8e8", width=2)
    image.save(OUT / "item/tracking_implant.png")

    # A strap in a ring, a box with a lamp, and two sparks.
    image = Image.new("RGBA", (32, 32))
    d = ImageDraw.Draw(image)
    d.ellipse((3, 3, 28, 25), outline="#15191f", width=6)
    d.ellipse((4, 4, 27, 24), outline="#5a4030", width=4)
    d.ellipse((5, 5, 26, 23), outline="#7d5b43", width=1)
    d.rectangle((9, 18, 22, 29), fill="#15191f")
    d.rectangle((10, 19, 21, 28), fill="#d9a21e")
    d.rectangle((10, 19, 21, 20), fill="#ffd257")
    d.rectangle((12, 22, 15, 25), fill="#0f141a")
    d.rectangle((13, 23, 14, 24), fill="#ff4a55")
    d.rectangle((17, 22, 19, 26), fill="#8a6410")
    for x in (6, 25):
        d.line([(x, 21), (x - 2, 24), (x + 1, 24), (x - 1, 28)], fill="#8ff4ff")
    image.save(OUT / "item/shock_collar.png")

    image = Image.new("RGBA", (32, 32))
    d = ImageDraw.Draw(image)
    # Two posts with a beam between them, on a handle.
    d.line([(16, 18), (16, 30)], fill="#15191f", width=7)
    d.line([(16, 18), (16, 29)], fill="#6b7883", width=4)
    d.line([(15, 18), (15, 29)], fill="#a9b5be")
    d.rectangle((4, 15, 27, 20), fill="#15191f")
    d.rectangle((5, 16, 26, 19), fill="#3a434e")
    d.rectangle((14, 17, 17, 18), fill="#6cf0a0")
    for x in (4, 23):
        d.rectangle((x, 4, x + 4, 16), fill="#15191f")
        d.rectangle((x + 1, 5, x + 3, 15), fill="#d99a26")
        d.rectangle((x + 1, 8, x + 3, 9), fill="#15191f")
        d.rectangle((x + 1, 12, x + 3, 13), fill="#15191f")
        d.rectangle((x + 1, 2, x + 3, 5), fill="#ffc857")
    d.line([(9, 6), (22, 6)], fill="#ffc857")
    d.line([(9, 10), (22, 10)], fill="#ffe08a")
    image.save(OUT / "item/boundary_tool.png")


def drone():
    """The energy barrier, and puffs of gas."""
    w, h, art = 64, 128, Image.new("RGBA", (64, 128))
    for y in range(h):
        for x in range(w):
            light = .10 + .05 * math.sin(2 * math.pi * (x / w * 2 + y / h * 5))
            for bar in (3, 33, 64, 95, 124):
                # Each bar ripples, and repeats exactly at the edge of the picture.
                middle = bar + 1.6 * math.sin(2 * math.pi * (2 * x / w) + bar)
                gap = abs(y - middle)
                light += 1.1 * math.exp(-(gap / 1.3) ** 2) + .38 * math.exp(-gap / 5)
            light *= 1 - .10 * (x % 16 == 0)
            hot = max(0, min(1, light - .55))
            art.putpixel((x, y), tuple(round(255 * (c + (1 - c) * hot * .7)) for c in (1.0, .42, .04)) + (round(255 * min(1, light)),))
    art.save(OUT / "entity/barrier.png")

    # The wall between two buoys: a net of light that ripples, and repeats at every edge.
    size, art = 128, Image.new("RGBA", (128, 128))
    for y in range(size):
        for x in range(size):
            u, v = 2 * math.pi * x / size, 2 * math.pi * y / size
            light = .16
            for a, b in ((4, 4), (4, -4)):
                wave = math.sin((a * u + b * v) / 2 + .35 * math.sin(2 * v) + .35 * math.sin(2 * u))
                light += .55 * math.exp(-(abs(wave) / .13) ** 2) + .16 * math.exp(-abs(wave) / .3)
            light = min(1, light)
            hot = max(0, light - .6) / .4
            art.putpixel((x, y), tuple(round(255 * (c + (1 - c) * hot * .6)) for c in (.12, .72, 1.0)) + (round(225 * light),))
    art.save(OUT / "entity/sea_barrier.png")

    for frame in range(3):
        state, puff = random.Random(70 + frame), Image.new("L", (32, 32))
        d = ImageDraw.Draw(puff)
        for _ in range(9):
            x, y, r = state.uniform(9, 23), state.uniform(9, 23), state.uniform(4, 8)
            d.ellipse((x - r, y - r, x + r, y + r), fill=state.randrange(150, 230))
        puff = puff.filter(ImageFilter.GaussianBlur(2.2))
        cloud = Image.new("RGBA", (32, 32), "#ffffff")
        cloud.putalpha(puff)
        cloud.save(OUT / f"particle/gas_{frame}.png")


def grain(w, h, color, noise=5, seed=1):
    state, art = random.Random(seed), Image.new("RGB", (w, h))
    for y in range(h):
        for x in range(w):
            shift = state.gauss(0, noise)
            art.putpixel((x, y), tuple(max(0, min(255, round(c + shift))) for c in color))
    return art


def bevel(d, box, light, dark):
    x0, y0, x1, y1 = box
    d.line([(x0, y1), (x0, y0), (x1, y0)], fill=light)
    d.line([(x1, y0), (x1, y1), (x0, y1)], fill=dark)


def padlock(d, x, y, size, color, closed):
    w, line = size, max(2, size // 6)
    lift = 0 if closed else size // 4
    d.arc((x + w * .18, y - lift, x + w * .82, y + w * .7 - lift), 180, 360, fill=color, width=line)
    d.line([(x + w * .18 + line / 2, y + w * .33 - lift), (x + w * .18 + line / 2, y + w * .55)], fill=color, width=line)
    if closed:
        d.line([(x + w * .82 - line / 2, y + w * .33), (x + w * .82 - line / 2, y + w * .55)], fill=color, width=line)
    d.rounded_rectangle((x, y + w * .5, x + w, y + w * 1.15), radius=2, fill=color)


def domes():
    """Glass that is hardly there, the ribs, the wall screen, blown dust and the planner."""
    glass = Image.new("RGBA", (16, 16), (190, 226, 240, 16))
    d = ImageDraw.Draw(glass)
    d.line([(3, 6), (6, 3)], fill=(235, 248, 255, 44))
    d.line([(9, 12), (12, 9)], fill=(235, 248, 255, 30))
    glass.save(OUT / "block/dome_glass.png")

    # Steel ropes with a clamp wherever two of them cross.
    net = Image.new("RGBA", (16, 16))
    d = ImageDraw.Draw(net)
    for i in (3, 11):
        d.line([(0, i), (15, i)], fill="#79848d")
        d.line([(i, 0), (i, 15)], fill="#8e99a2")
    for x in (3, 11):
        for y in (3, 11):
            d.point([(x, y)], fill="#c3ccd2")
            d.point([(x + 1, y), (x, y + 1)], fill="#4c555d")
    net.save(OUT / "block/aviary_net.png")

    frame = grain(32, 32, (150, 158, 165), 3, 21)
    d = ImageDraw.Draw(frame)
    bevel(d, (0, 0, 31, 31), (196, 203, 208), (96, 103, 110))
    d.rectangle((5, 5, 26, 26), outline=(118, 126, 133))
    d.rectangle((6, 6, 25, 25), outline=(178, 185, 190))
    for x, y in ((3, 3), (28, 3), (3, 28), (28, 28)):
        d.point([(x, y)], fill=(74, 80, 87))
    frame.convert("RGBA").save(OUT / "block/dome_frame.png")

    screen = Image.new("RGB", (64, 64), "#1a4fb0")
    for y in range(4, 60):
        t = (y - 4) / 56
        ImageDraw.Draw(screen).line([(5, y), (9, y)], fill=tuple(round(a + (b - a) * t) for a, b in zip((255, 59, 78), (47, 123, 255))))
    d = ImageDraw.Draw(screen)
    d.rectangle((3, 3, 10, 60), outline="#7debff")
    for i, (sky, land) in enumerate((("#5fb0f5", "#4e8a4c"), ("#9ccfe0", "#2f5f3a"), ("#f0c48a", "#b26a44"), ("#bfe0f8", "#f2f8fc"))):
        y = 3 + i * 15
        d.rectangle((15, y, 45, y + 12), fill=sky, outline="#7debff")
        d.polygon([(16, y + 11), (16, y + 9), (24, y + 6), (31, y + 9), (38, y + 5), (44, y + 8), (44, y + 11)], fill=land)
    for i in range(7):
        d.rectangle((50, 5 + i * 8, 60, 8 + i * 8), fill="#0c2350", outline="#2f6fd6")
        d.rectangle((50, 5 + i * 8, 52 + (i * 5) % 8, 8 + i * 8), fill="#7debff")
    screen.convert("RGBA").save(OUT / "block/screen_climate.png")

    dust, state = Image.new("L", (64, 16)), random.Random(31)
    d = ImageDraw.Draw(dust)
    for _ in range(26):
        x, y, length = state.uniform(4, 50), state.uniform(3, 13), state.uniform(3, 12)
        d.line([(x, y), (x + length, y + state.uniform(-.6, .6))], fill=state.randrange(110, 255), width=1)
    dust = dust.filter(ImageFilter.GaussianBlur(.7)).point(lambda v: min(255, int(v * 1.7)))
    picture = Image.new("RGBA", (64, 16), "#ffffff")
    picture.putalpha(dust)
    (OUT / "environment").mkdir(parents=True, exist_ok=True)
    picture.save(OUT / "environment/dust.png")

    image = Image.new("RGBA", (32, 32))
    d = ImageDraw.Draw(image)
    d.pieslice((3, 1, 28, 26), 180, 360, fill="#1f5fb8", outline="#7debff")
    d.arc((9, 1, 22, 26), 180, 360, fill="#4fb8e8")
    d.line([(16, 2), (16, 13)], fill="#4fb8e8")
    d.line([(6, 8), (25, 8)], fill="#4fb8e8")
    d.rectangle((2, 13, 29, 19), fill="#15191f")
    d.rectangle((3, 14, 28, 18), fill="#6b7883")
    d.line([(3, 14), (28, 14)], fill="#a9b5be")
    d.rectangle((6, 16, 9, 17), fill="#ffc857")
    d.rectangle((22, 16, 25, 17), fill="#6cf0a0")
    d.rectangle((13, 20, 18, 30), fill="#15191f")
    d.rectangle((14, 20, 17, 29), fill="#3a434e")
    d.line([(14, 20), (14, 29)], fill="#6b7883")
    image.save(OUT / "item/dome_planner.png")


def infrastructure():
    """Doors, elevators and building blocks. Doors tile once per block, 64 pixels wide."""
    white, grey, dark, amber = (206, 211, 214), (118, 126, 133), (44, 48, 54), (226, 172, 44)
    entity, block, item = OUT / "entity", OUT / "block", OUT / "item"

    plate = grain(64, 64, white, 3, 1)
    d = ImageDraw.Draw(plate)
    d.line([(0, 31), (63, 31)], fill=(176, 182, 186))
    d.line([(0, 32), (63, 32)], fill=(222, 226, 228))
    for x, y in ((8, 8), (56, 8), (8, 40), (56, 40)):
        d.ellipse((x - 2, y - 2, x + 2, y + 2), fill=(160, 166, 171), outline=(134, 141, 147))
    plate.convert("RGBA").save(entity / "door_plate.png")
    recess = grain(64, 64, dark, 3, 2)
    d = ImageDraw.Draw(recess)
    for y in range(0, 64, 8):
        d.line([(0, y), (63, y)], fill=(30, 33, 38))
        d.line([(0, y + 1), (63, y + 1)], fill=(62, 67, 74))
    recess.convert("RGBA").save(entity / "door_dark.png")
    grain(64, 64, (104, 111, 119), 6, 3).convert("RGBA").save(entity / "door_steel.png")
    stripes = Image.new("RGB", (64, 64))
    for y in range(64):
        for x in range(64):
            stripes.putpixel((x, y), amber if (x + y) // 8 % 2 else (34, 35, 38))
    stripes.convert("RGBA").save(entity / "door_stripes.png")
    Image.new("RGBA", (16, 16), "#ffffff").save(entity / "door_lamp.png")

    def save(image, name):
        image.convert("RGBA").save(block / f"{name}.png")

    wall = grain(32, 32, white, 2, 4)
    bevel(ImageDraw.Draw(wall), (0, 0, 31, 31), (224, 228, 230), (170, 176, 181))
    save(wall, "wall_panel")
    band = wall.copy()
    d = ImageDraw.Draw(band)
    d.rectangle((0, 9, 31, 22), fill=(138, 147, 153))
    d.line([(0, 9), (31, 9)], fill=(108, 116, 122))
    d.line([(0, 22), (31, 22)], fill=(164, 172, 178))
    save(band, "banded_wall_panel")
    vent = wall.copy()
    d = ImageDraw.Draw(vent)
    d.rectangle((4, 4, 27, 27), fill=(92, 99, 106), outline=(66, 71, 77))
    for y in range(7, 26, 4):
        d.line([(6, y), (25, y)], fill=(40, 43, 48), width=2)
        d.line([(6, y + 2), (25, y + 2)], fill=(134, 142, 149))
    save(vent, "wall_vent")
    floor = grain(32, 32, (112, 122, 132), 3, 5)
    bevel(ImageDraw.Draw(floor), (0, 0, 31, 31), (124, 134, 144), (96, 105, 114))
    save(floor, "facility_floor")
    hazard = floor.copy()
    for y in range(32):
        for x in range(32):
            if min(x, y, 31 - x, 31 - y) in (2, 3, 4, 5):
                hazard.putpixel((x, y), amber if (x + y) // 4 % 2 else (38, 40, 44))
    save(hazard, "hazard_floor")
    lamp = grain(32, 32, (72, 78, 86), 2, 6)
    d = ImageDraw.Draw(lamp)
    for x0 in (2, 17):
        for y0 in (2, 12, 22):
            d.rectangle((x0, y0, x0 + 12, y0 + 7), fill=(250, 253, 255), outline=(206, 222, 232))
    save(lamp, "ceiling_light")
    shell = grain(32, 32, (70, 76, 84), 3, 7)
    bevel(ImageDraw.Draw(shell), (0, 0, 31, 31), (92, 99, 108), (50, 54, 60))
    save(shell, "facility_dark")

    deck = grain(32, 32, (92, 100, 108), 3, 8)
    d = ImageDraw.Draw(deck)
    for y in range(2, 32, 8):
        for x in range(2, 32, 8):
            turn = (x // 8 + y // 8) % 2
            d.line([(x, y + 4 * turn), (x + 4, y + 4 - 4 * turn)], fill=(134, 143, 151), width=2)
    bevel(d, (0, 0, 31, 31), (124, 132, 140), (62, 68, 74))
    save(deck, "elevator_platform")
    side = shell.copy()
    ImageDraw.Draw(side).rectangle((0, 3, 31, 8), fill=amber)
    for x in range(0, 32, 8):
        ImageDraw.Draw(side).polygon([(x, 3), (x + 4, 3), (x + 1, 8), (x - 3, 8)], fill=(34, 35, 38))
    save(side, "elevator_platform_side")
    marker = floor.copy()
    d = ImageDraw.Draw(marker)
    d.rounded_rectangle((3, 3, 28, 28), radius=4, outline=(79, 227, 255), width=2)
    d.polygon([(16, 7), (22, 14), (10, 14)], fill=(150, 240, 255))
    d.polygon([(16, 25), (22, 18), (10, 18)], fill=(150, 240, 255))
    save(marker, "floor_marker")

    front = plate.resize((32, 32), Image.BOX)
    d = ImageDraw.Draw(front)
    d.rectangle((4, 4, 27, 27), fill=(60, 65, 72))
    d.line([(4, 4), (27, 27)], fill=white, width=5)
    d.line([(27, 4), (4, 27)], fill=white, width=5)
    d.ellipse((10, 10, 21, 21), fill=grey, outline=(66, 71, 77))
    save(front, "door_block")
    gate = plate.resize((32, 32), Image.BOX)
    d = ImageDraw.Draw(gate)
    for x in (2, 13, 24):
        d.rectangle((x, 0, x + 5, 31), fill=(156, 163, 168))
        d.line([(x, 0), (x, 31)], fill=(224, 228, 230))
    for y in range(26, 32):
        for x in range(32):
            gate.putpixel((x, y), amber if (x + y) // 4 % 2 else (34, 35, 38))
    save(gate, "gate_block")

    for name, back, line, sign in (("blank", "#10151d", "#1c2531", None), ("shut", "#1a4fb0", "#2f6fd6", "#dff3ff"), ("locked", "#8e1f28", "#b5323c", "#ffe3e0"),
                                   ("open", "#1f9a3c", "#36bd57", "#f2fff4"), ("elevator", "#1a4fb0", "#2f6fd6", "#dff3ff")):
        screen = Image.new("RGB", (42, 62), back)
        d = ImageDraw.Draw(screen)
        for x in range(6, 42, 7):
            d.line([(x, 0), (x, 61)], fill=line)
        for y in range(6, 62, 7):
            d.line([(0, y), (41, y)], fill=line)
        d.polygon([(4, 1), (37, 1), (40, 4), (40, 57), (37, 60), (4, 60), (1, 57), (1, 4)], outline=sign or "#33404f")
        if name == "elevator":
            d.polygon([(21, 11), (32, 26), (10, 26)], fill=sign)
            d.polygon([(21, 51), (32, 36), (10, 36)], fill=sign)
        elif sign:
            padlock(d, 11, 18, 20, sign, name != "open")
        square = Image.new("RGB", (64, 64))
        square.paste(screen.resize((64, 64), Image.LANCZOS))
        save(square, f"screen_{name}")

    for lit in (False, True):
        ending = "_lit" if lit else ""
        lens = grain(16, 16, (255, 70, 52) if lit else (120, 34, 32), 6, 9)
        bevel(ImageDraw.Draw(lens), (0, 0, 15, 15), (255, 170, 150) if lit else (160, 62, 58), (190, 34, 26) if lit else (82, 22, 22))
        if lit:
            strip = Image.new("RGB", (16, 32))
            strip.paste(lens, (0, 0))
            strip.paste(lens.point(lambda v: v * .45), (0, 16))
            strip.convert("RGBA").save(block / "alarm_lamp_lit.png")
            (block / "alarm_lamp_lit.png.mcmeta").write_text('{"animation": {"frametime": 8, "interpolate": true}}\n')
        else:
            save(lens, "alarm_lamp")
        button = grain(32, 32, (238, 62, 46) if lit else (190, 40, 36), 4, 10)
        d = ImageDraw.Draw(button)
        bevel(d, (0, 0, 31, 31), (255, 130, 110), (120, 20, 20))
        d.rectangle((14, 6, 17, 18), fill="#ffffff")
        d.rectangle((14, 22, 17, 25), fill="#ffffff")
        save(button, "button" + ending)
    surround = Image.new("RGB", (32, 40), amber)
    for y in range(40):
        for x in range(32):
            if min(x, y, 31 - x, 39 - y) < 5 and (x + y) // 4 % 2:
                surround.putpixel((x, y), (34, 35, 38))
    save(surround.resize((32, 32), Image.NEAREST), "button_plate")

    for name, stripe, dots in (("none", "#8d99a3", 0), ("staff", "#3fb3e6", 1), ("security", "#ffb020", 2), ("admin", "#ff5a50", 3)):
        card = Image.new("RGBA", (32, 32))
        d = ImageDraw.Draw(card)
        d.rounded_rectangle((6, 2, 25, 29), radius=2, fill="#15191f")
        d.rounded_rectangle((7, 3, 24, 28), radius=1, fill="#e7ebee")
        d.rectangle((7, 6, 24, 11), fill=stripe)
        d.rectangle((13, 4, 18, 4), fill="#15191f")
        d.rectangle((9, 14, 14, 20), fill="#b9c2c9")
        d.rectangle((17, 14, 22, 15), fill="#8d99a3")
        d.rectangle((17, 17, 21, 18), fill="#8d99a3")
        for i in range(dots):
            d.rectangle((9 + i * 5, 23, 12 + i * 5, 25), fill=stripe)
        card.save(item / f"keycard_{name}.png")
    tool = Image.new("RGBA", (32, 32))
    d = ImageDraw.Draw(tool)
    d.line([(5, 27), (18, 14)], fill="#15191f", width=8)
    d.line([(5, 27), (18, 14)], fill="#d99a26", width=5)
    d.line([(8, 24), (12, 20)], fill="#15191f", width=5)
    d.polygon([(15, 9), (23, 17), (20, 20), (12, 12)], fill="#5d6a75", outline="#15191f")
    d.line([(20, 12), (28, 4)], fill="#15191f", width=4)
    d.line([(20, 12), (28, 4)], fill="#a9b5be", width=2)
    d.ellipse((25, 1, 31, 7), fill="#ffb020", outline="#15191f")
    tool.save(item / "builder_tool.png")


def medical():
    """Everything in a treatment bay that is not a model of its own, and what a vet carries."""
    white, steel, dark, teal = (222, 228, 231), (150, 158, 166), (44, 49, 56), (44, 132, 152)
    amber, block, item = (226, 172, 44), OUT / "block", OUT / "item"

    def save(image, name):
        image.convert("RGBA").save(block / f"{name}.png")

    floor = grain(32, 32, (192, 202, 207), 3, 41)
    d = ImageDraw.Draw(floor)
    bevel(d, (0, 0, 31, 31), (202, 211, 215), (138, 148, 154))
    d.rectangle((4, 4, 27, 27), outline=(186, 196, 201))
    for x, y in ((15, 13), (13, 15), (15, 15), (17, 15), (15, 17)):
        d.rectangle((x, y, x + 1, y + 1), fill=(112, 160, 172))
    for x, y in ((3, 3), (28, 3), (3, 28), (28, 28)):
        d.point([(x, y)], fill=(120, 130, 136))
    save(floor, "medical_floor")

    body = grain(32, 32, white, 3, 42)
    bevel(ImageDraw.Draw(body), (0, 0, 31, 31), (246, 249, 250), (164, 172, 177))
    save(body, "medical_shell")
    front = body.resize((64, 64), Image.NEAREST)
    d = ImageDraw.Draw(front)
    for x in (5, 33):
        d.rectangle((x, 6, x + 25, 57), fill=(58, 84, 98), outline=(122, 131, 138))
        for y in (18, 31, 44):
            d.line([(x + 1, y + 1), (x + 24, y + 1)], fill=(196, 206, 211), width=2)
        for i, (color, tall) in enumerate(((teal, 8), ((214, 92, 74), 6), ((232, 238, 240), 9), ((88, 176, 128), 7))):
            for row, y in enumerate((18, 31, 44, 57)):
                left = x + 2 + (i * 6 + row * 5) % 22
                d.rectangle((left, y - tall + (i + row) % 3, left + 3, y - 1), fill=color)
        d.line([(x + 3, 8), (x + 12, 24)], fill=(128, 156, 170), width=1)
    d.rectangle((29, 26, 30, 38), fill=dark)
    d.rectangle((33, 26, 34, 38), fill=dark)
    save(front, "medical_cabinet")

    for name, color, light in (("red", (168, 52, 46), (206, 84, 74)), ("blue", (44, 92, 158), (82, 134, 202))):
        crate = grain(32, 32, color, 4, 43)
        d = ImageDraw.Draw(crate)
        for x in range(6, 27, 5):
            d.line([(x, 5), (x, 26)], fill=light)
            d.line([(x + 1, 5), (x + 1, 26)], fill=tuple(int(c * .7) for c in color))
        d.rectangle((0, 0, 31, 31), outline=dark, width=2)
        for x, y in ((0, 0), (26, 0), (0, 26), (26, 26)):
            d.rectangle((x, y, x + 5, y + 5), fill=dark)
            d.point([(x + 2, y + 2)], fill=steel)
        d.rectangle((9, 12, 22, 19), fill=white, outline=dark)
        d.line([(11, 15), (18, 15)], fill=dark)
        d.line([(11, 17), (15, 17)], fill=dark)
        save(crate, f"supply_crate_{name}")

    grate = grain(32, 32, (106, 114, 122), 3, 44)
    d = ImageDraw.Draw(grate)
    for y in range(3, 30, 4):
        for x in range(2 + (y // 4 % 2) * 4, 30, 8):
            d.line([(x, y), (x + 4, y)], fill=(48, 53, 60), width=2)
    bevel(d, (0, 0, 31, 31), (142, 150, 158), (70, 76, 84))
    save(grate, "service_grate")
    edge = grate.copy()
    d = ImageDraw.Draw(edge)
    for x in range(32):
        for y in range(6):
            edge.putpixel((x, y), amber if (x + y) // 4 % 2 else (34, 35, 38))
    save(edge, "service_edge")
    rail = grain(16, 16, (226, 176, 52), 4, 45)
    bevel(ImageDraw.Draw(rail), (0, 0, 15, 15), (250, 214, 110), (158, 116, 28))
    save(rail, "service_rail")

    curtain = Image.new("RGBA", (32, 32))
    for x in range(32):
        fold = .5 + .5 * math.sin(2 * math.pi * x / 8)
        for y in range(32):
            curtain.putpixel((x, y), (round(176 + 50 * fold), round(214 + 34 * fold), round(222 + 30 * fold), round(104 + 46 * fold)))
    ImageDraw.Draw(curtain).rectangle((0, 0, 31, 1), fill=(150, 158, 166, 255))
    curtain.save(block / "medical_curtain.png")

    lamp = Image.new("RGB", (32, 32), "#dbe6ea")
    d = ImageDraw.Draw(lamp)
    for x, y in ((16, 16), (16, 6), (16, 26), (7, 11), (25, 11), (7, 21), (25, 21)):
        d.ellipse((x - 4, y - 4, x + 4, y + 4), fill="#ffffff", outline="#9fdcec")
    save(lamp, "surgical_light")

    for name, back, line, sign in (("empty", "#1a4fb0", "#2f6fd6", "#dff3ff"), ("occupied", "#a5581a", "#cf7a2f", "#fff0dc"), ("ready", "#1f9a3c", "#36bd57", "#f2fff4")):
        screen = Image.new("RGB", (64, 64), back)
        d = ImageDraw.Draw(screen)
        for i in range(8, 64, 8):
            d.line([(i, 0), (i, 63)], fill=line)
            d.line([(0, i), (63, i)], fill=line)
        d.rectangle((2, 2, 61, 61), outline=sign)
        # A pen seen from above: four walls, with somebody inside or a way out.
        d.rectangle((16, 16, 47, 47), outline=sign, width=3)
        if name == "occupied":
            d.ellipse((25, 25, 38, 38), fill=sign)
        elif name == "ready":
            d.rectangle((44, 26, 48, 37), fill=back)
            d.line([(26, 31), (54, 31)], fill=sign, width=3)
            d.polygon([(52, 25), (60, 31), (52, 38)], fill=sign)
        save(screen, f"screen_quarantine_{name}")
    save(Image.new("RGB", (16, 16), "#0b2146"), "screen_medical")

    vial = Image.new("RGBA", (32, 32))
    d = ImageDraw.Draw(vial)
    d.rounded_rectangle((9, 9, 22, 29), radius=3, fill="#d9f4f2", outline="#15191f")
    d.rectangle((10, 16, 21, 27), fill="#35b7a4")
    d.line([(11, 15), (20, 15)], fill="#8ff0dc")
    d.rectangle((12, 3, 19, 8), fill="#c9d3d9", outline="#15191f")
    d.rectangle((10, 19, 21, 24), fill="#f4f8f9")
    d.rectangle((15, 19, 16, 24), fill="#2b8f86")
    d.rectangle((13, 21, 18, 22), fill="#2b8f86")
    d.line([(11, 11), (11, 14)], fill="#ffffff")
    vial.save(item / "dinosaur_medicine.png")

    effect = Image.new("RGBA", (18, 18))
    d = ImageDraw.Draw(effect)
    d.ellipse((1, 1, 16, 16), fill="#1f7f73", outline="#a8f5df")
    d.rectangle((7, 4, 10, 13), fill="#e9fffa")
    d.rectangle((4, 7, 13, 10), fill="#e9fffa")
    effect.save(OUT / "mob_effect/mending.png")


def supplies():
    """Feed in sacks and crates, and spare parts."""
    item, dark = OUT / "item", "#15191f"
    for name, cloth, light, label in (("meat_feed", "#a8453a", "#cf6a58", "meat"), ("plant_feed", "#4f8a3f", "#78b45e", "plant"), ("fish_feed", "#3a74a8", "#62a0d2", "fish")):
        image = Image.new("RGBA", (32, 32))
        d = ImageDraw.Draw(image)
        d.polygon([(8, 7), (23, 7), (26, 13), (26, 27), (23, 30), (8, 30), (5, 27), (5, 13)], fill=cloth, outline=dark)
        d.polygon([(10, 2), (21, 2), (22, 7), (9, 7)], fill=light, outline=dark)
        d.line([(9, 7), (22, 7)], fill="#e8dcc0", width=2)
        d.line([(7, 13), (7, 26)], fill=light)
        d.rectangle((9, 13, 22, 25), fill="#efe6d2", outline=dark)
        if label == "meat":
            d.ellipse((11, 15, 18, 22), fill="#b03a34")
            d.line([(17, 21), (20, 23)], fill="#8a7a60", width=2)
        elif label == "plant":
            d.line([(15, 24), (15, 17)], fill="#3c6e2e")
            d.polygon([(15, 19), (11, 17), (12, 15), (15, 17)], fill="#5aa044")
            d.polygon([(16, 20), (20, 18), (19, 16), (16, 18)], fill="#5aa044")
        else:
            d.ellipse((11, 16, 18, 22), fill="#3f7fb5")
            d.polygon([(17, 19), (21, 16), (21, 22)], fill="#3f7fb5")
            d.point([(13, 18)], fill="#ffffff")
        image.save(item / f"{name}.png")

    image = Image.new("RGBA", (32, 32))
    d = ImageDraw.Draw(image)
    for i in range(8):
        a = math.pi * i / 4
        d.ellipse((11.5 + 8.5 * math.cos(a) - 2, 12.5 + 8.5 * math.sin(a) - 2, 11.5 + 8.5 * math.cos(a) + 2, 12.5 + 8.5 * math.sin(a) + 2), fill="#8d99a3", outline=dark)
    d.ellipse((3, 4, 20, 21), fill="#8d99a3", outline=dark)
    d.ellipse((6, 7, 17, 18), outline="#c9d3d9")
    d.ellipse((9, 10, 14, 15), fill=dark)
    d.rounded_rectangle((15, 17, 30, 29), radius=2, fill="#2b323c", outline=dark)
    d.rectangle((18, 20, 23, 25), fill="#0c2350", outline="#6fe3fb")
    for x in (25, 27):
        d.line([(x, 20), (x, 26)], fill="#c9a24a")
    image.save(item / "repair_parts.png")


def laboratory():
    """A kit for samples, and a tube of blood."""
    item, dark = OUT / "item", "#15191f"
    image = Image.new("RGBA", (32, 32))
    d = ImageDraw.Draw(image)
    d.rounded_rectangle((3, 9, 28, 28), radius=3, fill="#dcd6c8", outline=dark)
    d.rectangle((4, 20, 27, 22), fill="#a9a496")
    d.arc((11, 3, 20, 14), 180, 360, fill=dark, width=3)
    d.rectangle((13, 12, 18, 18), fill="#0c2350", outline="#6fe3fb")
    d.ellipse((14, 13, 17, 17), fill="#c8323c")
    for x in (6, 22):
        d.rectangle((x, 18, x + 3, 24), fill="#8d99a3", outline=dark)
    d.line([(5, 11), (26, 11)], fill="#f6f2e8")
    image.save(item / "sample_kit.png")

    image = Image.new("RGBA", (32, 32))
    d = ImageDraw.Draw(image)
    d.rounded_rectangle((11, 7, 20, 29), radius=4, fill="#cfe2ea", outline=dark)
    d.rounded_rectangle((12, 15, 19, 28), radius=3, fill="#a51f2a")
    d.rectangle((12, 15, 19, 16), fill="#d2434d")
    d.line([(13, 9), (13, 26)], fill="#ffffff")
    d.rounded_rectangle((9, 2, 22, 8), radius=1, fill="#7b4fb0", outline=dark)
    d.line([(11, 4), (20, 4)], fill="#a77ed6")
    d.rectangle((14, 18, 20, 24), fill="#f2efe6", outline=dark)
    d.line([(16, 20), (18, 20)], fill="#5a6470")
    d.line([(16, 22), (18, 22)], fill="#5a6470")
    image.save(item / "blood_sample.png")


if __name__ == "__main__":
    command_tablet()
    patrol_planner()
    emp()
    control()
    tracking()
    drone()
    infrastructure()
    domes()
    medical()
    supplies()
    laboratory()
