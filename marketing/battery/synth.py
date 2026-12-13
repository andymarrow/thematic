"""Tiny synth kit for Floofs reels: toy instruments and classic cartoon sounds, all made from maths.
Nothing is sampled, so there is nothing to license."""
import numpy as np
from scipy.signal import lfilter, butter, sosfilt

SR = 48000
rng = np.random.default_rng(5)


def hz(m):
    return 440.0 * 2 ** ((m - 69) / 12)


def tt(dur):
    return np.arange(int(dur * SR)) / SR


def env(n, a=0.003, d=0.5):
    t = np.arange(n) / SR
    return np.minimum(1, t / a) * np.exp(-t / d)


class Track:
    def __init__(self, dur):
        self.a = np.zeros((int(dur * SR), 2), np.float32)

    def add(self, sig, t, gain=1.0, pan=0.0):
        a = self.a
        i = int(round(t * SR))
        if i >= len(a) or i + len(sig) <= 0:
            return
        if i < 0:
            sig, i = sig[-i:], 0
        sig = sig[: len(a) - i]
        a[i:i + len(sig), 0] += sig * gain * np.sqrt(0.5 * (1 - pan))
        a[i:i + len(sig), 1] += sig * gain * np.sqrt(0.5 * (1 + pan))

    def room(self, size=0.3, wet=0.18):
        n = int(size * 4 * SR); t = np.arange(n) / SR
        for ch in range(2):
            ir = rng.normal(0, 1, n) * np.exp(-t / size); ir[: int(0.012 * SR)] = 0
            ir /= np.sqrt((ir ** 2).sum())
            L = len(self.a) + n
            w = np.fft.irfft(np.fft.rfft(self.a[:, ch], L) * np.fft.rfft(ir, L))[: len(self.a)]
            self.a[:, ch] += w * wet

    def norm(self, peak=0.85):
        self.a /= max(1e-9, np.abs(self.a).max()) / peak
        return self.a


# ------------------------------------------------------------------ instruments
def string(m, dur=0.9, bright=0.6, decay=0.996):
    """Karplus-Strong plucked string (ukulele, pizzicato bass)."""
    f = hz(m); p = SR / f; P = int(p); frac = p - P
    n = int(dur * SR)
    x = np.zeros(n)
    burst = rng.uniform(-1, 1, P + 2)
    # brighter attack = less smoothing of the burst
    if bright < 1:
        burst = lfilter([bright, 1 - bright], [1], burst)
    x[: P + 2] = burst
    # y[n] = x[n] + decay * (average of y[n-P] and y[n-P-1]); the fraction tunes between them
    a = np.zeros(P + 2); a[0] = 1
    a[P] = -decay * (1 - frac * 0.5) * 0.5 - decay * 0.25 * (1 - frac)
    a[P + 1] = -decay - a[P]
    y = lfilter([1], a, x)
    y *= np.minimum(1, np.arange(n) / (0.002 * SR))
    y *= np.exp(-np.arange(n) / SR / (dur * 0.45))
    return y / (np.abs(y).max() + 1e-9)


def uke_chord(notes, t, track, down=True, gain=0.22, spread=0.014, pan=-0.15):
    order = notes if down else notes[::-1]
    for k, m in enumerate(order):
        track.add(string(m, 0.9, 0.55), t + k * spread, gain * (1.0 if down else 0.7) * (0.85 + 0.3 * rng.random()), pan)


def glock(m, dur=1.4):
    t = tt(dur); f = hz(m)
    s = (np.sin(2 * np.pi * f * t) * np.exp(-t / 0.6)
         + 0.35 * np.sin(2 * np.pi * f * 2.76 * t) * np.exp(-t / 0.18)
         + 0.18 * np.sin(2 * np.pi * f * 5.40 * t) * np.exp(-t / 0.07))
    return s * np.minimum(1, t / 0.0015)


def toy_piano(m, dur=0.8):
    t = tt(dur); f = hz(m)
    s = (np.sin(2 * np.pi * f * t) + 0.5 * np.sin(2 * np.pi * f * 1.004 * t)
         + 0.4 * np.sin(2 * np.pi * f * 3.9 * t) * np.exp(-t / 0.05)
         + 0.25 * np.sin(2 * np.pi * f * 2.0 * t) * np.exp(-t / 0.2))
    return s * env(len(t), 0.002, 0.32) / 1.6


def marimba(m, dur=0.8):
    t = tt(dur); f = hz(m)
    s = np.sin(2 * np.pi * f * t) + 0.45 * np.sin(2 * np.pi * f * 4.0 * t) * np.exp(-t / 0.03)
    return s * env(len(t), 0.002, 0.25)


def pizz(m, dur=0.35):
    return string(m, dur, 0.25, 0.992) * 0.9


def kick(g=1.0):
    t = tt(0.3); f = 48 + 75 * np.exp(-t / 0.035)
    return np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-t / 0.11) * g


_bp = butter(2, [900 / (SR / 2), 2600 / (SR / 2)], btype="band", output="sos")
_hp = butter(2, 6000 / (SR / 2), btype="high", output="sos")


def clap():
    n = int(0.18 * SR); x = rng.normal(0, 1, n)
    e = np.zeros(n); t = np.arange(n) / SR
    for k, d in enumerate([0, 0.009, 0.018]):
        e += (t >= d) * np.exp(-(t - d).clip(0) / (0.006 if k < 2 else 0.05))
    return sosfilt(_bp, x * e) * 2.2


def snap():
    n = int(0.05 * SR); x = rng.normal(0, 1, n)
    return sosfilt(_bp, x * env(n, 0.0005, 0.008)) * 2.5


def shaker():
    n = int(0.07 * SR)
    return sosfilt(_hp, rng.normal(0, 1, n) * env(n, 0.01, 0.02)) * 1.4


def pad(ms, dur):
    t = tt(dur)
    s = sum(np.sin(2 * np.pi * hz(m) * t + k) + 0.3 * np.sin(2 * np.pi * hz(m) * 2.003 * t) for k, m in enumerate(ms)) / len(ms)
    return s * np.minimum(1, t / 0.3) * np.clip((dur - t) / 0.5, 0, 1)


# ------------------------------------------------------------------ cartoon sounds
def boing(pitch=0.0, dur=0.45):
    """A spring: a tone that wobbles fast, the wobble dying away, sliding down a little."""
    t = tt(dur)
    base = 220 * 2 ** (pitch / 12) * (1 - 0.25 * t / dur)
    vib = 1 + 0.35 * np.sin(2 * np.pi * 26 * t) * np.exp(-t / 0.12)
    ph = 2 * np.pi * np.cumsum(base * vib) / SR
    s = np.sin(ph) + 0.25 * np.sin(2 * ph)
    return s * env(len(t), 0.002, 0.16)


def slide_whistle(f0, f1, dur, vib=True):
    t = tt(dur)
    f = f0 * (f1 / f0) ** (t / dur)
    if vib:
        f = f * (1 + 0.012 * np.sin(2 * np.pi * 6 * t))
    ph = 2 * np.pi * np.cumsum(f) / SR
    s = np.sin(ph) + 0.08 * rng.normal(0, 1, len(t))   # a breath of air
    return s * np.minimum(1, t / 0.03) * np.clip((dur - t) / 0.06, 0, 1)


def bonk(pitch=0.0):
    """A small woodblock knock: landing."""
    t = tt(0.18); f = 520 * 2 ** (pitch / 12)
    s = np.sin(2 * np.pi * f * t) * np.exp(-t / 0.03) + 0.5 * np.sin(2 * np.pi * f * 2.3 * t) * np.exp(-t / 0.012)
    return s


def beep(m, dur=0.12):
    t = tt(dur); f = hz(m)
    s = np.sign(np.sin(2 * np.pi * f * t)) * 0.3 + np.sin(2 * np.pi * f * t) * 0.7
    return s * np.minimum(1, t / 0.004) * np.clip((dur - t) / 0.02, 0, 1)


def power_up(dur=0.7):
    """Classic rising arpeggio sweep: charging!"""
    out = np.zeros(int(dur * SR) + SR // 2)
    for k, m in enumerate([60, 64, 67, 72, 76, 79, 84, 88]):
        g = glock(m, 0.5) * 0.6
        i = int(k * dur / 8 * SR)
        out[i:i + len(g)] += g[: len(out) - i]
    return out


def rattle(dur=0.6):
    t = tt(dur); n = len(t)
    clicks = (rng.random(n) < 0.004).astype(float)
    x = lfilter([1], [1, -0.6], clicks * rng.normal(0, 1, n))
    tone = np.sin(2 * np.pi * 180 * t + 3 * np.sin(2 * np.pi * 14 * t)) * 0.3
    return (sosfilt(_bp, x) * 3 + tone) * np.clip((dur - t) / 0.15, 0, 1) * np.minimum(1, t / 0.01)


def tweet(m=96, dur=0.09):
    t = tt(dur)
    f = hz(m) * (1 + 0.25 * np.sin(np.pi * t / dur))
    return np.sin(2 * np.pi * np.cumsum(f) / SR) * np.sin(np.pi * t / dur) ** 2


def ding(m=84):
    return glock(m, 1.2) + 0.5 * glock(m + 7, 1.2)


def pop(m=72):
    t = tt(0.12); f = hz(m) * (1 + 1.5 * np.exp(-t / 0.01))
    return np.sin(2 * np.pi * np.cumsum(f) / SR) * env(len(t), 0.001, 0.03)
