"""Cartoon sound effects for the "8% battery" reel, placed from the film's own cue log
(app/screenshots/film-battery/cues.txt: plug, message, shake, every bounce and landing, climbs).
Writes sfx.wav next to this file."""
import os
import numpy as np
from synth import Track, SR, boing, slide_whistle, bonk, beep, power_up, rattle, tweet, ding, pop, glock, snap

HERE = os.path.dirname(os.path.abspath(__file__))
CUES = os.path.join(HERE, "../../app/screenshots/film-battery/cues.txt")
T = Track(18.0)
pan_of = lambda x: max(-0.8, min(0.8, (float(x) - 540) / 600))

# the low-battery warning: two soft beeps, twice (the hook)
for t0 in (0.15, 1.55):
    T.add(beep(83), t0, 0.16); T.add(beep(79), t0 + 0.16, 0.16)

cues = [l.split() for l in open(CUES) if l.strip()]
pitch = {"Biscuit": 0, "Socks": 3, "Patches": 7, "Pepper": -2}
for c in cues:
    kind, t = c[0], float(c[1])
    if kind == "plug":
        T.add(snap(), t, 0.6)
        T.add(power_up(0.6), t + 0.03, 0.35, 0.3)
    elif kind == "message":
        T.add(ding(84), t + 0.03, 0.30, -0.3)
        T.add(pop(79), t, 0.3, -0.3)
    elif kind == "shake":
        T.add(rattle(0.7), t - 0.3, 0.55)
        T.add(slide_whistle(1400, 300, 0.55), t + 0.05, 0.22)
    elif kind == "bounce":
        T.add(boing(pitch.get(c[2], 0)), t + 0.033, 0.42, pan_of(c[3]))
    elif kind == "land":
        T.add(bonk(pitch.get(c[2], 0)), t + 0.033, 0.35, pan_of(c[3]))
    elif kind == "climb":
        for k in range(3):   # little scrabbling steps
            T.add(bonk(14 + k * 2) * 0.5, t + k * 0.11, 0.12)

# dizzy birdies while they sit there seeing stars
for k, t in enumerate(np.arange(10.6, 12.2, 0.27)):
    T.add(tweet(98 + (k % 3) * 2), t, 0.10, 0.4 * (-1) ** k)

# the end card lands
T.add(pop(72), 14.7, 0.35)
T.add(pop(79), 15.1, 0.25)

a = T.norm(0.9)
import soundfile as sf
sf.write(os.path.join(HERE, "sfx.wav"), a, SR)
print("sfx.wav", len(cues), "cues")
