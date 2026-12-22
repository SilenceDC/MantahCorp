"""Draws MantahCorp's original textures. Run after changing it: python3 tools/make_textures.py"""
import math
import random
from pathlib import Path

from PIL import Image, ImageDraw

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
    """The pulse: a soft core and a ring of lightning, on black because they are drawn as light."""
    size, out = 64, OUT / "entity"
    out.mkdir(parents=True, exist_ok=True)
    core = Image.new("RGBA", (size, size))
    for y in range(size):
        for x in range(size):
            r = min(1, math.hypot(x - 31.5, y - 31.5) / 31.5)
            glow, heart = (1 - r) ** 1.6, max(0, 1 - r / .38) ** .7
            core.putpixel((x, y), tuple(round(min(1, c * glow + heart) * 255) for c in (.12, .5, 1)) + (255,))
    core.save(out / "emp_core.png")

    rng, arcs = random.Random(7), Image.new("RGBA", (size, size), "#000000")
    d = ImageDraw.Draw(arcs)
    for i in range(7):
        angle, r, points = i / 7 * math.tau, 7, []
        while r < 30:
            points.append((31.5 + r * math.cos(angle), 31.5 + r * math.sin(angle)))
            r += rng.uniform(3, 6)
            angle += rng.uniform(-.38, .38)
        d.line(points, fill="#1c63c8", width=3)
        d.line(points, fill="#c9ecff", width=1)
        if len(points) > 3:
            x, y = points[2]
            d.line([(x, y), (x + rng.uniform(-8, 8), y + rng.uniform(-8, 8))], fill="#5fb4ff", width=1)
    arcs.save(out / "emp_arcs.png")

    icon = Image.new("RGBA", (18, 18))
    ImageDraw.Draw(icon).polygon([(10, 1), (4, 10), (8, 10), (6, 17), (14, 7), (10, 7), (12, 1)], fill="#6fcbff", outline="#174a8c")
    (OUT / "mob_effect").mkdir(parents=True, exist_ok=True)
    icon.save(OUT / "mob_effect/electrified.png")


if __name__ == "__main__":
    command_tablet()
    patrol_planner()
    emp()
