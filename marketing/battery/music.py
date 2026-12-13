"""Original music for the "8% battery" reel: playful, toy-box instruments, 120 BPM in C major.
Bars fall on odd seconds so the story lands on bar lines:
  0-3    low battery: a sleepy toy-piano line that winds down
  3      plug in: ukulele strums, pizzicato bass, claps, shaker, glockenspiel tune
  8.5-9  everything stops (uh-oh)
  9.2    the shake (sound effects only), 10-11 a dizzy little wobble
  11     the walk home: tiptoe bass and toy piano
  15     the end card: a rolled ukulele chord and a glockenspiel sparkle
Writes music.wav next to this file.
"""
import os
import numpy as np
from synth import Track, SR, uke_chord, glock, toy_piano, marimba, pizz, kick, clap, shaker, pad, hz

DUR = 18.0
B = 0.5          # a beat
E = 0.25         # an eighth
T = Track(DUR)
UKE = {"C": [67, 60, 64, 72], "Am": [69, 60, 64, 69], "F": [69, 60, 65, 69], "G": [67, 62, 67, 71], "G7": [67, 62, 65, 71]}
BASS = {"C": 36, "Am": 33, "F": 29, "G": 31, "G7": 31}

# ---- 0-3: sleepy, winding down (each note a touch flatter and slower, like a battery dying)
line = [(0.10, 79), (0.45, 76), (0.80, 72), (1.30, 74), (1.75, 71), (2.30, 67)]
for k, (t, m) in enumerate(line):
    sag = -0.18 * k          # semitones
    T.add(toy_piano(m + sag, 1.0), t, 0.30, 0.2)
T.add(pad([60, 64, 67], 2.9), 0.0, 0.05)
uke_chord(UKE["C"], 0.10, T, gain=0.10, spread=0.05)
uke_chord(UKE["G7"], 1.30, T, gain=0.09, spread=0.05)

# ---- 3-8.5: the groove
STRUM = [(0.0, True), (1.0, True), (1.5, False), (2.5, False), (3.0, True), (3.5, False)]   # D . D U . U D U
groove = ["C", "Am", "F", "G"]
MEL = [  # (beat offset in the bar, note) glockenspiel tune, C pentatonic
    [(0, 76), (0.5, 79), (1, 81), (1.5, 79), (2, 76), (3, 72), (3.5, 74)],
    [(0, 76), (1, 76), (1.5, 79), (2, 81), (2.5, 84), (3, 81), (3.5, 79)],
    [(0, 81), (0.5, 79), (1, 76), (1.5, 74), (2, 72), (2.5, 74), (3, 76)],
]
for b in range(3):
    t0 = 3.0 + 2.0 * b
    ch = groove[b] if b < 2 else "F"
    for off, down in STRUM:
        ch2 = "G" if (b == 2 and off >= 2) else ch
        tb = t0 + off * B
        if tb < 8.5:
            uke_chord(UKE[ch2], tb, T, down, gain=0.16)
    for beat in range(4):
        tb = t0 + beat * B
        if tb >= 8.5:
            break
        chb = "G" if (b == 2 and beat >= 2) else ch
        T.add(pizz(BASS[chb] + 12 + (7 if beat % 2 else 0)), tb, 0.55)
        if beat in (0, 2):
            T.add(kick(), tb, 0.5)
        if beat in (1, 3):
            T.add(clap(), tb, 0.22, 0.1)
        for h in (0, E):
            if tb + h < 8.5:
                T.add(shaker(), tb + h, 0.10 if h else 0.06, 0.45)
    for off, m in MEL[b]:
        tb = t0 + off * B
        if tb < 8.5:
            T.add(glock(m), tb, 0.22, -0.25)

# ---- 8.5: uh-oh (two toy-piano notes falling)
T.add(toy_piano(76, 0.6), 8.55, 0.32, 0.1)
T.add(toy_piano(71, 0.9), 8.80, 0.32, 0.1)

# ---- 10-11: dizzy wobble: a glockenspiel line that sways out of tune and back
for k in range(8):
    m = [79, 77, 79, 76, 77, 74, 76, 72][k]
    T.add(glock(m + 0.4 * np.sin(k * 1.7), 0.7), 10.0 + k * 0.125, 0.12, (-1) ** k * 0.5)

# ---- 11-15: tiptoe home
walk = ["F", "F", "G", "G"]
TIP = [[(0, 69), (1, 72), (2, 69), (3, 65)], [(0, 69), (1, 72), (2, 77), (3, 76)],
       [(0, 71), (1, 74), (2, 71), (3, 67)], [(0, 71), (1, 74), (2, 79), (2.5, 77), (3, 76), (3.5, 74)]]
for bar in range(2):
    t0 = 11.0 + 2.0 * bar
    ch = walk[bar * 2]
    for beat in range(4):
        tb = t0 + beat * B
        T.add(pizz(BASS[ch] + 12 + [0, 7, 12, 7][beat]), tb, 0.55)
        if beat in (1, 3):
            T.add(clap(), tb, 0.12, 0.1)
        T.add(shaker(), tb + E, 0.07, 0.45)
        uke_chord(UKE[ch if beat < 2 or bar == 0 else "G7"], tb + E, T, False, gain=0.08)
    for off, m in TIP[bar * 2] + [(o + 2, n) for o, n in TIP[bar * 2 + 1] if o + 2 < 4]:
        T.add(toy_piano(m, 0.5), t0 + off * B, 0.26, -0.2)

# ---- 15: ta-da
uke_chord([60, 64, 67, 72], 15.0, T, gain=0.30, spread=0.035)
uke_chord([60, 64, 67, 76], 15.5, T, gain=0.16, spread=0.02)
for k, m in enumerate([72, 76, 79, 84, 88, 91]):
    T.add(glock(m, 1.8), 15.0 + k * 0.07, 0.16, (k - 2.5) / 4)
T.add(pizz(36, 1.2), 15.0, 0.6)
T.add(kick(), 15.0, 0.5)
T.add(pad([60, 64, 67, 72], 3.0), 15.0, 0.06)

T.room(0.28, 0.16)
a = T.norm(0.85)
fade = int(0.5 * SR)
a[-fade:] *= np.linspace(1, 0, fade)[:, None]
import soundfile as sf
sf.write(os.path.join(os.path.dirname(os.path.abspath(__file__)), "music.wav"), a, SR)
print("music.wav", len(a) / SR)
