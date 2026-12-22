"""Draws MantahCorp's original textures. Run after changing it: python3 tools/make_textures.py"""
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


if __name__ == "__main__":
    command_tablet()
