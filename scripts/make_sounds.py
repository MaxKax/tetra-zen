#!/usr/bin/env python3
"""Makes the sounds of the app from two recordings in scripts/samples (Kenney, CC0).

Usage: make_sounds.py [folder], default is app/res/raw. Needs numpy and ffmpeg.
"""
import os
import subprocess
import sys
import wave

import numpy as np

TARGET = os.path.abspath(sys.argv[1]) if len(sys.argv) > 1 else "app/res/raw"
os.chdir(os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
RATE = 22050


def load(name):
    command = ["ffmpeg", "-v", "error", "-i", f"scripts/samples/{name}.ogg"]
    command += ["-ac", "1", "-ar", str(RATE), "-f", "f32le", "-"]
    raw = subprocess.run(command, capture_output=True, check=True).stdout
    return np.frombuffer(raw, "<f4").astype(float)


def normalize(w):
    """Full level for every sound. Sounds.VOLUME alone decides how loud it is in the game."""
    return w * 0.9 / abs(w).max()


def muffle(w, cutoff=5000):
    f = np.fft.rfftfreq(len(w), 1 / RATE)
    return np.fft.irfft(np.fft.rfft(w) / (1 + (f / cutoff) ** 4), len(w))


def mix(*parts):
    """Each part is (start in seconds, sound)."""
    out = np.zeros(max(int(s * RATE) + len(w) for s, w in parts))
    for s, w in parts:
        out[int(s * RATE):int(s * RATE) + len(w)] += w
    return out


def trim(w):
    """Cuts the inaudible end with a short fade."""
    n = np.flatnonzero(abs(w) > 0.003 * abs(w).max())[-1] + 1
    fade = min(n, int(RATE * 0.02))
    w = w[:n].copy()
    w[n - fade:] *= np.linspace(1, 0, fade)
    return w


GLASS, GLASS_HZ = load("glass_001"), 1913
TAIL = int(0.9 * RATE)
NOISE = np.random.default_rng(1).normal(size=TAIL)
REVERB = muffle(NOISE * np.exp(-np.arange(TAIL) / RATE / 0.18), 3000)


def glass(f):
    """The glass recording at pitch f. Playing it slower makes it lower and longer."""
    y = np.interp(np.arange(0, len(GLASS) - 1, f / GLASS_HZ), np.arange(len(GLASS)), GLASS)
    y = np.concatenate([y, np.zeros(TAIL)])
    n = len(y) + TAIL
    wet = np.fft.irfft(np.fft.rfft(y, n) * np.fft.rfft(REVERB, n), n)[:len(y)]
    return normalize(muffle(y / abs(y).max() + 0.25 * wet / abs(wet).max()))


def melody(gap, *notes):
    """Notes one after the other, the last one is the loudest."""
    last = max(1, len(notes) - 1)
    return mix(*((i * gap, (0.75 + 0.25 * i / last) * glass(f)) for i, f in enumerate(notes)))


def pad(*notes):
    """Soft chord that swells instead of striking. Plays below the melody during back-to-back."""
    n = int(RATE * 1.5)
    t = np.arange(n) / RATE
    attack = np.sin(np.pi / 2 * np.minimum(1, t / 0.09)) ** 2
    release = np.minimum(1, (n - np.arange(n)) / (RATE * 0.2))
    tone = sum(np.sin(2 * np.pi * f * d * t) for f in notes for d in (0.998, 1.002))
    return attack * np.exp(-2.6 * t) * release * tone


# Phone speakers hardly play anything below 300 Hz.
# All notes are from the C major pentatonic scale, which rarely clashes with the music.
SCALE = [392, 440, 523.25, 587.33, 659.25, 783.99, 880, 1046.5, 1174.66, 1318.51, 1567.98, 1760]
G, A, C, D, E, G2, A2, C2 = SCALE[:8]

# Lines -> (gap, positions on the scale). Each step of a chain moves everything up one position,
# STEPS positions are an octave.
STEPS = 5
CLEARS = {1: (0.11, 2, 4), 2: (0.11, 2, 4, 5), 3: (0.10, 1, 2, 4, 5), 4: (0.10, 0, 2, 4, 5, 6)}

sounds = {
    "drop": muffle(np.concatenate([load("click_003"), np.zeros(RATE // 50)])),
    "chain": muffle(pad(C, G2), 2200),
    "perfect": melody(0.13, G, C, E, D, G2, E, A2, C2),
    "correct": melody(0.13, D, G2),
    "wrong": melody(0.16, C, A),
    "success": melody(0.13, G, C, D, G2, C2),
}
for lines, (gap, *positions) in CLEARS.items():
    for step in range(STEPS + 1):
        name = f"clear{lines}" + (f"_{step}" if step else "")
        sounds[name] = melody(gap, *(SCALE[p + step] for p in positions))

os.makedirs(TARGET, exist_ok=True)
for name, w in sounds.items():
    w = normalize(trim(w))
    with wave.open(os.path.join(TARGET, name + ".wav"), "wb") as f:
        f.setnchannels(1)
        f.setsampwidth(2)
        f.setframerate(RATE)
        f.writeframes((w * 32767).astype("<i2").tobytes())
