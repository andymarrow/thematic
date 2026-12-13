"""Original music for the "8% battery" reel, synthesised (nothing sampled, nothing licensed).
120 BPM in C major, bars on odd seconds (-1, 1, 3, 5 ...):
  0-3    low battery: a slow, sleepy music box
  3      plug in: the groove drops (marimba chords, plucked bass, soft kick, shaker)
  8.5-9  a breath of silence before the shake
  11     the walk home: light pizzicato bass and ticks
  15     the end card: a warm final chord that rings to the end
Writes music.wav (48 kHz stereo) next to this file.
"""
import os
import numpy as np

SR = 48000
DUR = 18.0
BEAT = 0.5
T0 = -1.0                     # a downbeat
rng = np.random.default_rng(3)
out = np.zeros((int(DUR * SR), 2), np.float32)


def hz(m):
    return 440.0 * 2 ** ((m - 69) / 12)


def add(sig, t, gain=1.0, pan=0.0):
    i = int(t * SR)
    if i >= len(out) or i + len(sig) <= 0:
        return
    if i < 0:
        sig, i = sig[-i:], 0
    sig = sig[: len(out) - i]
    out[i:i + len(sig), 0] += sig * gain * np.sqrt(0.5 * (1 - pan))
    out[i:i + len(sig), 1] += sig * gain * np.sqrt(0.5 * (1 + pan))


def env(n, a=0.004, d=1.0):
    t = np.arange(n) / SR
    return np.minimum(1, t / a) * np.exp(-t / d)


def musicbox(m, dur=1.6):
    n = int(dur * SR); t = np.arange(n) / SR; f = hz(m)
    s = np.sin(2 * np.pi * f * t) + 0.35 * np.sin(2 * np.pi * f * 3.0 * t) * np.exp(-t / 0.15) + 0.2 * np.sin(2 * np.pi * f * 5.4 * t) * np.exp(-t / 0.06)
    return s * env(n, 0.002, 0.55)


def marimba(m, dur=0.9):
    n = int(dur * SR); t = np.arange(n) / SR; f = hz(m)
    s = np.sin(2 * np.pi * f * t) + 0.5 * np.sin(2 * np.pi * f * 4.0 * t) * np.exp(-t / 0.04)
    return s * env(n, 0.002, 0.28)


def pluck(m, dur=0.6, bright=0.5):
    f = hz(m); p = int(SR / f); n = int(dur * SR)
    buf = rng.uniform(-1, 1, p); y = np.zeros(n)
    for i in range(n):
        y[i] = buf[i % p]
        buf[i % p] = 0.5 * (buf[i % p] + buf[(i + 1) % p]) * (0.993 + 0.006 * bright)
    return y * env(n, 0.003, 0.35)


def kick():
    n = int(0.35 * SR); t = np.arange(n) / SR
    f = 50 + 70 * np.exp(-t / 0.04)
    return np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-t / 0.12)


def shaker():
    n = int(0.08 * SR); x = rng.normal(0, 1, n)
    x = np.diff(np.concatenate([[0], x]))           # brighter
    return x * env(n, 0.01, 0.025)


def pad(ms, dur):
    n = int(dur * SR); t = np.arange(n) / SR
    s = sum(np.sin(2 * np.pi * hz(m) * t + k) for k, m in enumerate(ms)) / len(ms)
    a = np.minimum(1, t / 0.4) * np.minimum(1, (dur - t) / 0.6).clip(0, 1)
    return s * a


CHORDS = {"C": [60, 64, 67], "G": [55, 59, 62], "Am": [57, 60, 64], "F": [53, 57, 60]}
ROOT = {"C": 36, "G": 43, "Am": 45, "F": 41}


def bar_t(k):
    return T0 + 2.0 * k


# 0-3: sleepy music box, a falling line (tired), with a soft pad
for t, m in [(0.05, 76), (0.55, 74), (1.05, 72), (1.55, 67), (2.05, 69), (2.55, 67)]:
    add(musicbox(m), t, 0.22, pan=0.2)
add(pad([60, 64, 67], 3.0), 0.0, 0.05)

# 3-8.5: the groove, C G Am F
prog = ["C", "G", "Am", "F", "C"]
for b, ch in enumerate(prog[:3]):
    t0 = 3.0 + 2.0 * b
    for beat in range(4):
        tb = t0 + beat * BEAT
        if tb >= 8.5:
            break
        if beat in (0, 2):
            add(kick(), tb, 0.55)
        add(pluck(ROOT[ch] + (12 if beat == 3 else 0), 0.45), tb, 0.35)
        for half in (0, 0.25):
            if tb + half < 8.5:
                add(shaker(), tb + half, 0.07 if half else 0.045, pan=0.4)
        # marimba arpeggio, up the chord
        notes = CHORDS[ch] + [CHORDS[ch][0] + 12]
        add(marimba(notes[beat] + 12), tb + 0.25, 0.16, pan=-0.3)
        if beat == 0:
            for k, m in enumerate(CHORDS[ch]):
                add(marimba(m + 12, 1.2), tb + k * 0.012, 0.11, pan=-0.1)
    add(pad(CHORDS[ch], 2.0), t0, 0.035)
# a little sparkle on the drop
for k, m in enumerate([72, 76, 79, 84]):
    add(musicbox(m, 1.0), 3.02 + k * 0.07, 0.12, pan=0.3)

# 11-15: the walk home, pizzicato steps and ticks (tiptoe)
walk = [(36, 0), (43, 1), (45, 2), (43, 3), (41, 4), (48, 5), (43, 6), (36, 7)]
for m, k in walk:
    tb = 11.0 + k * BEAT
    add(pluck(m + 12, 0.3, 0.9), tb, 0.45)
    add(marimba(m + 36, 0.4), tb + 0.25, 0.07, pan=0.35)
    if k % 2 == 0:
        add(kick(), tb, 0.3)
add(pad([57, 60, 64], 2.0), 11.0, 0.03)
add(pad([53, 57, 60], 2.0), 13.0, 0.03)

# 15: the end chord, warm and ringing
for k, m in enumerate([48, 55, 60, 64, 67, 72]):
    add(marimba(m + 12, 2.5), 15.0 + k * 0.03, 0.12)
    add(musicbox(m + 12, 3.0), 15.0 + k * 0.05, 0.06, pan=(k - 2.5) / 4)
add(pad([60, 64, 67, 71], 3.0), 15.0, 0.06)
add(pluck(36, 1.5), 15.0, 0.4)

# a small room: convolve with a short decaying noise tail
ir_n = int(1.2 * SR); ir_t = np.arange(ir_n) / SR
for ch in range(2):
    ir = rng.normal(0, 1, ir_n) * np.exp(-ir_t / 0.35); ir[0] = 0
    wet = np.fft.irfft(np.fft.rfft(out[:, ch], len(out) + ir_n) * np.fft.rfft(ir, len(out) + ir_n))[: len(out)]
    out[:, ch] = out[:, ch] + wet / np.abs(ir).sum() * 6.0
out /= np.abs(out).max() / 0.8
fade = int(0.4 * SR)
out[-fade:] *= np.linspace(1, 0, fade)[:, None]

import soundfile as sf
sf.write(os.path.join(os.path.dirname(os.path.abspath(__file__)), "music.wav"), out, SR)
print("music.wav", len(out) / SR, "s")
