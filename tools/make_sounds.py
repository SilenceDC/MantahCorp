"""Makes every sound of the mod out of plain mathematics: sine waves, noise and filters.

Nothing is recorded or taken from anywhere. Run it after a change: python3 tools/make_sounds.py [name ...]
It needs numpy and ffmpeg. The noise has fixed seeds, so the same script always makes the same sounds.
"""
import json
import subprocess
import sys
import zlib
from pathlib import Path

import numpy as np

ASSETS = Path(__file__).resolve().parents[1] / "src/main/resources/assets/mantahcorp"
RATE = 44100
TAU = 2 * np.pi


class Track:
    """An empty stretch of time that sounds are added to."""

    def __init__(self, name, seconds):
        self.wave = np.zeros(int(seconds * RATE))
        self.random = np.random.default_rng(zlib.crc32(name.encode()))

    def add(self, sound, at=0.0, gain=1.0):
        start = int(at * RATE)
        sound = sound[:max(0, len(self.wave) - start)]
        self.wave[start:start + len(sound)] += sound * gain
        return self

    # --- Sources ---

    def tone(self, seconds, frequency, shape="sine", wobble=0.0, wobble_rate=6.0):
        """The frequency is a number, or (from, to) for a glide."""
        n = int(seconds * RATE)
        t = np.arange(n) / RATE
        f = np.geomspace(*frequency, n) if isinstance(frequency, tuple) else np.full(n, float(frequency))
        phase = TAU * np.cumsum(f * (1 + wobble * np.sin(TAU * wobble_rate * t))) / RATE
        if shape == "sine":
            return np.sin(phase)
        # Few overtones, so nothing rings above what 44.1 kHz can hold.
        top = max(1, min(24, int(16000 / f.max())))
        if shape == "saw":
            return sum(np.sin(phase * k) / k for k in range(1, top + 1)) * 0.6
        return sum(np.sin(phase * k) / k for k in range(1, top + 1, 2)) * 0.8

    def noise(self, seconds, low, high):
        """Noise between two frequencies. Its end fits its beginning, so it can be looped."""
        n = int(seconds * RATE)
        spectrum = np.fft.rfft(self.random.normal(size=n))
        f = np.fft.rfftfreq(n, 1 / RATE)
        spectrum *= 1 / (1 + (low / np.maximum(f, 1e-3)) ** 4) / (1 + (f / high) ** 4)
        sound = np.fft.irfft(spectrum, n)
        return sound / np.abs(sound).max()

    def metal(self, seconds, base, partials, dull=1.0):
        """Something hard is struck: tones that do not belong together, the high ones gone first."""
        t = np.arange(int(seconds * RATE)) / RATE
        sound = np.zeros(len(t))
        for i, ratio in enumerate(partials):
            f = base * ratio * self.random.uniform(0.985, 1.015)
            if f < 16000:
                sound += np.sin(TAU * f * t + self.random.uniform(0, TAU)) * np.exp(-t * (9 + 7 * i) * dull) / (1 + 0.45 * i)
        return sound / max(1e-9, np.abs(sound).max())


PLATE = (1, 1.48, 2.11, 2.76, 3.9, 5.23, 6.8)
HOLLOW = (1, 1.83, 2.41, 3.37, 4.6)


def fade(sound, attack=0.004, release=0.02, power=1.0):
    """Begins and ends in silence."""
    n = len(sound)
    a, r = min(n, max(1, int(attack * RATE))), min(n, max(1, int(release * RATE)))
    envelope = np.ones(n)
    envelope[:a] = np.linspace(0, 1, a) ** power
    envelope[n - r:] *= np.linspace(1, 0, r) ** power
    return sound * envelope


def decay(sound, speed):
    return fade(sound * np.exp(-np.arange(len(sound)) / RATE * speed), 0.002, 0.01)


def echo(wave, delay, gain, times=3):
    """A little room."""
    out = wave.copy()
    for i in range(1, times + 1):
        d = int(delay * i * (1 + 0.13 * i) * RATE)
        if d < len(out):
            out[d:] += wave[:-d] * gain ** i
    return out


def servo(track, seconds, low, high, rough=0.25):
    """A small motor that runs up and stops: a whine with the grit of its gears."""
    half = seconds / 2
    up = np.concatenate([track.tone(half, (low, high), "saw"), track.tone(half, (high, low * 1.15), "saw")])
    grit = track.noise(len(up) / RATE, high * 1.5, high * 4)[:len(up)]
    return fade(up * 0.6 + up * grit * rough * 2 + grit * rough * 0.4, 0.03, 0.06)


SOUNDS = {}


def sound(name, seconds, peak=0.7, variants=1, loop=False):
    """Registers a sound. The function gets a Track and the number of the variant."""
    def register(make):
        SOUNDS[name] = (make, seconds, peak, variants, loop)
        return make
    return register


# --- Robots ---

@sound("brad_step", 0.32, 0.55, variants=4)
def brad_step(t, i):
    t.add(decay(t.metal(0.2, 310 + 25 * i, PLATE, 2.2), 14), 0.02, 0.5)
    t.add(decay(t.noise(0.08, 200, 1500), 45), 0.02, 0.7)
    t.add(servo(t, 0.16, 520 + 40 * i, 900 + 60 * i), 0.09, 0.13)


@sound("brad_x_step", 0.45, 0.75, variants=4)
def brad_x_step(t, i):
    t.add(decay(t.tone(0.2, (95 - 4 * i, 48)), 17), 0.01, 0.9)
    t.add(decay(t.metal(0.35, 178 + 14 * i, PLATE, 1.6), 9), 0.015, 0.5)
    t.add(decay(t.noise(0.1, 120, 900), 32), 0.01, 0.8)
    t.add(servo(t, 0.22, 300 + 20 * i, 560 + 35 * i), 0.13, 0.14)


@sound("robot_servo", 0.8, 0.4, variants=3)
def robot_servo(t, i):
    t.add(servo(t, 0.3 + 0.06 * i, 360 + 70 * i, 760 + 110 * i), 0.02, 0.8)
    t.add(servo(t, 0.2, 420, 640 + 90 * i), 0.44, 0.5)
    t.add(decay(t.metal(0.06, 1900, HOLLOW, 3), 40), 0.66, 0.4)


@sound("robot_alert", 1.15, 0.85)
def robot_alert(t, i):
    """A growl from a machine, with two warning tones on top."""
    growl = t.tone(0.95, (72, 118), "saw", 0.05, 23) * (0.65 + 0.35 * np.sin(TAU * 31 * np.arange(int(0.95 * RATE)) / RATE))
    t.add(fade(growl, 0.06, 0.4), 0, 0.9)
    t.add(fade(t.noise(0.95, 150, 1100) * np.abs(growl), 0.06, 0.4), 0, 0.9)
    for at, f in ((0.08, 740), (0.3, 988)):
        t.add(fade(t.tone(0.17, f, "square"), 0.005, 0.06), at, 0.2)
    t.wave = echo(t.wave, 0.06, 0.25)


@sound("robot_hurt", 0.4, 0.8, variants=3)
def robot_hurt(t, i):
    t.add(decay(t.metal(0.38, 420 + 70 * i, PLATE, 0.9), 9), 0, 0.8)
    t.add(decay(t.noise(0.1, 900, 7000), 40), 0, 0.5)
    t.add(fade(t.tone(0.14, (1500 + 200 * i, 420), "saw"), 0.004, 0.05), 0.05, 0.2)


@sound("robot_destroyed", 1.8, 0.9)
def robot_destroyed(t, i):
    t.add(decay(t.noise(0.7, 40, 1400), 6), 0, 0.9)
    t.add(fade(t.tone(1.4, (520, 38), "saw", 0.03, 17), 0.01, 0.5), 0.05, 0.55)
    for at in (0, 0.22, 0.41, 0.73, 0.98):
        t.add(decay(t.metal(0.5, t.random.uniform(190, 520), PLATE), 7), at, 0.4)


@sound("robot_power_down", 1.1, 0.6)
def robot_power_down(t, i):
    t.add(fade(t.tone(1.0, (640, 55), "saw"), 0.01, 0.35), 0, 0.6)
    t.add(fade(t.tone(1.0, (960, 82)), 0.01, 0.4), 0, 0.4)
    t.add(decay(t.metal(0.1, 260, HOLLOW, 2), 25), 0.95, 0.5)


@sound("robot_power_up", 0.9, 0.55)
def robot_power_up(t, i):
    t.add(fade(t.tone(0.7, (70, 560), "saw"), 0.08, 0.2), 0, 0.45)
    for k, f in enumerate((660, 880, 1320)):
        t.add(fade(t.tone(0.12, f), 0.005, 0.07), 0.48 + 0.1 * k, 0.4)


@sound("robot_dock", 0.75, 0.7)
def robot_dock(t, i):
    t.add(decay(t.metal(0.3, 235, HOLLOW, 1.4), 12), 0.02, 0.8)
    t.add(decay(t.noise(0.12, 90, 700), 26), 0.02, 0.8)
    t.add(servo(t, 0.22, 240, 420), 0.16, 0.25)
    t.add(decay(t.metal(0.15, 700, HOLLOW, 2), 22), 0.4, 0.45)
    t.add(fade(t.noise(0.2, 2500, 9000) * np.sign(t.noise(0.2, 20, 60)), 0.002, 0.15), 0.42, 0.2)


@sound("robot_charging", 2.0, 0.3, loop=True)
def robot_charging(t, i):
    n = np.arange(len(t.wave)) / RATE
    pulse = 0.75 + 0.25 * np.sin(TAU * 1.0 * n)
    for f, g in ((100, 0.8), (200, 0.5), (300, 0.22), (600, 0.1), (1200, 0.05)):
        t.add(np.sin(TAU * f * n), 0, g)
    t.wave *= pulse
    t.add(t.noise(2.0, 3000, 8000), 0, 0.05)


# --- EMP ---

@sound("emp_charge", 1.2, 0.75)
def emp_charge(t, i):
    n = int(1.15 * RATE)
    rise = np.linspace(0, 1, n) ** 1.7
    t.add(t.tone(1.15, (130, 1500), "saw", 0.02, 28) * rise, 0, 0.5)
    t.add(t.tone(1.15, (260, 3100)) * rise, 0, 0.3)
    crackle = t.noise(1.15, 2000, 11000) * (t.random.random(n) < 0.012)
    t.add(np.convolve(crackle, np.exp(-np.arange(300) / 45), "same") * rise, 0, 1.3)
    t.wave = fade(t.wave, 0.03, 0.03)


@sound("emp_fire", 1.0, 0.9)
def emp_fire(t, i):
    t.add(decay(t.tone(0.5, (1500, 60), "saw"), 7), 0, 0.7)
    t.add(decay(t.tone(0.6, (150, 34)), 6), 0, 1.0)
    t.add(decay(t.noise(0.4, 500, 8000), 13), 0, 0.6)
    t.wave = echo(t.wave, 0.09, 0.32)


@sound("emp_hit", 1.0, 0.9, variants=2)
def emp_hit(t, i):
    n = int(0.9 * RATE)
    gate = np.repeat(t.random.random(n // 260 + 1) > 0.45, 260)[:n]
    t.add(decay(t.noise(0.9, 1200, 12000) * gate, 5), 0, 0.9)
    t.add(decay(t.tone(0.9, 118 + 9 * i, "saw", 0.2, 47) * gate, 5), 0, 0.6)
    t.add(decay(t.tone(0.3, (190, 40)), 11), 0, 1.0)


# --- Drones ---

@sound("drone_rotors", 2.0, 0.42, loop=True)
def drone_rotors(t, i):
    """Four rotors that are never quite as fast as each other. Whole numbers of turns make it loop."""
    n = np.arange(len(t.wave)) / RATE
    for blade in (92, 93.5, 95, 97.5):
        for k in range(1, 9):
            t.add(np.sin(TAU * blade * k * n + t.random.uniform(0, TAU)), 0, 0.3 / k ** 0.9)
    t.add(t.noise(2.0, 500, 3800) * (0.7 + 0.3 * np.sin(TAU * 95 * n)), 0, 0.8)


@sound("barrier_on", 0.9, 0.7)
def barrier_on(t, i):
    t.add(fade(t.tone(0.8, (110, 440), "saw", 0.03, 40), 0.01, 0.3), 0, 0.6)
    t.add(decay(t.noise(0.3, 1500, 9000), 12), 0, 0.5)
    t.add(fade(t.tone(0.6, (660, 880)), 0.05, 0.3), 0.2, 0.25)


@sound("barrier_off", 0.7, 0.6)
def barrier_off(t, i):
    t.add(fade(t.tone(0.6, (420, 70), "saw", 0.03, 40), 0.005, 0.25), 0, 0.6)
    t.add(decay(t.noise(0.25, 1200, 7000), 15), 0.05, 0.3)


@sound("barrier_hum", 2.0, 0.35, loop=True)
def barrier_hum(t, i):
    n = np.arange(len(t.wave)) / RATE
    for f, g in ((110, 0.7), (110.5, 0.7), (220, 0.4), (331, 0.25), (660, 0.12)):
        t.add(np.sin(TAU * f * n + 0.6 * np.sin(TAU * 7 * n)), 0, g)
    t.add(t.noise(2.0, 2500, 9000) * (0.5 + 0.5 * np.sin(TAU * 14 * n)) ** 3, 0, 0.35)


@sound("gas", 1.3, 0.5)
def gas(t, i):
    t.add(fade(t.noise(1.25, 1800, 9000), 0.05, 0.6), 0, 0.8)
    t.add(fade(t.noise(1.25, 300, 900), 0.1, 0.7), 0, 0.3)
    t.add(decay(t.metal(0.06, 1400, HOLLOW, 3), 40), 0, 0.4)


# --- Transporter ---

@sound("truck_motor", 2.0, 0.5, loop=True)
def truck_motor(t, i):
    n = np.arange(len(t.wave)) / RATE
    for f, g in ((43, 0.9), (86, 0.8), (129.5, 0.4), (172, 0.35), (516, 0.12), (1032, 0.07)):
        t.add(np.sin(TAU * f * n + 0.4 * np.sin(TAU * 5 * n)), 0, g)
    t.add(t.noise(2.0, 60, 500) * (0.75 + 0.25 * np.sin(TAU * 21.5 * n)), 0, 1.0)


@sound("winch_start", 0.8, 0.75)
def winch_start(t, i):
    t.add(decay(t.metal(0.35, 150, HOLLOW, 1.1), 9), 0, 0.9)
    t.add(servo(t, 0.7, 120, 260, 0.5), 0.08, 0.6)


@sound("winch_chain", 0.45, 0.55, variants=3)
def winch_chain(t, i):
    for k in range(4):
        t.add(decay(t.metal(0.12, 640 + t.random.uniform(-90, 160), PLATE, 1.8), 26), 0.02 + 0.1 * k + t.random.uniform(0, 0.02), 0.6)
    t.add(fade(t.noise(0.43, 100, 500), 0.03, 0.1), 0, 0.3)


@sound("winch_stop", 0.8, 0.8)
def winch_stop(t, i):
    t.add(servo(t, 0.35, 150, 230, 0.5), 0, 0.5)
    t.add(decay(t.metal(0.5, 118, HOLLOW), 7), 0.28, 1.0)
    t.add(decay(t.noise(0.2, 50, 500), 18), 0.28, 0.9)


# --- Doors, gates and elevators ---

def slide(t, seconds, low, high, weight):
    """Bolts, a motor that pulls something heavy along a rail, and the stop at the end."""
    t.add(decay(t.metal(0.25, 260 / weight, HOLLOW, 1.4), 14), 0, 0.7)
    run = seconds - 0.35
    t.add(fade(t.tone(run, (low, high), "saw", 0.01, 9), 0.08, 0.12), 0.12, 0.22)
    t.add(fade(t.noise(run, 90 / weight, 700 / weight), 0.1, 0.15), 0.12, 0.75)
    t.add(decay(t.tone(0.25, (120 / weight, 45)), 13), seconds - 0.28, 0.9)
    t.add(decay(t.metal(0.27, 190 / weight, PLATE, 1.5), 13), seconds - 0.28, 0.5)


@sound("door_open", 1.0, 0.65)
def door_open(t, i):
    t.add(fade(t.noise(0.35, 1500, 8000), 0.01, 0.25), 0.02, 0.35)
    slide(t, 1.0, 150, 240, 1.0)


@sound("door_close", 1.0, 0.65)
def door_close(t, i):
    slide(t, 1.0, 240, 140, 1.0)


@sound("gate_open", 2.6, 0.9)
def gate_open(t, i):
    for at in (0, 0.18):
        t.add(decay(t.metal(0.6, 92, HOLLOW, 0.8), 5), at, 0.6)
    slide(t, 2.6, 58, 88, 2.0)
    t.wave = echo(t.wave, 0.11, 0.3)


@sound("gate_close", 2.6, 0.95)
def gate_close(t, i):
    slide(t, 2.4, 88, 52, 2.0)
    t.add(decay(t.tone(0.4, (75, 28)), 8), 2.1, 1.0)
    t.wave = echo(t.wave, 0.11, 0.3)


@sound("elevator_run", 2.0, 0.4, loop=True)
def elevator_run(t, i):
    n = np.arange(len(t.wave)) / RATE
    for f, g in ((60, 0.7), (120, 0.6), (180.5, 0.25), (360, 0.16), (725, 0.06)):
        t.add(np.sin(TAU * f * n), 0, g)
    t.add(t.noise(2.0, 80, 600), 0, 0.5)


@sound("elevator_arrive", 1.3, 0.55)
def elevator_arrive(t, i):
    for at, f in ((0, 784), (0.22, 587)):
        for k, g in ((1, 0.6), (2.01, 0.2), (3.02, 0.08)):
            t.add(decay(t.tone(1.0, f * k), 5 * k), at, g)


# --- Facility ---

@sound("siren", 2.0, 0.8)
def siren(t, i):
    """Rises and falls once. Panels and lamps play it again and again."""
    n = np.arange(len(t.wave)) / RATE
    f = 440 + 230 * np.sin(np.pi * np.clip(n / 1.85, 0, 1))
    phase = TAU * np.cumsum(f) / RATE
    wave = sum(np.sin(phase * k) / k for k in (1, 3, 5, 7)) * 0.7 + np.sin(phase / 2) * 0.35
    t.add(fade(wave, 0.08, 0.25))
    t.wave = echo(t.wave, 0.13, 0.28)


@sound("denied", 0.45, 0.5)
def denied(t, i):
    for at in (0, 0.18):
        t.add(fade(t.tone(0.14, 155, "square"), 0.004, 0.03), at, 0.6)


@sound("tool_mark", 0.12, 0.4)
def tool_mark(t, i):
    t.add(decay(t.tone(0.1, 1250), 35), 0, 0.7)
    t.add(decay(t.noise(0.03, 2000, 9000), 90), 0, 0.4)


@sound("tool_done", 0.5, 0.5)
def tool_done(t, i):
    for k, f in enumerate((880, 1175, 1760)):
        t.add(decay(t.tone(0.3, f), 14), 0.08 * k, 0.5)


@sound("scan_tick", 0.1, 0.35)
def scan_tick(t, i):
    t.add(decay(t.tone(0.09, (1900, 2300)), 45), 0, 0.7)


@sound("scan_done", 0.7, 0.5)
def scan_done(t, i):
    t.add(fade(t.tone(0.3, (900, 1800), "sine"), 0.01, 0.1), 0, 0.4)
    t.add(decay(t.tone(0.4, 1800), 11), 0.25, 0.6)
    t.add(decay(t.tone(0.4, 2700), 13), 0.25, 0.2)


@sound("implant", 0.6, 0.6)
def implant(t, i):
    t.add(fade(t.noise(0.08, 1500, 9000), 0.002, 0.06), 0, 0.7)
    t.add(decay(t.metal(0.08, 900, HOLLOW, 2), 35), 0.05, 0.5)
    for k in range(2):
        t.add(fade(t.tone(0.08, 1480), 0.004, 0.03), 0.25 + 0.14 * k, 0.35)


@sound("inject", 0.45, 0.55)
def inject(t, i):
    t.add(decay(t.metal(0.05, 1500, HOLLOW, 3), 50), 0, 0.5)
    t.add(fade(t.noise(0.35, 2500, 10000), 0.01, 0.25), 0.03, 0.5)


@sound("console_on", 0.6, 0.45)
def console_on(t, i):
    t.add(fade(t.tone(0.45, (180, 360)), 0.05, 0.25), 0, 0.4)
    for k, f in enumerate((990, 1485)):
        t.add(decay(t.tone(0.2, f), 18), 0.1 + 0.09 * k, 0.4)


@sound("treatment", 0.9, 0.4, variants=2)
def treatment(t, i):
    t.add(servo(t, 0.4, 300 + 60 * i, 520 + 80 * i), 0, 0.6)
    t.add(fade(t.noise(0.3, 3000, 9000), 0.01, 0.2), 0.42, 0.35)
    t.add(decay(t.tone(0.15, 1320), 20), 0.7, 0.3)


@sound("dome_wind", 6.0, 0.6, loop=True)
def dome_wind(t, i):
    n = np.arange(len(t.wave)) / RATE
    for low, high, turns, g in ((90, 260, 1, 1.0), (260, 620, 2, 0.7), (700, 1300, 3, 0.3)):
        t.add(t.noise(6.0, low, high) * (0.6 + 0.4 * np.sin(TAU * turns / 6 * n + turns)), 0, g)


@sound("cargo", 0.6, 0.6, variants=2)
def cargo(t, i):
    t.add(fade(t.noise(0.25, 300, 2200), 0.02, 0.15), 0, 0.45)
    t.add(decay(t.metal(0.3, 170 + 30 * i, HOLLOW, 1.6), 14), 0.22, 0.8)
    t.add(decay(t.noise(0.2, 60, 260), 22), 0.22, 0.9)


@sound("eat", 1.6, 0.6, variants=2)
def eat(t, i):
    for k in range(5):
        at = 0.05 + 0.29 * k + t.random.uniform(-0.03, 0.03)
        t.add(decay(t.noise(0.18, 180, 900), 20), at, 0.9)
        for _ in range(4):
            t.add(decay(t.noise(0.05, 900, 4200), 60), at + t.random.uniform(0, 0.12), 0.45)


@sound("drink", 1.6, 0.5, variants=2)
def drink(t, i):
    for k in range(5):
        at = 0.05 + 0.3 * k
        t.add(fade(t.noise(0.16, 700, 3200), 0.02, 0.1), at, 0.5)
        t.add(decay(t.tone(0.12, (260 + 40 * i, 620)), 16), at + 0.08, 0.6)


@sound("plane_engine", 2.0, 0.7, loop=True)
def plane_engine(t, i):
    n = np.arange(len(t.wave)) / RATE
    # Two engines a little apart, so they beat against each other once per loop.
    for f, g in ((56, 1.0), (56.5, 0.9), (112, 0.5), (113, 0.45), (168, 0.25)):
        t.add(t.tone(2.0, f, "saw"), 0, 0.5 * g)
    t.add(t.noise(2.0, 90, 900) * (0.6 + 0.4 * np.sin(TAU * 28 * n)), 0, 0.8)
    t.add(t.noise(2.0, 900, 4000), 0, 0.12)


@sound("plane_hatch", 1.2, 0.6)
def plane_hatch(t, i):
    t.add(servo(t, 0.9, 190, 320), 0, 0.6)
    t.add(fade(t.noise(0.35, 2000, 8000), 0.01, 0.25), 0, 0.3)
    t.add(decay(t.metal(0.3, 150, PLATE, 1.4), 12), 0.86, 0.8)


@sound("generator", 2.4, 0.5)
def generator(t, i):
    n = np.arange(len(t.wave)) / RATE
    hum = 0.5 * t.tone(2.4, 50, "saw") + 0.35 * t.tone(2.4, 75, "saw") + 0.5 * t.noise(2.4, 60, 500) * (0.6 + 0.4 * np.sin(TAU * 12.5 * n))
    t.add(fade(hum, 0.4, 0.4), 0)  # One fades out while the next fades in.


@sound("power_down", 2.0, 0.75)
def power_down(t, i):
    t.add(decay(t.metal(0.3, 90, PLATE, 1.2), 12), 0, 0.8)
    t.add(fade(t.tone(1.8, (220, 28), "saw"), 0.01, 0.9), 0.05, 0.6)
    t.add(fade(t.noise(1.4, 80, 500), 0.02, 1.2), 0.05, 0.4)


@sound("power_up", 1.8, 0.7)
def power_up(t, i):
    t.add(decay(t.metal(0.3, 120, PLATE, 1.2), 14), 0, 0.7)
    t.add(fade(t.tone(1.5, (40, 200), "saw"), 0.3, 0.5), 0.1, 0.5)
    t.add(decay(t.tone(0.5, 880), 7), 1.1, 0.25)


# --- Vehicles ---

def firing(t, beat, seconds, low, high, rough):
    """Cylinders one after the other, none quite like the last. A whole number of turns, so it loops."""
    strokes = int(beat * seconds)
    strength = 1 + rough * t.random.normal(size=strokes)
    for k in range(strokes):
        n = int(RATE / beat * 1.8)
        s = np.arange(n) / RATE
        pulse = strength[k] * np.sin(TAU * low * s) * np.exp(-s * beat * 2.2) + 0.35 * strength[k] * np.sin(TAU * high * s) * np.exp(-s * beat * 4)
        at = int(k * RATE / beat)
        index = (at + np.arange(n)) % len(t.wave)
        t.wave[index] += pulse


@sound("vehicle_engine", 2.0, 0.55, loop=True)
def vehicle_engine(t, i):
    firing(t, 56, 2.0, 62, 170, 0.12)
    n = np.arange(len(t.wave)) / RATE
    t.add(np.sin(TAU * 28 * n) + 0.5 * np.sin(TAU * 56 * n), 0, 0.5)
    t.add(t.noise(2.0, 120, 1400) * (0.7 + 0.3 * np.sin(TAU * 28 * n)), 0, 0.35)


@sound("vehicle_electric", 2.0, 0.4, loop=True)
def vehicle_electric(t, i):
    n = np.arange(len(t.wave)) / RATE
    for f, g in ((90, 0.5), (180, 0.35), (420, 0.22), (840, 0.16), (1260, 0.06)):
        t.add(np.cos(TAU * f * n + 0.3 * np.sin(TAU * 3 * n)), 0, g)
    t.add(t.noise(2.0, 200, 1800), 0, 0.3)


@sound("vehicle_sled", 2.0, 0.5, loop=True)
def vehicle_sled(t, i):
    firing(t, 98, 2.0, 130, 390, 0.16)
    n = np.arange(len(t.wave)) / RATE
    t.add(t.noise(2.0, 500, 4200) * (0.6 + 0.4 * np.sin(TAU * 49 * n)), 0, 0.4)


@sound("vehicle_tracks", 2.0, 0.55, loop=True)
def vehicle_tracks(t, i):
    firing(t, 34, 2.0, 48, 130, 0.1)
    for k in range(16):
        clank = decay(t.metal(0.09, t.random.uniform(260, 420), PLATE, 1.5), 50)
        index = (int(k * RATE / 8) + np.arange(len(clank))) % len(t.wave)
        t.wave[index] += 0.3 * clank
    t.add(t.noise(2.0, 80, 700), 0, 0.5)


@sound("vehicle_horn", 0.7, 0.75)
def vehicle_horn(t, i):
    for f, g in ((349, 0.6), (440, 0.6), (698, 0.15)):
        t.add(fade(t.tone(0.62, f, "square", 0.004, 7), 0.015, 0.08), 0, g)


@sound("vehicle_door", 0.45, 0.6)
def vehicle_door(t, i):
    t.add(decay(t.noise(0.25, 60, 480), 20), 0.02, 1.0)
    t.add(decay(t.metal(0.2, 130, PLATE, 1.6), 24), 0.02, 0.6)
    t.add(decay(t.metal(0.08, 900, HOLLOW, 2), 60), 0.07, 0.2)


@sound("vehicle_bump", 0.6, 0.8)
def vehicle_bump(t, i):
    t.add(decay(t.noise(0.35, 50, 700), 13), 0, 1.0)
    t.add(decay(t.metal(0.5, 105, PLATE, 1.3), 10), 0.01, 0.8)
    t.add(decay(t.noise(0.3, 1500, 7000), 18), 0.03, 0.25)


# --- Behavior ---

@sound("post_call", 1.6, 0.75)
def post_call(t, i):
    """Two long whistles, the second one rising."""
    for at, f in ((0, (620, 640)), (0.6, (640, 980))):
        t.add(fade(t.tone(0.5, f, "sine", 0.006, 6), 0.04, 0.15), at, 0.8)
        t.add(fade(t.tone(0.5, (f[0] * 2, f[1] * 2), "sine", 0.006, 6), 0.04, 0.15), at, 0.18)
    t.wave = echo(t.wave, 0.17, 0.3)


@sound("post_play", 0.9, 0.6)
def post_play(t, i):
    for k, f in enumerate((784, 988, 1175, 988, 1568)):
        t.add(decay(t.tone(0.22, f), 11), 0.12 * k, 0.6)
        t.add(decay(t.tone(0.16, f * 2), 16), 0.12 * k, 0.2)


@sound("gate_bang", 1.1, 0.9, variants=2)
def gate_bang(t, i):
    t.add(decay(t.noise(0.4, 40, 520), 11), 0, 1.0)
    t.add(decay(t.metal(1.0, 82 + 14 * i, PLATE, 0.9), 5), 0.01, 1.0)
    t.add(decay(t.metal(0.5, 240, HOLLOW, 1.4), 9), 0.03, 0.35)


def main(wanted):
    folder = ASSETS / "sounds"
    folder.mkdir(exist_ok=True)
    listing = {}
    print(f"{'sound':20}{'s':>5}{'peak':>6}{'rms dB':>8}{'seam':>7}")
    for name, (make, seconds, peak, variants, loop) in sorted(SOUNDS.items()):
        files = [f"{name}_{i + 1}" if variants > 1 else name for i in range(variants)]
        listing[name] = {"subtitle": f"subtitles.mantahcorp.{name}", "sounds": [f"mantahcorp:{file}" for file in files]}
        for i, file in enumerate(files):
            if wanted and name not in wanted:
                continue
            track = Track(file, seconds)
            make(track, i)
            wave = np.tanh(track.wave / np.abs(track.wave).max() * 1.2)
            wave = wave / np.abs(wave).max() * peak
            if not loop:
                wave = fade(wave, 0.001, 0.02)
            data = (wave * 32767).astype("<i2").tobytes()
            subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-f", "s16le", "-ar", str(RATE), "-ac", "1", "-i", "-", "-map_metadata", "-1", "-fflags", "+bitexact",
                            "-flags:a", "+bitexact", "-c:a", "libvorbis", "-q:a", "3", str(folder / f"{file}.ogg")], input=data, check=True)
            # What the game will play: does it clip, how loud is it, and does a loop jump at its seam?
            back = np.frombuffer(subprocess.run(["ffmpeg", "-loglevel", "error", "-i", str(folder / f"{file}.ogg"), "-f", "s16le", "-"], capture_output=True, check=True).stdout, "<i2") / 32768
            jump = abs(back[0] - back[-1]) / max(1e-9, np.abs(np.diff(back)).max()) if loop else 0
            print(f"{file:20}{len(back) / RATE:5.2f}{np.abs(back).max():6.2f}{20 * np.log10(np.sqrt((back ** 2).mean())):8.1f}{jump:7.2f}")
            assert abs(len(back) - len(wave)) <= (0 if loop else 2048) and np.abs(back).max() < 0.999 and jump <= 1.0, file
    (ASSETS / "sounds.json").write_text(json.dumps(listing, indent=2) + "\n")


if __name__ == "__main__":
    main(set(sys.argv[1:]))
