"""Builds the "I put my phone down for one minute" reel.

1. Frames:  ./gradlew :app:testDebugUnitTest --tests app.thematic.marketing.OneMinuteFilm  (app/screenshots/film-oneminute)
2. Assets:  marketing/assets/ (not in git; see fetch.sh): music and sound effects found through colors.et/sounds
3. This:    python make.py   captions, music cut to the picture, sound effects on the film's cue log, mix and master
No voice, on purpose. Output: marketing/out/one-minute.mp4. Credits for the post are printed at the end.
"""
import json, os, subprocess
import numpy as np
import soundfile as sf
from PIL import Image, ImageDraw, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))
SRC = os.path.join(ROOT, "app/screenshots/film-oneminute")
A = os.path.join(ROOT, "marketing/assets")
OUTD = os.path.join(ROOT, "marketing/out")
TMP = os.path.join(OUTD, "oneminute-frames")
SILENT = os.path.join(OUTD, "one-minute-silent.mp4")
OUT = os.path.join(OUTD, "one-minute.mp4")
FONT = os.path.join(ROOT, "app/src/main/res/font")
SKILL = os.path.expanduser("~/.claude/skills/video-studio")
PY = os.path.join(SKILL, ".venv/bin/python")
W, H, FPS, SR = 1080, 1920, 30, 48000
INK, CREAM, GOLD = (43, 34, 53), (255, 248, 236), (244, 193, 80)
CX = 465

MUSIC = os.path.join(A, "music/Monkeys_Spinning_Monkeys.mp3")
TRACK_END_BAR = 121.974          # two bars before the track's own ending (beats.py)
TRACK_LEN = 125.07

SFX = {
    "click": "sfx/51-ui-sound-effects-buttons-switches-and-clicks/click3.wav",
    "pop1": "sfx/3-pop-sounds/3pops/pop1.ogg",
    "pop2": "sfx/3-pop-sounds/3pops/pop2.ogg",
    "pop3": "sfx/3-pop-sounds/3pops/pop3.ogg",
    "kick": "sfx/funny-comic-cartoon-bounce-sound/BounceYoFrankie.mp3",
    "land": "sfx/cartoony-jump-and-bounce/apricotjumpbounce-sheepbounce2.ogg",
    "hop": "sfx/cute-cartoon-jump-sound-effect/qubodup-cfork-ccby3-jump.ogg",
    "xylo_up": "sfx/childrens-xylophone/child's_xylophone-2.wav",
    "xylo": "sfx/childrens-xylophone/child's_xylophone-1.wav",
    "squeak": "sfx/squeak-toy-sounds/squeak toy/squeak toy - squeak2.wav",
    "squeak2": "sfx/squeak-toy-sounds/squeak toy/squeak toy - squeak1.wav",
    "shimmer": "sfx/shimmer-glitter-magic/shimmer_1.flac_.mp3",
}
CREDITS = [
    '"Monkeys Spinning Monkeys" by Kevin MacLeod (incompetech.com), licensed CC BY 4.0',
    '"Funny Comic Cartoon Bounce Sound" by Lamoot (https://opengameart.org/content/funny-comic-cartoon-bounce-sound), licensed CC BY 3.0',
    '"Cartoony Jump and Bounce" (https://opengameart.org/content/cartoony-jump-and-bounce), licensed CC BY 3.0',
    '"Cute Cartoon Jump Sound Effect" by qubodup (https://opengameart.org/content/cute-cartoon-jump-sound-effect), licensed CC BY 3.0',
    '"Shimmer glitter magic" (https://opengameart.org/content/shimmer-glitter-magic), licensed CC BY 3.0',
    "Pops, squeak toy, xylophone and clicks: CC0 (OpenGameArt: wubitog, bart, antumdeluge, Kenney)",
]


def load(path):
    a = subprocess.run(["ffmpeg", "-loglevel", "error", "-i", path, "-ac", "2", "-ar", str(SR), "-f", "f32le", "-"],
                       capture_output=True, check=True).stdout
    return np.frombuffer(a, np.float32).reshape(-1, 2).copy()


def cues():
    out = []
    for l in open(os.path.join(SRC, "cues.txt")):
        p = l.split()
        if p:
            out.append((p[0], float(p[1]), p[2:]))
    return out


def pill(d, text, font, cy, k, fill=CREAM):
    if k <= 0:
        return
    s = 0.86 + 0.14 * k
    f = font.font_variant(size=max(8, int(font.size * s)))
    asc, desc = f.getmetrics()
    tw = d.textlength(text, font=f)
    pw, ph = tw + 64 * s, asc + desc + 30 * s
    a = int(255 * min(1, k * 1.5))
    d.rounded_rectangle((CX - pw / 2, cy - ph / 2, CX + pw / 2, cy + ph / 2), radius=ph / 2,
                        fill=fill + (a,), outline=INK + (a,), width=5)
    d.text((CX - tw / 2, cy - (asc + desc) / 2 + 2), text, font=f, fill=INK + (a,))


def ramp(t, a, b, dur=0.14):
    return max(0.0, min(1.0, (t - a) / dur, (b - t) / dur))


def main():
    os.makedirs(TMP, exist_ok=True)
    cs = cues()
    hi = next(t for k, t, _ in cs if k == "hi")
    frames = sorted(f for f in os.listdir(SRC) if f.endswith(".png"))
    n_film = len(frames)

    # ---- music: the track from the top, then its own last two bars land on the end card
    beats = json.load(open(MUSIC.replace(".mp3", ".beats.json")))
    bars = [b["t"] for b in beats["bars"]]
    want_end_card = hi + 2.6
    cut = min(bars, key=lambda b: abs(b - want_end_card))
    tail = TRACK_LEN - TRACK_END_BAR
    D = cut + tail + 0.4
    n = int(round(D * FPS))

    cap = ImageFont.truetype(os.path.join(FONT, "fredoka_semibold.ttf"), 62)
    big = ImageFont.truetype(os.path.join(FONT, "fredoka_semibold.ttf"), 120)
    small = ImageFont.truetype(os.path.join(FONT, "nunito_extrabold.ttf"), 46)
    for i in range(n):
        t = i / FPS
        img = Image.open(os.path.join(SRC, frames[min(i, n_film - 1)])).convert("RGBA")
        lay = Image.new("RGBA", (W, H), (0, 0, 0, 0))
        d = ImageDraw.Draw(lay)
        pill(d, "I put my phone down for one minute", cap, 1330, ramp(t, -1, 2.7))
        pill(d, "…and they act like nothing happened", cap, 330, ramp(t, hi - 0.1, cut - 0.15))
        k = ramp(t, cut, 99)
        if k > 0:
            pill(d, "Floofs", big, 300, k, fill=GOLD)
            pill(d, "coming soon to Android", small, 440, ramp(t, cut + 0.35, 99))
        img.alpha_composite(lay)
        img.convert("RGB").save(os.path.join(TMP, f"f{i:04d}.png"))
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-framerate", str(FPS), "-i", os.path.join(TMP, "f%04d.png"),
                    "-frames:v", str(n), "-c:v", "libx264", "-pix_fmt", "yuv420p", "-crf", "17", SILENT], check=True)

    # ---- music edit for mix.py
    edit = {"edits": [{"film": [0, cut], "track": 0.0, "fade_in": 0.0, "fade_out": 0.06},
                      {"film": [cut, D], "track": TRACK_END_BAR, "fade_in": 0.04, "fade_out": 0.3}]}
    json.dump(edit, open(os.path.join(HERE, "music-edit.json"), "w"), indent=1)

    # ---- sound effects from the cue log
    sfx = np.zeros((int(D * SR) + SR, 2), np.float32)
    cache = {}

    def put(name, t, g=1.0, pan=0.0):
        if name not in cache:
            x = load(os.path.join(A, SFX[name])); cache[name] = x / (np.abs(x).max() + 1e-9)
        x = cache[name]; i = int(t * SR)
        if i < 0 or i >= len(sfx):
            return
        x = x[: len(sfx) - i]
        sfx[i:i + len(x), 0] += x[:, 0] * g * np.sqrt(0.5 * (1 - pan))
        sfx[i:i + len(x), 1] += x[:, 1] * g * np.sqrt(0.5 * (1 + pan))

    put("click", 0.10, 0.5)
    pans = lambda x: max(-0.7, min(0.7, (float(x) - 540) / 500))
    for k, t, rest in cs:
        if k == "start":
            put("pop1", t, 0.6)
        elif k == "phase" and rest[1] == "1":
            put("land", t, 0.6)
            if rest[0] == "DANCE":
                put("squeak", t + 0.1, 0.35)
        elif k == "kick":
            put("kick", t, 0.55, pans(rest[0]))
        elif k == "goal" and t < cut:
            put("xylo_up", t, 0.6); put("squeak2", t + 0.15, 0.3)
        elif k == "wrap":
            put("shimmer", t + 0.1, 0.45)
        elif k == "hi":
            put("xylo", t, 0.6); put("pop2", t + 0.05, 0.5)
    put("pop3", cut, 0.6); put("pop1", cut + 0.35, 0.5)
    sf.write(os.path.join(HERE, "sfx.wav"), sfx[: int(D * SR)], SR)

    subprocess.run([PY, os.path.join(SKILL, "scripts/mix.py"), "--video", SILENT, "--music", MUSIC,
                    "--music-edit", os.path.join(HERE, "music-edit.json"), "--sfx", os.path.join(HERE, "sfx.wav"),
                    "--levels", "music=-16,sfx=-18", "--duck-under-sfx", "1", "-o", OUT], check=True)
    print(OUT, "%.2fs, end card at %.2fs" % (D, cut))
    print("\nSounds:\n" + "\n".join(CREDITS))


if __name__ == "__main__":
    main()
