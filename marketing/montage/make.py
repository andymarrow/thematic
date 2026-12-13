"""Builds the montage reel "what my phone does when I look away".

1. Frames:  ./gradlew :app:testDebugUnitTest --tests app.thematic.marketing.MontageFilm   (app/screenshots/film-montage)
2. Assets:  marketing/fetch.sh (music and sound effects from colors.et/sounds, kept out of git)
3. This:    python make.py

The cut: one bar of music per pair of friends (143.5 BPM, a bar is 1.67 s), a home-screen page swipe into each
one landing on the downbeat, then the whole gang waves and the track's own ending plays under the end card.
Output: marketing/out/montage.mp4. Credits for the post are printed at the end.
"""
import json, os, subprocess
import numpy as np
import soundfile as sf
from PIL import Image, ImageDraw, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))
SRC = os.path.join(ROOT, "app/screenshots/film-montage")
A = os.path.join(ROOT, "marketing/assets")
OUTD = os.path.join(ROOT, "marketing/out")
TMP = os.path.join(OUTD, "montage-frames")
SILENT = os.path.join(OUTD, "montage-silent.mp4")
OUT = os.path.join(OUTD, "montage.mp4")
FONT = os.path.join(ROOT, "app/src/main/res/font")
SKILL = os.path.expanduser("~/.claude/skills/video-studio")
PY = os.path.join(SKILL, ".venv/bin/python")
W, H, FPS, SR = 1080, 1920, 30, 48000
INK, CREAM, GOLD = (43, 34, 53), (255, 248, 236), (244, 193, 80)
CX = 465

MUSIC = os.path.join(A, "music/Monkeys_Spinning_Monkeys.mp3")
TRACK_END_BAR, TRACK_LEN = 121.974, 125.07
SWIPE = 0.26                       # seconds; the swipe ends exactly on the downbeat

SFX = {
    "swish": "sfx/swishes-sound-pack/swishes/swish-7.wav",
    "kick": "sfx/funny-comic-cartoon-bounce-sound/BounceYoFrankie.mp3",
    "squeak": "sfx/squeak-toy-sounds/squeak toy/squeak toy - squeak2.wav",
    "xylo": "sfx/childrens-xylophone/child's_xylophone-1.wav",
    "pop1": "sfx/3-pop-sounds/3pops/pop1.ogg",
    "pop3": "sfx/3-pop-sounds/3pops/pop3.ogg",
    "shimmer": "sfx/shimmer-glitter-magic/shimmer_1.flac_.mp3",
    "land": "sfx/cartoony-jump-and-bounce/apricotjumpbounce-sheepbounce2.ogg",
}
CREDITS = [
    '"Monkeys Spinning Monkeys" by Kevin MacLeod (incompetech.com), licensed CC BY 4.0',
    '"Funny Comic Cartoon Bounce Sound" by Lamoot (https://opengameart.org/content/funny-comic-cartoon-bounce-sound), licensed CC BY 3.0',
    '"Cartoony Jump and Bounce" (https://opengameart.org/content/cartoony-jump-and-bounce), licensed CC BY 3.0',
    '"Shimmer glitter magic" (https://opengameart.org/content/shimmer-glitter-magic), licensed CC BY 3.0',
    "Swishes, pops, squeak toy and xylophone: CC0 (OpenGameArt: artisticdude, wubitog, bart, antumdeluge)",
]
# where each clip's best bar starts (seconds into the clip); football waits for its first kick
START = {"football": None, "dance": 0.3, "cook": 0.5, "highfive": 0.2, "coffee": 0.6, "scuffle": 0.3, "hug": 0.3, "nap": 0.6}


def load(path):
    a = subprocess.run(["ffmpeg", "-loglevel", "error", "-i", path, "-ac", "2", "-ar", str(SR), "-f", "f32le", "-"],
                       capture_output=True, check=True).stdout
    x = np.frombuffer(a, np.float32).reshape(-1, 2).copy()
    return x / (np.abs(x).max() + 1e-9)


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


def ease(x):
    x = min(1.0, max(0.0, x))
    return 4 * x ** 3 if x < 0.5 else 1 - (-2 * x + 2) ** 3 / 2


def main():
    os.makedirs(TMP, exist_ok=True)
    beats = json.load(open(MUSIC.replace(".mp3", ".beats.json")))
    bar = beats["bar_s"]
    track0 = beats["bars"][0]["t"]                 # the track's first downbeat sits at film time 0
    clips = sorted(d for d in os.listdir(SRC) if os.path.isdir(os.path.join(SRC, d)))
    scenes = [c for c in clips if not c.startswith("99")]
    finale = os.path.join(SRC, "99-finale")

    plan = []        # (film start, film end, dir, source start)
    for i, c in enumerate(scenes):
        kind = c.split("-", 1)[1]
        s0 = START.get(kind, 0.4)
        kicks = [float(l.split()[1]) for l in open(os.path.join(SRC, c, "cues.txt")) if l.startswith("kick")]
        if s0 is None:
            s0 = max(0.0, (kicks[0] if kicks else 0.6) - 0.45)
        plan.append((i * bar, (i + 1) * bar, os.path.join(SRC, c), s0, kind, kicks))
    fin0 = len(scenes) * bar
    D = fin0 + (TRACK_LEN - TRACK_END_BAR) + 0.35
    plan.append((fin0, D, finale, 0.0, "finale", []))
    n = int(round(D * FPS))

    def frame(seg, t):
        s, e, d, s0, _, _ = seg
        fi = int(round((t - s + s0) * FPS))
        files = sorted(f for f in os.listdir(d) if f.endswith(".png"))
        return Image.open(os.path.join(d, files[max(0, min(fi, len(files) - 1))])).convert("RGB")

    big = ImageFont.truetype(os.path.join(FONT, "fredoka_semibold.ttf"), 104)
    cap = ImageFont.truetype(os.path.join(FONT, "fredoka_semibold.ttf"), 48)
    small = ImageFont.truetype(os.path.join(FONT, "nunito_extrabold.ttf"), 46)
    for i in range(n):
        t = i / FPS
        k = next(j for j, seg in enumerate(plan) if t < seg[1] or j == len(plan) - 1)
        cur = plan[k]
        img = frame(cur, t)
        # swipe into the next page: starts SWIPE before the downbeat, lands on it
        if k + 1 < len(plan) and t > plan[k + 1][0] - SWIPE:
            x = ease((t - (plan[k + 1][0] - SWIPE)) / SWIPE)
            nxt = frame(plan[k + 1], plan[k + 1][0])
            canvas = Image.new("RGB", (W, H), (246, 238, 226))
            canvas.paste(img, (int(-W * x), 0))
            canvas.paste(nxt, (int(W * (1 - x)), 0))
            img = canvas
        img = img.convert("RGBA")
        lay = Image.new("RGBA", (W, H), (0, 0, 0, 0))
        d = ImageDraw.Draw(lay)
        pill(d, "what my phone does when I look away", cap, 330, ramp(t, -1, 2 * bar - 0.1))
        if t > fin0:
            pill(d, "Floofs", big, 205, ramp(t, fin0 + 0.55, 99), fill=GOLD)
            pill(d, "coming soon to Android", small, 322, ramp(t, fin0 + 0.85, 99))
        img.alpha_composite(lay)
        img.convert("RGB").save(os.path.join(TMP, f"f{i:04d}.png"))
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-framerate", str(FPS), "-i", os.path.join(TMP, "f%04d.png"),
                    "-frames:v", str(n), "-c:v", "libx264", "-pix_fmt", "yuv420p", "-crf", "17", SILENT], check=True)

    edit = {"edits": [{"film": [0, fin0], "track": track0, "fade_in": 0.0, "fade_out": 0.05},
                      {"film": [fin0, D], "track": TRACK_END_BAR, "fade_in": 0.03, "fade_out": 0.3}]}
    json.dump(edit, open(os.path.join(HERE, "music-edit.json"), "w"), indent=1)

    sfx = np.zeros((int(D * SR) + SR, 2), np.float32)
    cache = {}

    def put(name, t, g=1.0, pan=0.0):
        if name not in cache:
            cache[name] = load(os.path.join(A, SFX[name]))
        x = cache[name]; j = int(t * SR)
        if j < 0 or j >= len(sfx):
            return
        x = x[: len(sfx) - j]
        sfx[j:j + len(x), 0] += x[:, 0] * g * np.sqrt(0.5 * (1 - pan))
        sfx[j:j + len(x), 1] += x[:, 1] * g * np.sqrt(0.5 * (1 + pan))

    for seg in plan[1:]:
        put("swish", seg[0] - SWIPE, 0.35)
    for s, e, _, s0, kind, kicks in plan:
        for kt in kicks:
            ft = s + kt - s0
            if s <= ft < e - 0.1:
                put("kick", ft, 0.55)
        if kind == "hug":
            put("squeak", s + 0.4, 0.3)
        if kind == "highfive":
            put("pop1", s + 0.5, 0.45)
        if kind == "nap":
            put("shimmer", s + 0.3, 0.3)
        if kind == "finale":
            put("xylo", s + 6 / FPS, 0.55)
            put("pop3", s + 0.55, 0.55); put("pop1", s + 0.85, 0.45)
    sf.write(os.path.join(HERE, "sfx.wav"), sfx[: int(D * SR)], SR)

    subprocess.run([PY, os.path.join(SKILL, "scripts/mix.py"), "--video", SILENT, "--music", MUSIC,
                    "--music-edit", os.path.join(HERE, "music-edit.json"), "--sfx", os.path.join(HERE, "sfx.wav"),
                    "--levels", "music=-16,sfx=-19", "--duck-under-sfx", "1", "-o", OUT], check=True)
    print(OUT, "%.2fs" % D)
    print("\nSounds:\n" + "\n".join(CREDITS))


if __name__ == "__main__":
    main()
