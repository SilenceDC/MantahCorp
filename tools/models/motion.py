"""Shared by all robots: rounded shells, leg solving in the (y, z) plane, and animation clips."""
import math

import numpy as np

import kit


def WAVE(p, shift=0.0):
    return math.sin(2 * math.pi * (p + shift))


def disc(m, bone, center, radius, x0, x1, paint):
    """A clean octagon seen from the side: four crossed bars whose corners share one circle."""
    (cy, cz), long, short = center, radius * math.cos(math.pi / 8), radius * math.sin(math.pi / 8)
    for i, angle in enumerate((0, 45, 90, -45)):
        m.pair(bone, (x0, cy - long, cz - short), (x1 - i * .02, cy + long, cz + short), paint, (angle, 0, 0))


def pod(m, bone, center, radius, tip, x, rim, paint, detail=None):
    """A rounded shell: an octagon that tapers to a tip, with a smaller raised octagon on top."""
    cy, cz = center
    disc(m, bone, center, radius, x - .3, x + 1.0, rim)
    for i, sign in enumerate((-1, 1)):
        m.beam(bone, (cy, cz + sign * radius * .50), (tip[0], tip[1] + sign * .55), (x - .3, x + .96 - i * .02), radius * .84, rim)
    disc(m, bone, (cy - radius * .1, cz), radius * .72, x + .8, x + 1.65, paint)
    if detail:
        m.pair(bone, (x + 1, cy - 1.7, cz - .75), (x + 1.7, cy + 1.3, cz + .75), detail)


def heading(a, b):
    """The file rotation that turns 'up' onto the direction from b to a."""
    return math.degrees(math.atan2(-(a[1] - b[1]), a[0] - b[0]))


def two_bones(start, end, upper, lower, bend):
    """The middle joint of a two-part limb. bend is +1 to fold it toward +z, -1 toward -z."""
    dy, dz = end[0] - start[0], end[1] - start[1]
    reach = min(math.hypot(dy, dz), (upper + lower) * .999)
    along = (upper ** 2 - lower ** 2 + reach ** 2) / (2 * reach)
    out = math.sqrt(max(0, upper ** 2 - along ** 2))
    scale = math.hypot(dy, dz)
    uy, uz = dy / scale, dz / scale
    ny, nz = (-uz, uy) if uy > 0 else (uz, -uy)
    if nz * bend < 0:
        ny, nz = -ny, -nz
    return start[0] + uy * along + ny * out, start[1] + uz * along + nz * out


def distance(a, b):
    return math.hypot(a[0] - b[0], a[1] - b[1])


def solve_straight(joints, dy, dz, foot_pitch, lift):
    """Rotations for a hip, knee and ankle that put the ankle dy above and dz behind its rest place.

    foot_pitch is the foot's angle to the ground. All positions are as the body sees them.
    """
    return solve_limb(joints, joints["hip"], (joints["ankle"][0] + dy, joints["ankle"][1] + dz), foot_pitch)


def solve_hocked(joints, dy, dz, foot_pitch, lift):
    """The same for a leg with a hock, which follows the foot back and folds when lifted (0 to 1)."""
    return solve_limb(joints, joints["hip"], (joints["ankle"][0] + dy, joints["ankle"][1] + dz), foot_pitch, lift)


def solve_limb(joints, start, target, foot_pitch, lift=0.0, parent=0.0):
    """Rotations that take a limb from start to target, both as (y, z) in the same space.

    parent is how far the bone that carries the limb is already pitched in that space.
    """
    if "hock" not in joints:
        middle = two_bones(start, target, distance(joints["hip"], joints["knee"]), distance(joints["knee"], joints["ankle"]), 1)
        chain = [("upper", "hip", "knee", start, middle), ("lower", "knee", "ankle", middle, target)]
    else:
        behind = target[1] - start[1] - (joints["ankle"][1] - joints["hip"][1])
        angle = math.radians(heading(joints["hock"], joints["ankle"]) + behind * 2.2 - lift * 30)
        size = distance(joints["hock"], joints["ankle"])
        hock = (target[0] + size * math.cos(angle), target[1] - size * math.sin(angle))
        middle = two_bones(start, hock, distance(joints["hip"], joints["knee"]), distance(joints["knee"], joints["hock"]), -1)
        chain = [("upper", "hip", "knee", start, middle), ("lower", "knee", "hock", middle, hock), ("hock", "hock", "ankle", hock, target)]
    result, before = {}, parent
    for name, a, b, now_a, now_b in chain:
        turn = heading(now_a, now_b) - heading(joints[a], joints[b])
        turn = (turn + 180) % 360 - 180
        result[name] = (turn - before, 0, 0)
        before = turn
    result["foot"] = (foot_pitch - before, 0, 0)
    return result


def smooth(t):
    t = min(1, max(0, t))
    return t * t * (3 - 2 * t)


def step_path(phase, stance, travel, height):
    """Foot offset (up, back) and swing amount. In stance the foot moves back at a constant speed."""
    phase %= 1
    if phase < stance:
        return 0.0, -travel / 2 + travel * phase / stance, 0.0
    t = (phase - stance) / (1 - stance)
    return height * math.sin(math.pi * t) ** 1.2, travel / 2 - travel * smooth(t), math.sin(math.pi * t)


def animation(frames, length, loop=True):
    bones = {}
    for name in sorted({b for f in frames for b in f}):
        for channel in ("rotation", "position"):
            samples = [np.array(f.get(name, {}).get(channel, (0, 0, 0)), float) for f in frames]
            if any(np.any(np.abs(s) > .005) for s in samples):
                bones.setdefault(name, {})[channel] = kit.track(samples, length)
    return {"loop": loop, "animation_length": length, "bones": bones}


def ground_speed(gait_):
    """Blocks per tick at which the planted feet do not slide."""
    return gait_["travel"] / gait_["stance"] / 16 / (gait_["length"] * 20)


def pose_at(anim, time):
    pose = {}
    for bone, channels in anim["bones"].items():
        for channel, keys in channels.items():
            if isinstance(keys, dict):
                times = [float(k) for k in keys]
                values = np.array(list(keys.values()), float)
                keys = [np.interp(time, times, values[:, i]) for i in range(3)]
            pose.setdefault(bone, {})[channel] = keys
    return pose
