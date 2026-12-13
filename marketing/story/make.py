"""Builds the story reel "left my phone alone for one minute…" from StoryFilm's frames and cue log.

1. Frames:  ./gradlew :app:testDebugUnitTest --tests app.thematic.marketing.StoryFilm   (app/screenshots/film-story)
2. Assets:  marketing/fetch.sh (music and effects from colors.et/sounds, kept out of git)
3. This:    python make.py   → marketing/out/story.mp4, credits printed at the end

Sound design: the track plays from the top; Rex's fall gets a slide whistle and a boing on every bounce; the kick
boings; the party gets a xylophone run; when you come back a record scratch stops the music dead and the screen
flashes; the scramble home runs on the music again; "hi!" chimes; the track's own ending plays under the end card.
"""
import json, os, subprocess
import numpy as np
import soundfile as sf
from PIL import Image, ImageDraw, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))
SRC = os.path.join(ROOT, "app/screenshots/film-story")
A = os.path.join(ROOT, "marketing/assets")
OUTD = os.path.join(ROOT, "marketing/out")
TMP = os.path.join(OUTD, "story-frames")
SILENT = os.path.join(OUTD, "story-silent.mp4")
OUT = os.path.join(OUTD, "story.mp4")
FONT = os.path.join(ROOT, "app/src/main/res/font")
SKILL = os.path.expanduser("~/.claude/skills/video-studio")
PY = os.path.join(SKILL, ".venv/bin/python")
W, H, FPS, SR = 1080, 1920, 30, 48000
INK, CREAM, GOLD = (43, 34, 53), (255, 248, 236), (244, 193, 80)
CX = 465

MUSIC = os.path.join(A, "music/Monkeys_Spinning_Monkeys.mp3")
TRACK_END_BAR, TRACK_LEN = 121.974, 125.07
SFX = {
    "whistle": "sfx/slide-whistle-down/79671__joedeshon__slide-whistle-down-01.wav",
    "boing": "sfx/funny-comic-cartoon-bounce-sound/BounceYoFrankie.mp3",
    "land": "sfx/cartoony-jump-and-bounce/apricotjumpbounce-sheepbounce2.ogg",
    "squeak": "sfx/squeak-toy-sounds/squeak toy/squeak toy - squeak2.wav",
    "xylo_up": "sfx/childrens-xylophone/child's_xylophone-2.wav",
    "xylo": "sfx/childrens-xylophone/child's_xylophone-1.wav",
    "scratch": "sfx/scratch-speed/160909__raccoonanimator__scratch-speed.wav",
    "swish": "sfx/swishes-sound-pack/swishes/swish-7.wav",
    "pop1": "sfx/3-pop-sounds/3pops/pop1.ogg",
    "pop3": "sfx/3-pop-sounds/3pops/pop3.ogg",
}
CREDITS = [
    '"Monkeys Spinning Monkeys" by Kevin MacLeod (incompetech.com), licensed CC BY 4.0',
    '"Slide whistle down" by joedeshon, via diligentcircle (https://opengameart.org/content/slide-whistle-down), licensed CC BY 3.0',
    '"Scratch Speed" by raccoonanimator, via diligentcircle (https://opengameart.org/content/scratch-speed), licensed CC BY 3.0',
    '"Funny Comic Cartoon Bounce Sound" by Lamoot (https://opengameart.org/content/funny-comic-cartoon-bounce-sound), licensed CC BY 3.0',
    '"Cartoony Jump and Bounce" (https://opengameart.org/content/cartoony-jump-and-bounce), licensed CC BY 3.0',
    "Swishes, pops, squeak toy and xylophone: CC0 (OpenGameArt: artisticdude, wubitog, bart, antumdeluge)",
]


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


def main():
    os.makedirs(TMP, exist_ok=True)
    cues = []
    for l in open(os.path.join(SRC, "cues.txt")):
        p = l.split()
        if p:
            cues.append((p[0], float(p[1])))
    at = {}
    for k, t in cues:
        at.setdefault(k, t)
    back, hi = at["back"], at["hi"]

    beats = json.load(open(MUSIC.replace(".mp3", ".beats.json")))
    bars = [b["t"] for b in beats["bars"]]
    track0 = bars[0]
    # the end card lands on a bar line of the film's music timeline, about 1.4 s after "hi!"
    resume = back + 0.45                                     # music back after the scratch, on its own timeline
    film_bars = [b - track0 for b in bars] + [b - track0 + (resume - back) for b in bars]
    cut = min((b for b in film_bars if b > hi + 0.9), key=lambda b: abs(b - (hi + 1.4)))
    D = cut + (TRACK_LEN - TRACK_END_BAR) + 0.35
    frames = sorted(f for f in os.listdir(SRC) if f.endswith(".png"))
    n = int(round(D * FPS))

    cap = ImageFont.truetype(os.path.join(FONT, "fredoka_semibold.ttf"), 50)
    big = ImageFont.truetype(os.path.join(FONT, "fredoka_semibold.ttf"), 110)
    small = ImageFont.truetype(os.path.join(FONT, "nunito_extrabold.ttf"), 46)
    for i in range(n):
        t = i / FPS
        img = Image.open(os.path.join(SRC, frames[min(i, len(frames) - 1)])).convert("RGBA")
        # you're back: the screen lights up
        fl = max(0.0, 1 - abs(t - back - 0.06) / 0.28) * 0.75
        if fl > 0:
            img = Image.blend(img, Image.new("RGBA", (W, H), (255, 255, 255, 255)), fl)
        lay = Image.new("RGBA", (W, H), (0, 0, 0, 0))
        d = ImageDraw.Draw(lay)
        pill(d, "left my phone alone for one minute…", cap, 1330, ramp(t, -1, 2.6))
        pill(d, "…they act like nothing happened", cap, 960, ramp(t, hi + 0.1, cut - 0.1))
        if t >= cut:
            pill(d, "Floofs", big, 900, ramp(t, cut, 99), fill=GOLD)
            pill(d, "coming soon to Android", small, 1035, ramp(t, cut + 0.3, 99))
        img.alpha_composite(lay)
        img.convert("RGB").save(os.path.join(TMP, f"f{i:04d}.png"))
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-framerate", str(FPS), "-i", os.path.join(TMP, "f%04d.png"),
                    "-frames:v", str(n), "-c:v", "libx264", "-pix_fmt", "yuv420p", "-crf", "17", SILENT], check=True)

    # music: from the top until the scratch, silence, then on again from where it stopped, then its own ending
    edit = {"edits": [{"film": [0, back + 0.05], "track": track0, "fade_in": 0.0, "fade_out": 0.05},
                      {"film": [resume, cut], "track": track0 + back, "fade_in": 0.05, "fade_out": 0.05},
                      {"film": [cut, D], "track": TRACK_END_BAR, "fade_in": 0.03, "fade_out": 0.3}]}
    json.dump(edit, open(os.path.join(HERE, "music-edit.json"), "w"), indent=1)

    sfx = np.zeros((int(D * SR) + SR, 2), np.float32)
    cache = {}

    def put(name, t, g=1.0):
        if name not in cache:
            cache[name] = load(os.path.join(A, SFX[name]))
        x = cache[name]; j = int(t * SR)
        if 0 <= j < len(sfx):
            x = x[: len(sfx) - j]; sfx[j:j + len(x)] += x * g

    nb = 0
    for k, t in cues:
        if k == "fall": put("whistle", t, 0.45)
        elif k == "bounce" and nb < 4: put("boing", t + 0.03, 0.5); nb += 1
        elif k == "land": put("land", t, 0.5)
        elif k == "kick": put("boing", t, 0.5)
        elif k == "dance": put("squeak", t + 1.0, 0.3)
        elif k == "party": put("xylo_up", t, 0.55)
        elif k == "back": put("scratch", t - 0.02, 0.8)
        elif k == "hi": put("xylo", t, 0.55)
    put("pop3", cut, 0.55); put("pop1", cut + 0.3, 0.45)
    sf.write(os.path.join(HERE, "sfx.wav"), sfx[: int(D * SR)], SR)

    subprocess.run([PY, os.path.join(SKILL, "scripts/mix.py"), "--video", SILENT, "--music", MUSIC,
                    "--music-edit", os.path.join(HERE, "music-edit.json"), "--sfx", os.path.join(HERE, "sfx.wav"),
                    "--levels", "music=-16,sfx=-18", "--duck-under-sfx", "1", "-o", OUT], check=True)
    print(OUT, "%.2fs, end card at %.2fs" % (D, cut))
    print("\nSounds:\n" + "\n".join(CREDITS))


if __name__ == "__main__":
    main()
