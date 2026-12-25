"""A small modelling kit: boxes on bones, painted textures, GeckoLib files, and a quick preview.

Units are model pixels (16 = one block). Y is up and the model faces -Z. Rotations follow the
Bedrock file format in degrees: a positive X rotation tips the top of a part forward.
"""
import json
import math
import random
import zlib
from pathlib import Path

import numpy as np
from PIL import Image

RESOURCES = Path(__file__).resolve().parents[2] / "src/main/resources/assets/mantahcorp"
TEXELS = 4  # Texture pixels per model pixel.
FACES = ("north", "south", "east", "west", "up", "down")


def rotation(degrees):
    """File rotation to a matrix. X is mirrored in the file, so signs differ from the usual."""
    x, y, z = (math.radians(a) for a in degrees)
    cx, sx, cy, sy, cz, sz = math.cos(-x), math.sin(-x), math.cos(y), math.sin(y), math.cos(-z), math.sin(-z)
    rx = np.array([[1, 0, 0], [0, cx, -sx], [0, sx, cx]])
    ry = np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]])
    rz = np.array([[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]])
    return rz @ ry @ rx


class Cube:
    def __init__(self, low, high, paint, turn, pivot, twin):
        self.low, self.high = np.array(low, float), np.array(high, float)
        self.paint, self.turn, self.pivot, self.twin = paint, turn, np.array(pivot, float), twin
        self.uv = {}

    def face_size(self, face):
        w, h, d = self.high - self.low
        return {"north": (w, h), "south": (w, h), "east": (d, h), "west": (d, h), "up": (w, d), "down": (w, d)}[face]


class Bone:
    def __init__(self, name, parent, pivot):
        self.name, self.parent, self.pivot, self.cubes = name, parent, np.array(pivot, float), []


class Model:
    def __init__(self, name):
        self.name, self.bones, self.texture = name, {}, None

    def bone(self, name, parent, pivot):
        self.bones[name] = Bone(name, parent, pivot)
        return name

    def box(self, bone, low, high, paint, turn=(0, 0, 0), pivot=None, twin=None):
        low, high = np.minimum(low, high), np.maximum(low, high)
        cube = Cube(low, high, paint, turn, (low + high) / 2 if pivot is None else pivot, twin)
        self.bones[bone].cubes.append(cube)
        return cube

    def pair(self, bone, low, high, paint, turn=(0, 0, 0), pivot=None):
        """A box and its mirror image. '#' in the bone name becomes l or r. They share a texture."""
        left = self.box(bone.replace("#", "l"), low, high, paint, turn, pivot)
        flip = np.array([-1, 1, 1])
        self.box(bone.replace("#", "r"), np.array(low) * flip, np.array(high) * flip, paint,
                 (turn[0], -turn[1], -turn[2]), None if pivot is None else np.array(pivot) * flip, left)
        return left

    def beam(self, bone, start, end, width, depth, paint, pair=True):
        """A bar between two (y, z) points at x = width's (from, to)."""
        (y0, z0), (y1, z1) = start, end
        length = math.hypot(y1 - y0, z1 - z0)
        y, z = (y0 + y1) / 2, (z0 + z1) / 2
        angle = math.degrees(math.atan2(-(z1 - z0), y1 - y0))
        if angle > 90:
            angle -= 180
        elif angle < -90:
            angle += 180
        make = self.pair if pair else self.box
        return make(bone, (width[0], y - length / 2, z - depth / 2), (width[1], y + length / 2, z + depth / 2), paint, (angle, 0, 0))

    # --- Texture ---

    def bake(self, seed=1):
        """Gives every face its own painted area and packs them into the smallest texture."""
        jobs = []
        for bone in self.bones.values():
            for index, cube in enumerate(bone.cubes):
                if cube.twin is None:
                    for face in FACES:
                        w, h = (max(1, round(s * TEXELS)) for s in cube.face_size(face))
                        rng = random.Random(zlib.crc32(f"{seed}{bone.name}{index}{face}".encode()))
                        jobs.append((cube, face, cube.paint(face, w, h, rng)))
        jobs.sort(key=lambda job: (-job[2].shape[0], -job[2].shape[1]))
        for size in (64, 128, 256, 512, 1024):
            places = self._pack(jobs, size)
            if places:
                break
        sheet = np.zeros((size, size, 4), np.uint8)
        for (cube, face, art), (x, y) in zip(jobs, places):
            h, w = art.shape[:2]
            sheet[y:y + h, x:x + w] = art
            cube.uv[face] = (x, y, w, h)
        for bone in self.bones.values():
            for cube in bone.cubes:
                if cube.twin is not None:
                    swap = {"east": "west", "west": "east"}
                    for face in FACES:
                        x, y, w, h = cube.twin.uv[swap.get(face, face)]
                        cube.uv[face] = (x + w, y, -w, h)
        used = max(y + job[2].shape[0] for job, (_, y) in zip(jobs, places))
        self.texture = sheet[:2 ** math.ceil(math.log2(used))]

    @staticmethod
    def _pack(jobs, size):
        places, x, y, row = [], 0, 0, 0
        for _, _, art in jobs:
            h, w = art.shape[:2]
            if x + w > size:
                x, y, row = 0, y + row, 0
            if w > size or y + h > size:
                return None
            places.append((x, y))
            x, row = x + w, max(row, h)
        return places

    # --- Files ---

    def write(self, animations):
        height, width = self.texture.shape[:2]
        bones = []
        for bone in self.bones.values():
            entry = {"name": bone.name}
            if bone.parent:
                entry["parent"] = bone.parent
            entry["pivot"] = _tidy(bone.pivot)
            cubes = []
            for cube in bone.cubes:
                data = {"origin": _tidy(cube.low), "size": _tidy(cube.high - cube.low)}
                if any(cube.turn):
                    data["pivot"], data["rotation"] = _tidy(cube.pivot), _tidy(cube.turn)
                data["uv"] = {f: {"uv": [u, v], "uv_size": [w, h]} for f, (u, v, w, h) in cube.uv.items()}
                cubes.append(data)
            if cubes:
                entry["cubes"] = cubes
            bones.append(entry)
        low, high = self.bounds()
        geometry = {"format_version": "1.12.0", "minecraft:geometry": [{"description": {
            "identifier": f"geometry.{self.name}", "texture_width": width, "texture_height": height,
            "visible_bounds_width": math.ceil(max(high - low) / 16) + 1,
            "visible_bounds_height": math.ceil(high[1] / 16) + 1, "visible_bounds_offset": [0, 0.5, 0]}, "bones": bones}]}
        _save(RESOURCES / f"geo/entity/{self.name}.geo.json", geometry)
        _save(RESOURCES / f"animations/entity/{self.name}.animation.json", {"format_version": "1.8.0", "animations": animations})
        path = RESOURCES / f"textures/entity/{self.name}.png"
        path.parent.mkdir(parents=True, exist_ok=True)
        Image.fromarray(self.texture).save(path, optimize=True)

    def write_block(self, name, glowing=()):
        """Writes the unposed model as a block model. The block's middle is x = z = 0.

        Boxes on bones named in glowing are drawn at full brightness. Block models cannot tilt boxes
        freely and reach at most one block past each side.
        """
        size = max(self.texture.shape[:2])  # Minecraft takes a sheet taller than wide for an animation.
        sheet = np.zeros((size, size, 4), np.uint8)
        sheet[:self.texture.shape[0], :self.texture.shape[1]] = self.texture
        elements = []
        for bone in self.bones.values():
            for cube in bone.cubes:
                low, high = cube.low + (8, 0, 8), cube.high + (8, 0, 8)
                assert not any(cube.turn) and low.min() >= -16 and high.max() <= 32, f"{name}: box does not fit a block model"
                scale = 16 / size
                element = {"from": _tidy(low), "to": _tidy(high)}
                if bone.name in glowing:
                    element["shade"] = False
                    element["neoforge_data"] = {"block_light": 15, "sky_light": 15, "ambient_occlusion": False}
                element["faces"] = {f: {"uv": _tidy((u * scale, v * scale, (u + w) * scale, (v + h) * scale)), "texture": "#all"}
                                    for f, (u, v, w, h) in cube.uv.items()}
                elements.append(element)
        _save(RESOURCES / f"models/block/{name}.json", {
            "parent": "minecraft:block/block", "render_type": "minecraft:solid", "ambientocclusion": False,
            "textures": {"all": f"mantahcorp:block/{name}", "particle": "minecraft:block/iron_block"}, "elements": elements,
            "display": {"gui": {"rotation": [30, 225, 0], "scale": [.36, .36, .36]}, "ground": {"translation": [0, 3, 0], "scale": [.22, .22, .22]},
                        "fixed": {"scale": [.4, .4, .4]}, "firstperson_righthand": {"rotation": [0, 45, 0], "scale": [.28, .28, .28]},
                        "firstperson_lefthand": {"rotation": [0, 225, 0], "scale": [.28, .28, .28]},
                        "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [.26, .26, .26]}}})
        path = RESOURCES / f"textures/block/{name}.png"
        path.parent.mkdir(parents=True, exist_ok=True)
        Image.fromarray(sheet).save(path, optimize=True)

    def cube_count(self):
        return sum(len(b.cubes) for b in self.bones.values())

    # --- Posing and preview ---

    def matrices(self, pose=None):
        """Bone transforms as (rotation, offset) for a pose of {bone: {"rotation": .., "position": ..}}."""
        pose, result = pose or {}, {}
        for bone in self.bones.values():
            change = pose.get(bone.name, {})
            turn = rotation(change.get("rotation", (0, 0, 0)))
            offset = bone.pivot - turn @ bone.pivot + np.array(change.get("position", (0, 0, 0)), float)
            if bone.parent:
                parent_turn, parent_offset = result[bone.parent]
                turn, offset = parent_turn @ turn, parent_turn @ offset + parent_offset
            result[bone.name] = (turn, offset)
        return result

    def quads(self, pose=None):
        """Yields (corners top-left, top-right, bottom-left in file space, uv, normal, bone name)."""
        matrices = self.matrices(pose)
        for bone in self.bones.values():
            turn, offset = matrices[bone.name]
            for cube in bone.cubes:
                own = rotation(cube.turn)
                (x0, y0, z0), (x1, y1, z1) = cube.low, cube.high
                corners = {
                    "north": ((x0, y1, z0), (x1, y1, z0), (x0, y0, z0)), "south": ((x1, y1, z1), (x0, y1, z1), (x1, y0, z1)),
                    "east": ((x1, y1, z0), (x1, y1, z1), (x1, y0, z0)), "west": ((x0, y1, z1), (x0, y1, z0), (x0, y0, z1)),
                    "up": ((x0, y1, z1), (x1, y1, z1), (x0, y1, z0)), "down": ((x0, y0, z0), (x1, y0, z0), (x0, y0, z1))}
                for face, points in corners.items():
                    world = [turn @ (own @ (np.array(p) - cube.pivot) + cube.pivot) + offset for p in points]
                    normal = {"north": (0, 0, -1), "south": (0, 0, 1), "east": (1, 0, 0), "west": (-1, 0, 0), "up": (0, 1, 0), "down": (0, -1, 0)}[face]
                    yield world, cube.uv[face], turn @ own @ np.array(normal, float), bone.name

    def bounds(self, pose=None):
        points = [p for world, *_ in self.quads(pose) for p in (*world, world[1] + world[2] - world[0])]
        return np.min(points, 0), np.max(points, 0)

    def preview(self, path, pose=None, yaw=35, pitch=15, size=(900, 600), scale=17, center=(0, 11, -1), tint=None, clear=False, hide=(), shade=None):
        """Draws the model roughly as the game lights it. Yaw 0 looks at the face, 90 at its left side."""
        width, height = size
        image = np.full((height, width, 3), (0, 0, 0) if clear else (96, 104, 112), float)
        depth = np.full((height, width), np.inf)
        mirror = np.diag([-1.0, 1, 1])
        a, b = math.radians(yaw), math.radians(pitch)
        forward = np.array([-math.sin(a) * math.cos(b), -math.sin(b), math.cos(a) * math.cos(b)])
        right = np.cross(forward, (0, 1, 0))
        right /= np.linalg.norm(right)
        up = np.cross(right, forward)
        view = np.array([right, up, forward])
        sheet = self.texture.astype(float)
        for world, (u, v, w, h), normal, bone in self.quads(pose):
            if bone in hide:
                continue
            normal = mirror @ normal
            if normal @ forward >= 0:
                continue
            p, q, r = (view @ (mirror @ (c - np.array(center)))for c in world)
            sx, sy = p[0] * scale + width / 2, height / 2 - p[1] * scale
            e1 = np.array([(q - p)[0], -(q - p)[1]]) * scale
            e2 = np.array([(r - p)[0], -(r - p)[1]]) * scale
            det = e1[0] * e2[1] - e1[1] * e2[0]
            if abs(det) < 1e-6:
                continue
            xs = [sx, sx + e1[0], sx + e2[0], sx + e1[0] + e2[0]]
            ys = [sy, sy + e1[1], sy + e2[1], sy + e1[1] + e2[1]]
            left, top = max(0, int(min(xs))), max(0, int(min(ys)))
            gx, gy = np.meshgrid(np.arange(left, min(width, int(max(xs)) + 2)), np.arange(top, min(height, int(max(ys)) + 2)))
            if gx.size == 0:
                continue
            dx, dy = gx + .5 - sx, gy + .5 - sy
            s, t = (dx * e2[1] - dy * e2[0]) / det, (dy * e1[0] - dx * e1[1]) / det
            z = p[2] + s * (q - p)[2] + t * (r - p)[2]
            mask = (s >= 0) & (s < 1) & (t >= 0) & (t < 1) & (z < depth[gy, gx])
            if not mask.any():
                continue
            tu = np.clip(np.floor(u + s[mask] * w), min(u, u + w), max(u, u + w) - 1).astype(int)
            tv = np.clip(np.floor(v + t[mask] * h), v, v + h - 1).astype(int)
            color = sheet[tv, tu, :3]
            if shade and bone in shade:
                color = color * np.array(shade[bone]) / 255
            if tint and bone in tint:
                color = color * np.array(tint[bone]) / 255
            else:
                n = normal
                light = min(1, .4 + .6 * (max(0, n @ np.array([.16, .81, -.56])) + max(0, n @ np.array([-.16, .81, .56]))))
                color = color * light
            image[gy[mask], gx[mask]] = color
            depth[gy[mask], gx[mask]] = z[mask]
        result = np.dstack([np.clip(image, 0, 255), np.where(np.isfinite(depth), 255, 0 if clear else 255)])
        picture = Image.fromarray(result.astype(np.uint8), "RGBA")
        if path:
            picture.save(path)
        return picture

    def icon(self, name, tint=None, scale=17, center=(0, 11, -1), light=1.1, shade=None):
        """A 32 pixel inventory icon drawn from the model itself."""
        picture = self.preview(None, yaw=48, pitch=22, size=(640, 640), scale=scale, center=center, tint=tint, clear=True, shade=shade)
        small = np.array(picture.resize((32, 32), Image.BOX)).astype(float)
        small[..., :3] = np.clip(small[..., :3] * light, 0, 255)
        small[..., 3] = np.where(small[..., 3] > 90, 255, 0)
        path = RESOURCES / f"textures/item/{name}.png"
        path.parent.mkdir(parents=True, exist_ok=True)
        Image.fromarray(small.astype(np.uint8)).save(path)


# --- Paint ---

def _canvas(w, h, color, rng, noise):
    art = np.ones((h, w, 4)) * 255
    grain = np.array([[rng.gauss(0, noise) for _ in range(w)] for _ in range(h)])
    art[..., :3] = np.array(color) * (1 + grain[..., None])
    return art


def _finish(art):
    return np.clip(art, 0, 255).astype(np.uint8)


def armor(color, edge=True, detail=None, wear=1.0, shade=True, rivets=False):
    """A painted shell plate: soft shading, a seam around it, a lit upper edge, scratches and grime."""
    def paint(face, w, h, rng):
        art = _canvas(w, h, color, rng, .012)
        if shade and face in ("north", "south", "east", "west") and h > 3:
            art[..., :3] *= np.linspace(1.03, .90, h)[:, None, None]
        for _ in range(int(w * h / 260 * wear * rng.random() * 2)):
            x, y, length = rng.randrange(w), rng.randrange(h), rng.randint(2, 7)
            for i in range(length):
                px, py = x + i, y + i // 2
                if px < w and py < h:
                    art[py, px, :3] *= .86
        if wear and face in ("east", "west", "north", "south") and h > 10:
            for x in range(w):
                depth = int(max(0, rng.gauss(1.5, 1.5)))
                art[h - 1 - depth:, x, :3] *= .88
        if edge and w > 14 and h > 14:
            # Darker toward the rim, as if light reached the middle best.
            yy, xx = np.mgrid[0:h, 0:w]
            rim = np.minimum(np.minimum(xx, w - 1 - xx), np.minimum(yy, h - 1 - yy))
            art[..., :3] *= (.93 + .07 * np.clip(rim / 6, 0, 1))[..., None]
        if edge and w > 4 and h > 4:
            art[1, 1:-1, :3] *= 1.07
            art[[0, -1], :, :3] *= .60
            art[:, [0, -1], :3] *= .60
            if wear and w > 12 and h > 6:
                for _ in range(int((w + h) / 26 * wear * (1 + rng.random()))):
                    # Paint that has come off at the edge shows primer.
                    along, size = rng.randrange(2, w - 3), rng.randint(1, 3)
                    row = 1 if rng.random() < .7 else h - 2
                    art[row, along:along + size, :3] = np.array(color) * .42
        if rivets and w > 18 and h > 14:
            for x, y in ((3, 3), (w - 5, 3), (3, h - 5), (w - 5, h - 5)):
                art[y:y + 2, x:x + 2, :3] *= .55
                art[y, x, :3] *= 1.9
        if detail:
            detail(art, face, w, h)
        return _finish(art)
    return paint


def rubber(color, ribs=0, direction="y", detail=None):
    """Dark flexible covering, optionally ribbed."""
    def paint(face, w, h, rng):
        art = _canvas(w, h, color, rng, .05)
        if ribs and face not in ("up", "down"):
            count, axis = (h, 0) if direction == "y" else (w, 1)
            wave = np.array([1.35 if i % ribs == 0 else .75 if i % ribs == ribs - 1 else 1 for i in range(count)])
            art[..., :3] *= wave[:, None, None] if axis == 0 else wave[None, :, None]
        if detail:
            detail(art, face, w, h)
        return _finish(art)
    return paint


def metal(color, detail=None):
    """Machined parts: a bright worn edge, a dark outline and a little oil."""
    def paint(face, w, h, rng):
        art = _canvas(w, h, color, rng, .04)
        if w > 3 and h > 3:
            art[[0, -1], :, :3] *= .55
            art[:, [0, -1], :3] *= .55
            art[1, 1:-1, :3] *= 1.35
            art[1:-1, 1, :3] *= 1.18
        if detail:
            detail(art, face, w, h)
        return _finish(art)
    return paint


def flat(color):
    return lambda face, w, h, rng: _finish(_canvas(w, h, color, rng, 0))


# --- Animation ---

def track(samples, length):
    """Keyframes from evenly spaced samples, closing the loop on the first one."""
    if all(np.allclose(s, samples[0], atol=.01) for s in samples):
        return _tidy(samples[0])
    count = len(samples)
    return {f"{length * i / count:.4f}": _tidy(samples[i % count]) for i in range(count + 1)}


def _tidy(values):
    return [int(v) if float(v).is_integer() else v for v in (round(float(v), 3) + 0.0 for v in values)]


def _save(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, separators=(",", ":")) + "\n", "utf-8")
