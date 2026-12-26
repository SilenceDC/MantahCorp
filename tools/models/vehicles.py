"""The cars and snow machines of Mantah Corp. All of them are designs of our own.

    python3 tools/models/vehicles.py            writes the models, textures and icons
    python3 tools/models/vehicles.py <folder>   also draws previews there

Bones the game knows: paint (takes the color of the vehicle), glass (see-through), head, tail and glow (lights),
prop_* (propellers), steer (the steering wheel), turn_*0 (wheels or skis that steer), wheel_* (roll), tread_low_* and tread_high_* (tracks).
"""
import math
import sys
from pathlib import Path

import numpy as np

import kit
from kit import Model, flat, metal, rubber
from motion import disc

kit.TEXELS = 3

BLACK = (30, 32, 36)
DARK = (46, 49, 55)
STEEL = (142, 149, 158)
CHROME = (206, 211, 218)
TEAL = (38, 142, 158)
TAN = (150, 116, 80)
CREAM = (214, 202, 180)
CHARCOAL = (58, 60, 66)
GLASS = (22, 30, 38)
WHITE = (255, 250, 236)
RED = (255, 66, 48)


def coat(color=(236, 236, 236), detail=None, seam=.80):
    """Smooth car paint: a soft sheen toward the top and thin seams."""
    def paint(face, w, h, rng):
        art = np.ones((h, w, 4)) * 255
        art[..., :3] = color
        if face not in ("up", "down") and h > 4:
            art[..., :3] *= np.interp(np.linspace(0, 1, h), (0, .18, .30, 1), (1.05, 1.08, 1.0, .88))[:, None, None]
        art[..., :3] *= 1 + np.array([[rng.gauss(0, .006) for _ in range(w)] for _ in range(h)])[..., None]
        if w > 6 and h > 6:
            art[[0, -1], :, :3] *= seam
            art[:, [0, -1], :3] *= seam
        if detail:
            detail(art, face, w, h)
        return np.clip(art, 0, 255).astype(np.uint8)
    return paint


def bars(color, gap, step=6, thick=3, upright=False):
    """A grille: bars in front of a dark opening."""
    def paint(face, w, h, rng):
        art = np.ones((h, w, 4)) * 255
        art[..., :3] = gap
        for i in range(1, w if upright else h, step):
            if upright:
                art[1:-1, i:i + thick, :3] = color
                art[1:-1, i:i + 1, :3] = np.minimum(255, np.array(color) * 1.25)
            else:
                art[i:i + thick, 1:-1, :3] = color
                art[i:i + 1, 1:-1, :3] = np.minimum(255, np.array(color) * 1.25)
        return art.astype(np.uint8)
    return paint


def pane(face, w, h, rng):
    art = np.ones((h, w, 4))
    art[..., :3] = GLASS
    art[..., 3] = 92
    yy, xx = np.mgrid[0:h, 0:w]
    art[((xx + yy) % 46) < 7] = (*(120, 142, 156), 70)
    return art.astype(np.uint8)


def dark_pane(face, w, h, rng):
    art = pane(face, w, h, rng)
    art[..., 3] = np.where(art[..., 0] > 60, 130, 175)
    return art


def lamp(color):
    def paint(face, w, h, rng):
        art = np.ones((h, w, 4)) * 255
        art[..., :3] = color
        if w > 5 and h > 5:
            art[[0, -1], :, :3] = art[:, [0, -1], :3] = np.array(color) * .72
        return art.astype(np.uint8)
    return paint


def chart(face, w, h, rng):
    """A small map with a road and a place to go."""
    art = np.ones((h, w, 4)) * 255
    art[..., :3] = (18, 34, 46)
    for x in range(w):
        y = int(h * (.62 - .3 * math.sin(x / max(1, w) * 4)))
        art[max(0, y - 1):y + 1, x, :3] = (92, 206, 224)
    art[:, w // 3, :3] = art[h // 2, :, :3] = (40, 74, 90)
    art[1:3, w - 5:w - 3, :3] = (255, 176, 40)
    return art.astype(np.uint8)


def dials(face, w, h, rng):
    art = np.ones((h, w, 4)) * 255
    art[..., :3] = (16, 20, 26)
    if w > 8 and h > 3:
        for x in (w // 4, 3 * w // 4):
            art[1:h - 1, x - 2:x + 2, :3] = (206, 226, 232)
        art[h // 2, w // 2 - 2:w // 2 + 2, :3] = (92, 206, 224)
    return art.astype(np.uint8)


def leather(color):
    def paint(face, w, h, rng):
        art = np.ones((h, w, 4)) * 255
        art[..., :3] = color
        if w > 8 and h > 8:
            art[:, ::9, :3] *= .84
            art[[0, -1], :, :3] *= .7
        return np.clip(art, 0, 255).astype(np.uint8)
    return paint


PLASTIC = metal(BLACK)
TRIM = metal(DARK)


def start(name, wheels=()):
    m = Model(name)
    m.bone("root", None, (0, 0, 0))
    for bone in ("hull", "paint", "glass", "head", "tail", "glow"):
        m.bone(bone, "root", (0, 0, 0))
    return m


def wheel(m, index, z, r, inner, outer, rim, steers=False, knobs=False, spokes=6, tire=None):
    """A pair of wheels. The front ones hang on a bone that steers."""
    middle = (inner + outer) / 2
    for hand, sign in (("l", 1), ("r", -1)):
        parent = "root"
        if steers:
            parent = m.bone(f"turn_{hand}{index}", "root", (middle * sign, r, z))
        m.bone(f"wheel_{hand}{index}", parent, (middle * sign, r, z))
    bone = f"wheel_#{index}"
    rubbery = tire or rubber((34, 35, 38), ribs=5, direction="x")
    disc(m, bone, (r, z), r, inner, outer, rubbery)
    if knobs:
        for i in range(12):
            a = math.radians(30 * i)
            cy, cz = r + (r - .1) * math.cos(a), z - (r - .1) * math.sin(a)
            m.pair(bone, (inner + .3, cy - .55, cz - .8), (outer - .3, cy + .55, cz + .8), flat((26, 27, 30)), (30 * i, 0, 0))
    disc(m, bone, (r, z), r * .68, outer - .2, outer + .15, metal((24, 25, 28)))
    for i in range(spokes):
        a = 360 * i / spokes
        ca, sa = math.cos(math.radians(a)), -math.sin(math.radians(a))
        mid = r * .36
        m.pair(bone, (outer, r + mid * ca - r * .27, z + mid * sa - .55), (outer + .5, r + mid * ca + r * .27, z + mid * sa + .55), metal(rim), (a, 0, 0))
    disc(m, bone, (r, z), r * .17, outer, outer + .8, metal(rim))


def arch(m, z, r, half, paint, bone="hull", out=.7, gap=1.5):
    """A flare over a wheel, in five straight pieces."""
    reach = r + gap
    points = [(r + reach * math.sin(math.radians(a)), z + reach * math.cos(math.radians(a))) for a in (180, 144, 108, 72, 36, 0)]
    points[0], points[-1] = (r - .5, points[0][1]), (r - .5, points[-1][1])
    for a, b in zip(points, points[1:]):
        m.beam(bone, a, b, (half - 1.6, half + out), 1.6, paint)


def flank(m, bone, x0, x1, y0, y1, z0, z1, wheels, paint):
    """The side of a body, with room for wheels."""
    at = z0
    for z, r, gap in wheels:
        front, back, top = z - r - gap, z + r + gap, 2 * r + gap
        corner = (r + gap) * .42
        m.pair(bone, (x0, y0, at), (x1, y1, front), paint)
        m.pair(bone, (x0, top, front), (x1, y1, back), paint)
        # The corners beside a round wheel.
        for low, high in ((front, front + corner), (back - corner, back)):
            m.pair(bone, (x0, top - corner, low), (x1 - .02, top, high), paint)
        m.pair("hull", (x0 - 7, y0, front - 1), (x0 - 6, top + 1, back + 1), flat((18, 19, 21)))
        m.pair("hull", (x0 - 7, top, front - 1), (x0, top + 1, back + 1), flat((18, 19, 21)))
        at = back
    m.pair(bone, (x0, y0, at), (x1, y1, z1), paint)


def seat(m, x, y, z, color, width=9, pair=True, back=12):
    make = m.pair if pair else m.box
    a, b = (x - width / 2, x + width / 2)
    make("hull", (a, y - 3, z - 5), (b, y, z + 4), leather(color))
    make("hull", (a, y - .5, z + 3), (b, y + back, z + 5.5), leather(color), (-8, 0, 0), (x, y, z + 4))
    make("hull", (a + 2, y + back, z + 4.6), (b - 2, y + back + 3, z + 6.4), leather(color), (-8, 0, 0), (x, y, z + 4))


def cockpit(m, x, y, z, half, color, wood=None, screen=True):
    """Dashboard, steering wheel and pedals' box. z is the driver's edge of the dashboard."""
    m.box("hull", (-half, y - 6, z - 6), (half, y, z), metal(color))
    m.box("hull", (-half + 1, y - 2.6, z), (half - 1, y - 1.4, z + .3), metal(wood or STEEL))
    m.box("hull", (-3, y - 10, z - 3), (3, y - 5, z + 12), metal(color))
    if screen:
        m.box("hull", (-3.4, y - 1, z - .8), (3.4, y + 2.4, z - .2), metal(BLACK), (-10, 0, 0))
        m.box("glow", (-3, y - .6, z - .2), (3, y + 2, z - .1), chart, (-10, 0, 0))
        m.box("glow", (x - 3, y - .4, z - .5), (x + 3, y + 1.2, z - .3), dials)
    m.bone("steer", "root", (x, y - 1, z + 3))
    ring(m, "steer", (x, y - 1, z + 3), 3.4)
    m.box("hull", (x - .7, y - 2.4, z - 1), (x + .7, y - 1, z + 2.6), metal(BLACK), (18, 0, 0))


def ring(m, bone, center, radius):
    cx, cy, cz = center
    side = radius * math.tan(math.pi / 8)
    for i in range(8):
        a = math.radians(45 * i)
        x, y = cx + radius * math.sin(a), cy + radius * math.cos(a)
        m.box(bone, (x - side, y - .45, cz - .45), (x + side, y + .45, cz + .45), flat((26, 27, 30)), (0, 0, 45 * i))
    m.box(bone, (cx - radius, cy - .6, cz - .3), (cx + radius, cy + .6, cz + .3), metal(DARK))
    m.box(bone, (cx - .6, cy - radius, cz - .29), (cx + .6, cy, cz + .29), metal(DARK))


def plate(m, z, y, sign):
    def letters(art, face, w, h):
        art[..., :3] = (228, 230, 226)
        art[[0, -1], :, :3] = art[:, [0, -1], :3] = (90, 96, 104)
        for i in range(5):
            x = 4 + i * max(1, (w - 8) // 5)
            art[h // 2 - 2:h // 2 + 2, x:x + 3, :3] = (38, 60, 72)
    m.box("hull", (-4.5, y, z), (4.5, y + 2.6, z + .4 * sign), coat((228, 230, 226), letters))


def emblem(m, bone, x, y, z):
    """A small M for the doors."""
    for a, b in (((-2, -2.4), (2, -2.4)), ((2, -2.4), (-.8, 0)), ((-.8, 0), (2, 2.4)), ((2, 2.4), (-2, 2.4))):
        m.beam(bone, (y + a[0], z + a[1]), (y + b[0], z + b[1]), (x, x + .15), .7, flat(TEAL))


# --- Off-roaders ---

def offroad(name, long, rim, seats):
    """What all three have in common: a boxy nose, fenders that stand out, and large wheels."""
    m = start(name)
    r = 9
    front, back = -25, 21 if long else 17
    tail = back + 17
    body = coat()
    for i, z in enumerate((front, back)):
        wheel(m, i, z, r, 10.5, 17.5, rim, steers=i == 0, knobs=True, spokes=5)
        m.box("hull", (-11, r - 1, z - 1), (11, r + 1, z + 1), metal(DARK))
    # Frame and floor.
    m.pair("hull", (5, 7, -36), (7, 9.5, tail - 1), metal(BLACK))
    m.box("hull", (-13, 9.5, -13), (13, 10.5, tail - 2), flat((36, 37, 41)))
    # Nose: narrower than the cabin, with flat fenders over the wheels.
    m.box("paint", (-10.5, 12, -36), (10.5, 23, -13), body)
    m.box("paint", (-9.5, 23, -35), (9.5, 24.2, -14), body)
    m.box("paint", (-4, 24.2, -34), (4, 24.8, -16), body)
    m.pair("hull", (9.4, 21.6, -31), (10.9, 23.6, -29.6), metal(BLACK))
    # Flat face with a wide slotted grille and square lamps.
    m.box("hull", (-10, 13, -36.8), (10, 22.5, -36), metal(BLACK))
    m.box("hull", (-5.6, 14, -37.2), (5.6, 21.5, -36.8), bars((118, 124, 132), (14, 15, 17), 6, 3))
    m.pair("head", (6.2, 17, -37.4), (9.6, 21.4, -36.7), lamp(WHITE))
    m.pair("head", (6.2, 14.3, -37.3), (9.6, 15.6, -36.7), lamp((255, 190, 70)))
    # Bumpers and a winch.
    m.box("hull", (-15, 9, -41), (15, 12.5, -37.5), PLASTIC)
    m.box("hull", (-5, 12.5, -40.5), (5, 14.5, -38), metal(STEEL))
    m.pair("hull", (7, 7.8, -41.6), (8.6, 10.5, -40.6), metal((190, 60, 44)))
    m.box("hull", (-15, 9, tail), (15, 12.5, tail + 3), PLASTIC)
    plate(m, tail + 3, 9.4, 1)
    # Sides.
    flank(m, "paint", 13, 14.6, 10.5, 23, -13, tail, [(back, r, 1.4)], body)
    for z in (front, back):
        arch(m, z, r, 15.8, PLASTIC, out=2.4, gap=1.4)
    m.pair("hull", (10.5, 19.6, front - 9), (18.2, 20.6, front + 9), PLASTIC)
    m.pair("hull", (14.6, 7.6, front + 11.5), (17.6, 9, back - 11.5), metal(DARK))
    # Firewall, tailgate, lights, spare wheel.
    m.box("paint", (-14.6, 10.5, -13.8), (14.6, 23, -12.4), body)
    m.box("paint", (-13.2, 10.5, tail - 1.4), (13.2, 23, tail), body)
    m.pair("tail", (12, 16.4, tail - .2), (14.8, 21, tail + .7), lamp(RED))
    disc_back(m, (1, 18.6), 7.6, tail + .4, tail + 5)
    cockpit(m, 6.6, 23.4, -8, 13, CHARCOAL)
    for z in seats:
        seat(m, 6.6, 16, z, CHARCOAL)
    # Windscreen frame.
    for a in (13.2,):
        m.beam("hull", (23, -12.6), (36.4, -8.6), (a - .8, a + .8), 1.8, PLASTIC)
    m.box("hull", (-14, 35.4, -9.6), (14, 37, -7.8), PLASTIC)
    windscreen(m, 12.4, (23.4, -12.4), (35.8, -8.8))
    m.pair("hull", (14.4, 24.4, -10.4), (18.4, 28.4, -9.2), PLASTIC)
    m.pair("glow", (15, 24.9, -9.2), (17.8, 27.9, -9.1), lamp((150, 176, 188)))
    m.pair("hull", (14.6, 20, -2), (15, 20.9, 1.5), metal(BLACK))
    return m, tail


def disc_back(m, center, radius, z0, z1):
    """A wheel on the tailgate."""
    cx, cy = center
    long, short = radius * math.cos(math.pi / 8), radius * math.sin(math.pi / 8)
    for size, a, b, paint in ((1, z0, z1, rubber((34, 35, 38), ribs=5, direction="x")), (.6, z1, z1 + .3, metal(DARK)), (.2, z1 + .3, z1 + .8, metal(STEEL))):
        for i, angle in enumerate((0, 45, 90, -45)):
            m.box("hull", (cx - short * size, cy - long * size, a), (cx + short * size, cy + long * size, b - i * .02), paint, (0, 0, angle))


def windscreen(m, half, low, high, paint=pane):
    (y0, z0), (y1, z1) = low, high
    length = math.hypot(y1 - y0, z1 - z0)
    y, z = (y0 + y1) / 2, (z0 + z1) / 2
    m.box("glass", (-half, y - length / 2, z - .15), (half, y + length / 2, z + .15), paint, (math.degrees(math.atan2(-(z1 - z0), y1 - y0)), 0, 0))


def ranger():
    """Closed, with a roof rack, a snorkel and work lights."""
    m, tail = offroad("ranger", True, (96, 88, 74), (0, 15))
    body = coat()
    m.box("paint", (-14.4, 36.6, -9), (14.4, 38.4, tail - .4), body)
    m.box("paint", (-12.6, 38.4, -7), (12.6, 39, tail - 2.4), body)
    m.box("hull", (-13.4, 36, -8), (13.4, 36.6, tail - 2), flat((92, 88, 80)))
    m.pair("paint", (13.2, 23, 5), (14.6, 36.8, 7.6), body)
    m.pair("paint", (13.2, 23, 19), (14.6, 36.8, 22), body)
    m.pair("paint", (13.2, 23, tail - 2.4), (14.6, 36.8, tail), body)
    m.box("paint", (-13.2, 23, tail - 1.4), (13.2, 24.6, tail), body)
    for z0, z1 in ((-10.4, 5), (7.6, 19), (22, tail - 2.4)):
        m.pair("glass", (13.8, 23, z0), (14.1, 36.8, z1), pane)
    m.box("glass", (-13, 24.6, tail - .9), (13, 36.6, tail - .6), pane)
    # Rack with cases.
    for z in (-4, 6, 16, 26):
        m.box("hull", (-13.5, 39, z), (13.5, 40.4, z + 1.4), metal(BLACK))
    m.pair("hull", (12.6, 40.4, -5), (13.8, 41.8, 28), metal(BLACK))
    m.box("hull", (-13.8, 40.4, -5.8), (13.8, 41.8, -4.6), metal(BLACK))
    m.box("hull", (-11, 40.4, 8), (1, 45.4, 25), metal((66, 74, 62)))
    m.box("hull", (3, 40.4, 12), (11, 44, 25), metal(DARK))
    for x in (-10, -3.4, 3.4, 10):
        m.box("hull", (x - 2, 41.8, -6.4), (x + 2, 45.4, -4.4), metal(BLACK))
        m.box("head", (x - 1.6, 42.2, -6.6), (x + 1.6, 45, -6.4), lamp(WHITE))
    m.box("hull", (-16, 18, -14), (-14.6, 40, -12.4), PLASTIC)
    m.box("hull", (-16.4, 38, -15), (-14.2, 42, -12), PLASTIC)
    emblem(m, "hull", 14.62, 16.4, -2)
    m.pair("hull", (14.6, 11.4, -11), (14.75, 12.6, 9), flat(TEAL))
    return m


def trail_runner():
    """Short and open, for driving with the wind in the face."""
    m, tail = offroad("trail_runner", False, (34, 36, 40), (0,))
    bar = metal(BLACK)
    m.pair("hull", (12, 23, 6), (13.8, 38, 8), bar)
    m.box("hull", (-13.8, 37, 6), (13.8, 38.8, 8), bar)
    m.beam("hull", (38, 7), (23, tail - 2), (12, 13.8), 1.8, bar)
    m.beam("hull", (37, -8.6), (38, 7), (12, 13.6), 1.6, bar)
    m.box("hull", (-13, 30, 6.4), (13, 31.4, 7.6), bar)
    for x in (-5, 0, 5):
        m.box("hull", (x - 1.9, 38.8, 5.6), (x + 1.9, 42, 7.4), bar)
        m.box("head", (x - 1.5, 39.2, 5.4), (x + 1.5, 41.6, 5.6), lamp(WHITE))
    m.box("hull", (-11, 10.5, 13), (11, 19, tail - 3), metal((66, 74, 62)))
    m.pair("hull", (14.6, 13.6, -11), (14.75, 14.6, 5), flat((24, 25, 28)))
    m.pair("hull", (14.6, 15.4, -11), (14.75, 16.4, 1), flat((24, 25, 28)))
    return m


def safari_tourer():
    """For guests: three rows under a sun roof, open on all sides."""
    m, tail = offroad("safari_tourer", True, CREAM, (0, 13, 25))
    bar = metal(CREAM)
    m.pair("hull", (12.6, 23, 6), (14, 40, 7.6), bar)
    m.pair("hull", (12.6, 23, tail - 2.4), (14, 40, tail - 1), bar)
    m.beam("hull", (36.6, -8.4), (40, -4), (12.6, 14), 1.4, bar)
    m.pair("hull", (12.6, 39.4, -5), (14, 41, tail - 1), bar)

    def canvas(art, face, w, h):
        if face in ("up", "down"):
            art[:, ::24, :3] *= .9
            art[:, : w // 7, :3] = art[:, -(w // 7):, :3] = TEAL
    m.box("hull", (-14.4, 41, -6), (14.4, 42, tail), coat(CREAM, canvas))
    m.pair("hull", (13.4, 27.4, 7.6), (14, 28.6, tail - 2.4), bar)

    def zigzag(art, face, w, h):
        if face in ("east", "west"):
            for x in range(w):
                y = int(h * .5 + (abs(x % 18 - 9) - 4.5) * .7)
                art[max(0, y - 3):y + 3, x, :3] = TEAL
    m.pair("hull", (14.6, 13.4, -12), (14.8, 19, 8), coat(CREAM, zigzag, 1))
    m.box("hull", (-10.6, 21.4, -36.4), (10.6, 23, -35.8), flat(TEAL))
    return m


# --- Large and expensive ---

def monarch(electric):
    """The big black one: three rows, and one bar of light across the nose and the tail. The electric one has no grille."""
    m = start("monarch_electric" if electric else "monarch")
    r, half, nose, tail = 8.2, 17.4, -46, 46
    front, back = -30, 27
    body = coat()
    rim = CHROME if electric else (74, 77, 84)
    for i, z in enumerate((front, back)):
        wheel(m, i, z, r, 11, 16.6, rim, steers=i == 0, spokes=10 if electric else 8, tire=rubber((30, 31, 34)))
    m.box("hull", (-10, 5, nose + 3), (10, 8, tail - 3), flat((26, 27, 30)))
    m.box("hull", (-16, 8, -21), (16, 8.8, tail - 2), leather((44, 42, 42)))
    m.box("hull", (-9.6, 8, nose + 3), (9.6, 21, -21), flat((22, 23, 26)))
    # Body with a shoulder line, and a second, slightly narrower layer above it.
    wheels = [(front, r, 1.3), (back, r, 1.3)]
    flank(m, "paint", 16, half, 6.5, 18.2, nose + 1.5, tail - 1, wheels, body)
    m.pair("paint", (15.4, 18.2, nose + 1.5), (half - .5, 21.6, tail - 1), body)
    for z in (front, back):
        arch(m, z, r, half, body, "paint", out=.5, gap=1)
    m.pair("hull", (half - .55, 21.4, -20), (half - .1, 22, tail - 2), metal(CHROME if electric else (44, 46, 50)))
    # Hood with two folds.
    m.box("paint", (-15.6, 20.6, nose + 1.5), (15.6, 22.2, -19), body)
    m.box("paint", (-11, 22.2, nose + 3), (11, 23, -20), body)
    m.box("paint", (-15.6, 8, -22), (15.6, 22, -20.8), body)
    # Face.
    m.box("paint", (-17, 6.5, nose), (17, 21.6, nose + 1.6), body)
    if electric:
        m.box("hull", (-14.4, 11.4, nose - .5), (14.4, 20.4, nose), metal((20, 21, 24)))
        for i, y in enumerate((13, 14.8, 16.6, 18.4)):
            m.box("glow", (-11 + 2.2 * i, y, nose - .7), (11 - 2.2 * i, y + .5, nose - .5), lamp((190, 236, 246)))
    else:
        m.box("hull", (-13.2, 10.6, nose - .5), (13.2, 20.6, nose), bars((126, 131, 140), (12, 13, 15), 7, 2))
        m.box("hull", (-13.8, 20.4, nose - .8), (13.8, 21.2, nose), metal(CHROME))
        m.box("hull", (-13.8, 10, nose - .8), (13.8, 10.8, nose), metal(CHROME))
        m.pair("hull", (13, 10, nose - .8), (13.8, 21.2, nose), metal(CHROME))
    m.box("head", (-17.2, 21.7, nose - .5), (17.2, 22.7, nose + 2), lamp(WHITE))
    for y in (11, 14.2, 17.4):
        m.pair("head", (14.5, y, nose - .5), (16.8, y + 2.2, nose + .2), lamp(WHITE))
    m.box("hull", (-15.6, 5.4, nose - .7), (15.6, 9, nose + 1), PLASTIC)
    plate(m, nose - .7, 6, -1)
    # Tail with tall lamps.
    m.box("paint", (-17, 6.5, tail - 1.6), (17, 22, tail), body)
    m.box("hull", (-15.6, 5.4, tail - 1), (15.6, 8.6, tail + .7), PLASTIC)
    m.box("hull", (-16.8, 17.2, tail - .2), (16.8, 20.8, tail + .3), metal(BLACK))
    m.box("tail", (-16.4, 18.2, tail), (16.4, 19.2, tail + .6), lamp(RED))
    m.pair("tail", (12.4, 17.6, tail), (17.2, 20.4, tail + .6), lamp(RED))
    plate(m, tail, 13, 1)
    if not electric:
        m.pair("hull", (9, 5.6, tail + .4), (13, 7.4, tail + 1.2), metal(CHROME))
    # Cabin.
    m.box("paint", (-15.6, 34.4, -9), (15.6, 36, tail - 1), body)
    m.box("paint", (-13.6, 36, -6), (13.6, 36.7, tail - 4), body)
    m.box("hull", (-14.6, 33.9, -8), (14.6, 34.4, tail - 2), leather((206, 198, 184)))
    m.pair("hull", (13.6, 36.7, -2), (14.6, 38, tail - 6), metal(CHROME if electric else BLACK))
    m.beam("hull", (21.8, -20), (35, -8.6), (14.4, 15.8), 1.8, PLASTIC)
    windscreen(m, 14.4, (22.4, -19.6), (34.8, -8.8))
    for z0, z1, bone in ((3.4, 5.6, "hull"), (18.6, 21, "hull"), (tail - 5, tail - .6, "paint")):
        m.pair(bone, (14.4, 21.6, z0), (15.8, 34.6, z1), body if bone == "paint" else PLASTIC)
    m.pair("glass", (14.9, 21.6, -9), (15.2, 34.4, 3.4), pane)
    # The triangle beside the windscreen.
    m.pair("glass", (14.9, 21.6, -14.5), (15.2, 27, -9), pane)
    m.pair("glass", (14.9, 21.6, 5.6), (15.2, 34.4, 18.6), dark_pane)
    m.pair("glass", (14.9, 21.6, 21), (15.2, 34.4, tail - 5), dark_pane)
    m.box("glass", (-14.8, 22, tail - 1.2), (14.8, 34.4, tail - .9), dark_pane)
    m.box("paint", (-14.4, 34.6, tail - 1), (14.4, 35.6, tail + 2.4), body)
    # Doors, handles, steps, mirrors.
    for z in (-19, 4.4, 17.6):
        m.pair("hull", (half - .08, 8, z), (half + .06, 18, z + .35), flat((14, 15, 17)))
    for z in (-1.5, 13):
        m.pair("hull", (half - .5, 18.8, z), (half + .1, 19.8, z + 3.6), metal(CHROME))
    m.pair("hull", (13, 5.4, front + 10.5), (17.8, 6.7, back - 10.5), metal(DARK))
    m.pair("paint", (16.6, 22, -13), (20.6, 25.6, -11), body)
    m.pair("hull", (16.2, 21.4, -12.6), (17.6, 22.6, -11.4), PLASTIC)
    # Inside: light leather and wood.
    cream = (188, 172, 148)
    cockpit(m, 7.4, 21.6, -10, 14.6, (52, 48, 46), wood=(120, 78, 46))
    for z in (-2, 12, 28):
        seat(m, 7.4, 14, z, cream, width=10)
    m.pair("hull", (14.8, 9, -18), (16, 20.6, back - 10.5), leather((70, 62, 56)))
    m.pair("hull", (14.8, 18.6, back - 10.5), (15.4, 21, tail - 2), leather((70, 62, 56)))
    return m


def sovereign():
    """A long saloon in two colors with a very quiet engine."""
    m = start("sovereign")
    r, half, nose, tail = 8, 16.6, -47, 45
    front, back = -32, 27
    body, silver = coat(), coat((196, 200, 206))
    for i, z in enumerate((front, back)):
        wheel(m, i, z, r, 10.6, 15.8, CHROME, steers=i == 0, spokes=12, tire=rubber((30, 31, 34)))
    m.box("hull", (-9, 4.4, nose + 4), (9, 7, tail - 4), flat((26, 27, 30)))
    m.box("hull", (-15, 7, -18), (15, 7.8, 34), leather((62, 40, 36)))
    m.box("hull", (-9, 7, nose + 4), (9, 18, -18), flat((22, 23, 26)))
    wheels = [(front, r, 1.2), (back, r, 1.2)]
    flank(m, "paint", 15.2, half, 5.6, 18, nose + 2, tail - 1.5, wheels, body)
    for z in (front, back):
        arch(m, z, r, half, body, "paint", out=.4, gap=1)
    m.pair("hull", (half - .1, 17.4, nose + 5), (half + .25, 18.1, tail - 4), metal(CHROME))
    m.pair("hull", (half - .1, 6.4, front + 9.5), (half + .2, 7, back - 9.5), metal(CHROME))
    # Upper body: the second color on the hood, the roof and the lid.
    m.pair("hull", (14.2, 18, nose + 3), (15.9, 20.2, tail - 2), silver)
    m.box("hull", (-14.4, 19.4, nose + 3), (14.4, 21, -16), silver)
    m.box("hull", (-10, 21, nose + 4), (10, 21.8, -17), silver)
    m.box("hull", (-1, 21.8, nose + 5), (1, 22.3, -17), metal(CHROME))
    m.box("hull", (-14.4, 19.4, 33), (14.4, 21.2, tail - 2), silver)
    m.box("hull", (-14, 7, -18.6), (14, 20.6, -17.4), silver)
    m.box("hull", (-14, 7, 32.4), (14, 20.6, 33.4), leather((62, 40, 36)))
    # Face: low, wide, with a leaning grille of horizontal blades and round lamps.
    m.box("paint", (-16.2, 5.6, nose + .6), (16.2, 18, nose + 2.4), body)
    m.box("hull", (-15.4, 18, nose + 1.6), (15.4, 19.8, nose + 3.6), silver)
    m.box("hull", (-8.6, 8.4, nose - .6), (8.6, 18.6, nose + 1), metal(CHROME))
    m.box("hull", (-7.8, 9.2, nose - .8), (7.8, 17.8, nose - .6), bars((190, 195, 202), (20, 21, 24), 5, 3))
    for i in range(4):
        long, short = 2.5 * math.cos(math.pi / 8), 2.5 * math.sin(math.pi / 8)
        m.pair("head", (12.4 - short, 14 - long, nose - .1), (12.4 + short, 14 + long, nose + .8 - .02 * i), flat(WHITE), (0, 0, 45 * i), (12.4, 14, nose))
    m.box("hull", (-16, 5, nose - .4), (16, 7, nose + 1.4), metal(CHROME))
    m.box("paint", (-16.2, 5.6, tail - 2), (16.2, 18, tail), body)
    m.box("hull", (-15.4, 18, tail - 3), (15.4, 20.4, tail - .6), silver)
    m.box("hull", (-16, 5, tail - .6), (16, 7, tail + .6), metal(CHROME))
    m.pair("tail", (12.4, 10.4, tail - .3), (15, 17, tail + .4), lamp(RED))
    plate(m, tail, 11, 1)
    m.pair("hull", (9, 4.4, tail - 1), (12, 5.8, tail + .8), metal(CHROME))
    # Cabin.
    m.box("hull", (-13.4, 32.6, -5), (13.4, 34, 26), silver)
    m.box("hull", (-11.6, 34, -2), (11.6, 34.6, 23), silver)
    m.box("hull", (-12.8, 32.2, -4), (12.8, 32.6, 25), leather((40, 44, 62)))
    m.beam("hull", (20.4, -17), (33.2, -4.6), (12.4, 13.8), 1.5, metal(CHROME))
    windscreen(m, 12.6, (20.8, -16.8), (33, -5))
    m.beam("hull", (32.4, 24.6), (20.8, 32.4), (12.2, 13.8), 4.6, silver)
    m.pair("hull", (12.2, 20, 23), (13.7, 27, 28.6), silver)
    windscreen(m, 12.4, (20.8, 34.4), (33, 26), dark_pane)
    m.pair("hull", (12.8, 20, 8), (13.8, 33, 10.4), metal(BLACK))
    m.pair("glass", (13.1, 20, -5), (13.4, 32.8, 8), pane)
    m.pair("glass", (13.1, 20, -11), (13.4, 25.6, -5), pane)
    m.pair("glass", (13.1, 20, 10.4), (13.4, 32.8, 23), dark_pane)
    m.pair("hull", (13.6, 19.9, -14), (14.2, 20.6, 30), metal(CHROME))
    for z in (-15, 9, 23.4):
        m.pair("hull", (half - .08, 7, z), (half + .06, 17, z + .3), flat((14, 15, 17)))
    for z in (5, 10.6):
        m.pair("hull", (half, 15, z), (half + .6, 15.9, z + 3), metal(CHROME))
    m.pair("hull", (14.6, 21, -9), (18.6, 24, -7.4), metal(CHROME))
    m.pair("hull", (13.8, 20.2, -8.8), (15.4, 21.6, -7.6), metal(CHROME))
    red = (132, 52, 46)
    cockpit(m, 6.8, 20, -7, 13.4, (62, 40, 36), wood=(132, 84, 48))
    for z in (1, 20):
        seat(m, 6.8, 12.4, z, red, width=10)
    # Stars in the roof.
    for i in range(14):
        x, z = ((i * 53) % 23) - 11, ((i * 37) % 27) - 2
        m.box("glow", (x - .2, 32.1, z - .2), (x + .2, 32.2, z + .2), flat((236, 240, 255)))
    return m


# --- For the snow ---

def cleats(m, name, y, z0, z1, x0, x1, step, height):
    for hand in "lr":
        m.bone(f"{name}_{hand}", "root", (0, 0, 0))
    z = z0
    while z < z1 - .01:
        m.pair(f"{name}_#", (x0, y - height / 2, z), (x1, y + height / 2, z + step * .4), metal((62, 64, 70)))
        z += step


def track(m, x0, x1, z0, z1, r, step=4, rollers=4):
    """A rubber belt around two end wheels. Its cleats move by less than one step and jump back unseen."""
    belt = rubber((30, 31, 34), ribs=4, direction="x")
    m.pair("hull", (x0, .4, z0), (x1, 1.6, z1), belt)
    m.pair("hull", (x0, 2 * r - 1.6, z0), (x1, 2 * r - .4, z1), belt)
    for i, z in enumerate((z0, z1)):
        for hand, sign in (("l", 1), ("r", -1)):
            m.bone(f"wheel_{hand}{i}", "root", ((x0 + x1) / 2 * sign, r, z))
        disc(m, f"wheel_#{i}", (r, z), r - .3, x0 + .02, x1 - .02, belt)
        disc(m, f"wheel_#{i}", (r, z), r * .62, x1 - .1, x1 + .3, metal(STEEL))
        for a in (0, 60, 120):
            m.pair(f"wheel_#{i}", (x1 + .3, r - r * .55, z - .6), (x1 + .6, r + r * .55, z + .6), metal(DARK), (a, 0, 0))
    for i in range(rollers):
        z = z0 + (z1 - z0) * (i + 1) / (rollers + 1)
        for hand, sign in (("l", 1), ("r", -1)):
            m.bone(f"wheel_{hand}{i + 2}", "root", ((x0 + x1) / 2 * sign, 1.6 + r * .55, z))
        disc(m, f"wheel_#{i + 2}", (1.6 + r * .55, z), r * .55, x0 + .6, x1 - .6, metal((92, 96, 104)))
        m.pair(f"wheel_#{i + 2}", (x1 - .6, 1.6 + r * .2, z - .5), (x1 - .3, 1.6 + r * .9, z + .5), metal(DARK))
    cleats(m, "tread_low", .2, z0, z1, x0 - .3, x1 + .3, step, .9)
    cleats(m, "tread_high", 2 * r, z0, z1, x0 - .3, x1 + .3, step, .9)


def polar_crawler():
    """A crawler on wide tracks: a cabin with large windows in front, and an open deck with a crane behind."""
    m = start("polar_crawler")
    body = coat()
    track(m, 9.4, 20, -30, 34, 6.4, rollers=5)
    m.pair("paint", (9, 13.6, -39), (21, 15, 42), body)
    m.pair("paint", (19.6, 11.4, -39), (21, 13.6, 42), body)
    m.box("hull", (-9, 5, -36), (9, 13, 40), metal(DARK))
    m.box("hull", (-18, 15, -36), (18, 16.4, 44), metal((70, 74, 80)))
    # Cabin.
    m.box("paint", (-17, 16.4, -40), (17, 26, -38.4), body)
    m.box("paint", (-17, 16.4, 0), (17, 40, 1.4), body)
    m.pair("paint", (15.8, 16.4, -38.4), (17, 26, 0), body)
    m.box("paint", (-17, 39, -34), (17, 41, 1.4), body)
    m.box("paint", (-15, 41, -31), (15, 41.8, -1), body)
    m.box("hull", (-16, 38.4, -33), (16, 39, 0), leather((92, 96, 100)))
    for z0, z1 in ((-14.6, -12.4), (-2.4, 0)):
        m.pair("paint", (15.8, 26, z0), (17, 39.4, z1), body)
    m.beam("paint", (26, -39.2), (39.6, -33), (15.6, 17), 2, body)
    windscreen(m, 15.6, (26.2, -39.2), (39.2, -33.2))
    m.pair("glass", (16.2, 26, -34), (16.5, 39, -14.6), pane)
    m.pair("glass", (16.2, 26, -12.4), (16.5, 39, -2.4), pane)
    m.pair("head", (10.6, 20, -40.6), (15, 24, -39.9), lamp(WHITE))
    m.box("hull", (-8.4, 18, -40.6), (8.4, 24.4, -40), bars((110, 116, 124), (14, 15, 17), 6, 3))
    m.box("hull", (-18, 41.6, -32.6), (18, 43, -31), PLASTIC)
    for x in (-13, -5, 5, 13):
        m.box("hull", (x - 2.4, 43, -33), (x + 2.4, 46.4, -30.6), PLASTIC)
        m.box("head", (x - 2, 43.4, -33.3), (x + 2, 46, -33), lamp((255, 214, 130)))
    m.box("glow", (-2, 41.8, -8), (2, 44.6, -4), lamp((255, 176, 40)))
    # Snow blade.
    m.pair("hull", (8, 7, -46), (10.4, 9.4, -36), metal((214, 168, 44)))
    m.box("hull", (-21, 2, -48.6), (21, 13, -46.6), metal((214, 168, 44)), (8, 0, 0))
    m.box("hull", (-21, .8, -48.4), (21, 2.8, -47), metal(STEEL))
    # Deck.
    m.box("hull", (-17.6, 16.4, 2), (17.6, 17, 43), bars((86, 82, 76), (58, 55, 50), 9, 8))
    for z in (4, 16, 29, 42):
        m.pair("hull", (16.8, 17, z), (17.8, 25, z + 1), metal(BLACK))
    m.pair("hull", (16.8, 24.2, 4), (17.8, 25.2, 43), metal(BLACK))
    m.pair("hull", (17, 20.4, 4), (17.6, 21.2, 43), metal(BLACK))
    m.box("hull", (-13, 17, 5), (-2, 24, 16), metal((66, 74, 62)))
    m.box("hull", (-12, 17, 19), (-3, 22, 30), metal((178, 92, 44)))
    m.box("hull", (5, 17, 36), (11, 22, 42), metal(STEEL))
    m.beam("hull", (22, 39), (38, 22), (6.8, 9.2), 2.4, metal((214, 168, 44)), pair=False)
    m.box("hull", (7.4, 28, 21.4), (8.6, 37.4, 22.2), metal(BLACK))
    m.box("hull", (12, 30, 1.6), (14.6, 46, 4.2), metal(CHROME))
    m.pair("tail", (13, 13, 44), (17, 15.4, 44.6), lamp(RED))
    plate(m, 44, 11, 1)
    m.pair("hull", (17, 9.4, -9), (21.4, 10.6, -1), metal(STEEL))
    cockpit(m, 7.4, 26, -30, 15.4, CHARCOAL)
    for z in (-21, -7):
        seat(m, 7.4, 19.4, z, CHARCOAL, back=11)
    m.pair("hull", (17, 27, -33), (20.6, 32.6, -31.6), PLASTIC)
    emblem(m, "hull", 17.02, 21, -20)
    return m


def snowmobile():
    """Two skis, one belt, and room for two."""
    m = start("snowmobile")
    body = coat()
    belt = rubber((30, 31, 34), ribs=4, direction="x")
    # Belt in the middle. Both halves of a pair meet there.
    m.box("hull", (-5, .4, 0), (5, 1.4, 21), belt)
    m.box("hull", (-5, 7.4, 1), (5, 8.4, 21), belt)
    for i, z in enumerate((1, 21)):
        for hand, sign in (("l", 1), ("r", -1)):
            m.bone(f"wheel_{hand}{i}", "root", (2.5 * sign, 4.4, z))
        disc(m, f"wheel_#{i}", (4.4, z), 4, 0, 4.98, belt)
        disc(m, f"wheel_#{i}", (4.4, z), 2.2, 4.9, 5.2, metal(STEEL))
    m.pair("hull", (4.2, 1.4, 4), (5, 3, 18), metal(STEEL))
    m.pair("hull", (4.4, 2.4, 7), (5.2, 8, 9), metal(DARK), (28, 0, 0))
    cleats(m, "tread_low", .2, 0, 21, 0, 5.3, 3.5, .9)
    cleats(m, "tread_high", 8.4, 1, 21, 0, 5.3, 3.5, .9)
    # Skis on struts.
    for hand, sign in (("l", 1), ("r", -1)):
        m.bone(f"turn_{hand}0", "root", (10 * sign, 3, -13))
    m.pair("turn_#0", (8.2, 0, -21), (11.8, .8, -5), metal((40, 42, 46)))
    m.pair("turn_#0", (8.2, .1, -26), (11.8, .9, -20.6), metal((40, 42, 46)), (-26, 0, 0), (10, .5, -21))
    m.pair("turn_#0", (9.3, .8, -15), (10.7, 6, -11.6), metal(STEEL))
    m.pair("hull", (3, 5.4, -14), (10.6, 6.6, -12.6), metal(DARK))
    m.pair("hull", (6, 6, -10), (7.2, 13, -8.8), metal((226, 176, 44)), (0, 0, 32))
    # Hood.
    m.box("paint", (-7.4, 7.4, -17), (7.4, 13, -1), body)
    m.box("paint", (-6, 13, -15), (6, 16, -2), body)
    m.box("paint", (-5.4, 7.6, -21), (5.4, 11.4, -16.6), body, (-12, 0, 0))
    m.box("hull", (-4.6, 8, -21.6), (4.6, 9.6, -20), PLASTIC, (-12, 0, 0))
    m.pair("head", (1.6, 12.2, -17.6), (5.8, 14.2, -14.8), lamp(WHITE))
    m.pair("hull", (7.3, 8.6, -13), (7.6, 12, -5), bars((70, 74, 80), (18, 19, 22), 6, 3))
    m.pair("hull", (7.38, 9.2, -4.6), (7.6, 10.6, -1.2), flat(TEAL))
    m.box("glass", (-5.4, 15.6, -11), (5.4, 23, -10.6), pane, (-34, 0, 0), (0, 15.6, -10.8))
    # Bars.
    m.bone("steer", "root", (0, 17, -4))
    m.box("hull", (-1, 14, -5.4), (1, 18.6, -3.8), metal(DARK), (-20, 0, 0))
    m.box("steer", (-7.4, 18.2, -4), (7.4, 19.4, -2.8), metal(BLACK))
    m.pair("steer", (5, 18, -4.2), (8.4, 19.6, -2.6), rubber((22, 22, 24)))
    m.box("glow", (-2.4, 17.2, -5.6), (2.4, 19.4, -5), lamp((92, 206, 224)), (-24, 0, 0))
    # Seat, running boards, rack.
    m.box("paint", (-5.4, 8.4, -1), (5.4, 11.4, 21), body)
    m.box("hull", (-4.6, 11.4, 0), (4.6, 14, 12), leather((40, 41, 45)))
    m.box("hull", (-4.6, 11.4, 12), (4.6, 15.4, 21), leather((40, 41, 45)))
    m.box("hull", (-4, 15.4, 20), (4, 21, 21.6), leather((40, 41, 45)))
    m.pair("hull", (5.2, 5.2, -6), (9, 6.2, 16), metal(STEEL))
    m.pair("hull", (4.4, 11.6, 21), (5.2, 12.6, 27), metal(BLACK))
    m.box("hull", (-5.2, 11.6, 26), (5.2, 12.6, 27), metal(BLACK))
    m.box("hull", (-5.4, 4, 24.6), (5.4, 11.2, 25.4), rubber((30, 31, 34)), (-14, 0, 0))
    m.box("tail", (-4, 9.4, 21), (4, 11.2, 21.7), lamp(RED))
    return m


# --- For the water ---

def propeller(m, name, x, y, z, radius, paint):
    """Turns around its own axis, faster than the wheels of a car."""
    m.bone(name, "root", (x, y, z))
    m.box(name, (x - .9, y - .9, z - 1), (x + .9, y + .9, z + 1.2), metal(STEEL))
    for a in (0, 60, 120):
        m.box(name, (x - .8, y - radius, z - .3), (x + .8, y + radius, z + .3), paint, (0, 0, a), (x, y, z))


def patrol_boat():
    """An open boat with a deep bow, a roof on posts, and two outboard motors."""
    m = start("patrol_boat")
    body, deck = coat(), metal((92, 98, 104))
    m.box("hull", (-11, 0, -30), (11, 3, 40), rubber((38, 41, 46)))
    m.box("hull", (-13, 3, -24), (13, 8, 42), rubber((38, 41, 46)))
    m.pair("paint", (13, 4, -22), (17, 15, 43), body)
    m.pair("hull", (12.4, 15, -22), (17.6, 16.6, 43), rubber((30, 32, 36)))
    m.pair("hull", (17, 9.6, -20), (17.3, 11.4, 42), flat(TEAL))
    m.box("paint", (-17, 4, 41), (17, 14, 43.6), body)
    m.box("hull", (-13, 8, -22), (13, 9, 41), bars((96, 90, 80), (66, 62, 55), 9, 8))
    # The bow, narrower with every step.
    for i, (z0, z1, half, low) in enumerate(((-29, -22, 15.6, 4), (-35, -29, 13, 5), (-40, -35, 9.6, 6), (-44, -40, 6, 7.4), (-47, -44, 2.8, 9))):
        m.box("paint", (-half, low, z0), (half, 15.6 + i * .5, z1), body)
        m.box("hull", (-half - .5, 15.6 + i * .5, z0), (half + .5, 17 + i * .5, z1), rubber((30, 32, 36)))
        m.box("hull", (-half + 2.4, 0 + i * 1.4, z0), (half - 2.4, low, z1), rubber((38, 41, 46)))
    m.box("hull", (-10, 16.6, -34), (10, 17.4, -23), deck)
    m.box("hull", (-1.4, 19, -45), (1.4, 21, -42), metal(CHROME))
    m.pair("hull", (11, 17, -30), (11.8, 23, -29.2), metal(CHROME))
    m.pair("hull", (6.8, 18, -39), (7.6, 24, -38.2), metal(CHROME))
    m.pair("hull", (10.6, 22.2, -30), (11.4, 23, -22), metal(CHROME))
    m.box("hull", (-7.6, 23.2, -39.2), (7.6, 24, -38.4), metal(CHROME))
    m.pair("head", (3.4, 12, -44.5), (5.2, 14, -43.8), lamp(WHITE))
    # Console, windscreen, seats.
    m.box("paint", (-12, 9, -21), (12, 21, -12), body)
    cockpit(m, 5.6, 23, -10, 11, CHARCOAL)
    windscreen(m, 11, (21, -18), (31, -12.4))
    for z in (2, 20):
        seat(m, 5.6, 19, z, (58, 96, 110), width=9.4)
        m.pair("hull", (2.4, 9, z - 3), (8.8, 16, z + 3), metal((70, 74, 80)))
    # Roof with lamps and a radar.
    for z in (-11, 28):
        m.pair("hull", (12.6, 16, z), (13.8, 45, z + 1.2), metal(CHROME))
    m.box("paint", (-15, 45, -15), (15, 46.6, 31), body)
    m.box("hull", (-14, 44.4, -14), (14, 45, 30), leather((206, 210, 212)))
    for x in (-10, -3.4, 3.4, 10):
        m.box("head", (x - 2, 46.8, -15.4), (x + 2, 48.8, -14), lamp((255, 240, 200)))
    m.box("hull", (-1, 46.6, 8), (1, 51, 10), metal(DARK))
    m.box("hull", (-7, 51, 8), (7, 53, 10), metal((226, 228, 226)))
    m.box("glow", (-1.4, 46.6, 20), (1.4, 49.4, 22.8), lamp((80, 170, 255)))
    # Motors.
    for hand, x in (("l", 7.4), ("r", -7.4)):
        m.box("hull", (x - 3, 13, 43.4), (x + 3, 23, 50), metal((44, 47, 53)))
        m.box("paint", (x - 3.2, 21, 43.2), (x + 3.2, 25, 50.4), body)
        m.box("hull", (x - 1.4, -2, 45), (x + 1.4, 13, 49), metal(DARK))
        m.box("hull", (x - 1.8, -1.6, 44.4), (x + 1.8, 1.6, 50.6), metal(DARK))
        propeller(m, f"prop_{hand}", x, 0, 51.4, 4, metal(CHROME))
    m.pair("tail", (12.6, 11, 43.4), (15.6, 13, 44), lamp(RED))
    emblem(m, "hull", 17.02, 7, 4)
    return m


def submarine():
    """A round cabin with a dome of glass in front, tanks at the sides, and thrusters behind."""
    m = start("submarine")
    body, steel, dark = coat(), metal(STEEL), metal(DARK)
    # The cabin is hollow: floor, roof, back, and frames around the windows.
    m.box("hull", (-10, 5, -18), (10, 8, 30), metal((70, 75, 82)))
    m.box("paint", (-8, 3, -14), (8, 5, 28), body)
    m.pair("paint", (10, 6, -18), (14, 12, 30), body)
    m.pair("paint", (13.6, 11, -18), (16, 19, 30), body)
    m.pair("paint", (13.6, 34, -18), (15.4, 38, 30), body)
    m.pair("paint", (9.6, 38, -18), (13.8, 41, 30), body)
    m.box("paint", (-10, 40, -18), (10, 43, 30), body)
    m.box("hull", (-10, 39.4, -17), (10, 40, 29), leather((150, 160, 166)))
    m.box("paint", (-14, 8, 28), (14, 38, 31), body)
    for z0, z1 in ((-18, -15), (6, 9), (26, 28.5)):
        m.pair("paint", (14, 19, z0), (16, 34, z1), body)
    m.pair("glass", (14.8, 19, -15), (15.2, 34, 6), pane)
    m.pair("glass", (14.8, 19, 9), (15.2, 34, 26), pane)
    # The dome in front, in three steps, held by a ring.
    m.box("hull", (-15.4, 9, -19.4), (15.4, 11, -17.4), steel)
    m.box("hull", (-13, 38.4, -19.4), (13, 40.6, -17.4), steel)
    m.pair("hull", (14.4, 11, -19.4), (16.4, 38.4, -17.4), steel)
    for z0, z1, half, y0, y1 in ((-27, -19.4, 14.4, 10.4, 39), (-32, -27, 11.6, 13, 36), (-35, -32, 7.4, 17, 32)):
        m.pair("glass", (half - .4, y0, z0), (half, y1, z1), pane)
        m.box("glass", (-half, y1 - .4, z0), (half, y1, z1), pane)
        m.box("glass", (-half, y0, z0), (half, y0 + .4, z1), pane)
    m.box("glass", (-7.4, 17, -35.4), (7.4, 32, -35), pane)
    m.pair("glass", (7.4, 13, -32.3), (11.6, 36, -32), pane)
    m.box("glass", (-7.4, 32, -32.3), (7.4, 36, -32), pane)
    m.box("glass", (-7.4, 13, -32.3), (7.4, 17, -32), pane)
    # Tail.
    for z0, z1, half, y0, y1 in ((31, 37, 12, 10, 36), (37, 43, 9, 14, 32), (43, 48, 5.4, 18, 28)):
        m.box("paint", (-half, y0, z0), (half, y1, z1), body)
    m.box("paint", (-1.2, 26, 36), (1.2, 46, 47), body, (18, 0, 0), (0, 28, 42))
    m.pair("paint", (5, 21.8, 38), (17, 24.2, 47), body)
    propeller(m, "prop_c", 0, 23, 50, 8, metal((196, 150, 62)))
    # Tanks with a thruster at each end.
    m.pair("hull", (15.6, 4, -20), (21, 10, 34), metal((58, 62, 70)))
    m.pair("paint", (16.4, 10, -16), (20.2, 11, 30), body)
    m.pair("hull", (16.4, 4.8, -23), (20.2, 9.2, -20), steel)
    m.pair("hull", (14.6, 6, -10), (16, 9, -6), steel)
    m.pair("hull", (14.6, 6, 18), (16, 9, 22), steel)
    for hand, x in (("l", 18.3), ("r", -18.3)):
        propeller(m, f"prop_{hand}", x, 7, 35.4, 3.6, metal((196, 150, 62)))
    # Lamps on arms, a gripper, and the hatch.
    m.pair("hull", (13, 40, -21), (15, 42, -14), dark)
    m.pair("head", (12, 39, -23), (16, 43, -21), lamp(WHITE))
    m.pair("head", (16.8, 5.4, -23.6), (19.8, 8.6, -23), lamp((255, 244, 210)))
    m.beam("hull", (5, -18), (3, -34), (6.4, 7.8), 1.4, steel)
    m.pair("hull", (6, 1.6, -37), (6.8, 3.6, -33), dark)
    m.pair("hull", (7.6, 1.6, -37), (8.4, 3.6, -33), dark)
    m.box("hull", (-6, 43, 2), (6, 45.4, 14), steel)
    m.box("hull", (-4.6, 45.4, 3.4), (4.6, 46.4, 12.6), body)
    m.box("glow", (-1, 43, 20), (1, 45.4, 22), lamp((80, 220, 255)))
    m.pair("tail", (7, 24, 43), (8.6, 25.6, 43.4), lamp(RED))
    # Inside.
    cockpit(m, 5.8, 21, -14, 10, CHARCOAL)
    for z in (-1, 16):
        seat(m, 5.8, 14.4, z, (52, 92, 108), width=9.4)
    emblem(m, "hull", 16.02, 15, -8)
    return m


MODELS = {
    "ranger": (ranger, (196, 176, 136)), "trail_runner": (trail_runner, (188, 38, 34)), "safari_tourer": (safari_tourer, (232, 228, 214)),
    "monarch": (lambda: monarch(False), (46, 48, 54)), "monarch_electric": (lambda: monarch(True), (222, 228, 236)),
    "sovereign": (sovereign, (44, 40, 74)), "polar_crawler": (polar_crawler, (204, 66, 40)), "snowmobile": (snowmobile, (36, 110, 190)),
    "patrol_boat": (patrol_boat, (226, 230, 232)), "submarine": (submarine, (232, 176, 38)),
}

if __name__ == "__main__":
    for name, (build, color) in MODELS.items():
        model = build()
        model.bake()
        model.write({})
        low, high = model.bounds()
        size = max(high - low)
        shade = {"paint": color}
        middle = (0, (low[1] + high[1]) / 2, (low[2] + high[2]) / 2)
        model.icon(name, scale=640 / size * .84, center=middle, shade=shade, light=1.15)
        print(f"{name}: {model.cube_count()} cubes, texture {model.texture.shape[1]}x{model.texture.shape[0]}, size {(high - low).round(1).tolist()}, z {low[2]:.0f} to {high[2]:.0f}")
        if len(sys.argv) > 1:
            from PIL import Image
            out = Path(sys.argv[1])
            out.mkdir(parents=True, exist_ok=True)
            sheet = Image.new("RGB", (1500, 860))
            views = ((38, 18, ()), (90, 3, ()), (0, 4, ()), (215, 22, ("glass",)), (180, 4, ()), (60, 50, ("glass",)))
            for i, (yaw, pitch, hide) in enumerate(views):
                picture = model.preview(None, yaw=yaw, pitch=pitch, size=(500, 430), scale=440 / size, center=middle, shade=shade, hide=hide)
                sheet.paste(picture.convert("RGB"), (i % 3 * 500, i // 3 * 430))
            sheet.save(out / f"{name}.png")
