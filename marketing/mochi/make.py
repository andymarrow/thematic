"""Builds "meet Mochi": a slower character story, mixing the maker's real phone recordings (always the whole
screen, in a phone) with big close-ups drawn by the app's own engine (MochiFilm), told with Mochi's story
from the app's town bible (world/Bible.kt).

1. Close-ups: ./gradlew :app:testDebugUnitTest --tests app.thematic.marketing.MochiFilm   (app/screenshots/film-mochi)
2. Footage + sounds: marketing/assets (recordings from the maker's phone; marketing/fetch.sh for colors.et sounds)
3. This:  python make.py → marketing/out/mochi.mp4
Music: "Carefree" by Kevin MacLeod, cut on its bars (95.7 BPM), with its own ending under the end card.
"""
import json, os, subprocess, sys
import numpy as np
import soundfile as sf
from PIL import Image, ImageDraw, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(os.path.dirname(HERE), "roommates"))
import make as rm                                   # decode / paint / phone stage / pill, shared with the roommates reel

ROOT = rm.ROOT
A, FONT, SKILL, PY = rm.A, rm.FONT, rm.SKILL, rm.PY
CLOSE = os.path.join(ROOT, "app/screenshots/film-mochi")
OUTD = os.path.join(ROOT, "marketing/out")
TMP = os.path.join(OUTD, "mochi-frames")
SILENT = os.path.join(OUTD, "mochi-silent.mp4")
OUT = os.path.join(OUTD, "mochi.mp4")
W, H, FPS, SR = rm.W, rm.H, rm.FPS, rm.SR
MUSIC = os.path.join(A, "music/Carefree.mp3")
DISSOLVE = 10                                        # frames

# (kind, source, start, speed, bars, captions [(from, to, text)] in shot seconds)
SHOTS = [
    ("rec", "home", 40.2, 1.0, 1.5, [(0, 99, "meet Mochi. she lives on my battery")]),
    ("cg", "battery", 0.0, 1.0, 3.5, [(0, 4.85, "she thinks it's a tree grown just for her"), (5.05, 99, "at fifteen percent she panics. loudly.")]),
    ("cg", "hug", 0.0, 1.0, 2.0, [(0, 99, "big sister Sesame always comes running")]),
    ("rec", "tour", 101.8, 1.6, 1.5, [(0, 99, "she pretends to hate bath day")]),
    ("rec", "tour", 111.3, 0.7, 1.0, []),
    ("rec", "home", 64.0, 1.0, 1.5, [(0, 99, "now the whole family lives on my phone")]),
]
END = ("cg", "family")
CREDITS = ['"Carefree" by Kevin MacLeod (incompetech.com), licensed CC BY 4.0',
           "Pops, doorbell, bell, water splashes, squeak toy, xylophone: CC0 (OpenGameArt)"]


def cg_frames(name, n, start=0.0):
    d = os.path.join(CLOSE, name)
    files = sorted(f for f in os.listdir(d) if f.endswith(".png"))
    i0 = int(start * FPS)
    return [os.path.join(d, files[min(i0 + i, len(files) - 1)]) for i in range(n)]


def main():
    os.makedirs(TMP, exist_ok=True)
    beats = json.load(open(MUSIC.replace(".mp3", ".beats.json")))
    bar = beats["bar_s"]; track0 = beats["bars"][0]["t"]
    end_bar = [b["t"] for b in beats["bars"]][-2]                 # the track's last two bars and its fade
    tail = beats["duration"] - end_bar
    plate, painted = rm.painted_plate()
    cap = ImageFont.truetype(os.path.join(FONT, "fredoka_semibold.ttf"), 44)
    big = ImageFont.truetype(os.path.join(FONT, "fredoka_semibold.ttf"), 120)
    small = ImageFont.truetype(os.path.join(FONT, "nunito_extrabold.ttf"), 46)
    path = lambda i: os.path.join(TMP, f"f{i:04d}.png")

    t, idx, starts, bounds = 0.0, 0, [], []
    plan = [(k, s, t0, sp, nb * bar) for k, s, t0, sp, nb, _ in SHOTS]
    end_at = sum(p[4] for p in plan)
    D = end_at + tail
    plan.append((END[0], END[1], 0.0, 1.0, D - end_at))
    for kind, src, t0, speed, dur in plan:
        n = int(round((t + dur) * FPS)) - int(round(t * FPS))
        if kind == "rec":
            for i, fr in enumerate(rm.decode(src, t0, dur * speed, speed, n)):
                rm.shoot(rm.paint(fr, plate, painted) if src == "home" else fr, None, None, 0).save(path(idx + i))
        else:
            shift = 50 if src == "family" else 0          # the row sits a touch left of centre in the render
            for i, p in enumerate(cg_frames(src, n, t0)):
                im = Image.open(p).convert("RGB")
                if shift:
                    moved = Image.new("RGB", im.size, im.getpixel((W - 1, 10))); moved.paste(im, (shift, 0)); im = moved
                im.save(path(idx + i))
        starts.append(t); bounds.append((idx, idx + n)); idx += n; t += dur
    total = idx
    # soft dissolves: the outgoing shot's last frame fades into the incoming shot
    for k in range(len(bounds) - 1):
        cut = bounds[k][1]
        last = Image.open(path(cut - 1)).copy()
        for j in range(DISSOLVE):
            b = Image.open(path(cut + j)).convert("RGB")
            Image.blend(last, b, (j + 1) / (DISSOLVE + 1)).save(path(cut + j))
    for i in range(total):
        tt = i / FPS
        k = max(j for j, s in enumerate(starts) if s <= tt + 1e-6)
        img = Image.open(path(i)).convert("RGBA")
        lay = Image.new("RGBA", (W, H), (0, 0, 0, 0)); d = ImageDraw.Draw(lay)
        if k < len(SHOTS):
            local = tt - starts[k]
            shot_end = plan[k][4]
            for a, b, text in SHOTS[k][5]:
                kk = max(0.0, min(1.0, (local - a - 0.25) / 0.2, (min(b, shot_end) - local - 0.1) / 0.15))
                if kk > 0:
                    rm.pill(d, text, cap, 215, kk)
        else:
            local = tt - end_at
            rm.pill(d, "Floofs", big, 300, max(0, min(1, (local - 0.6) / 0.2)), fill=rm.GOLD)
            rm.pill(d, "tiny friends that live on your phone", small, 440, max(0, min(1, (local - 1.1) / 0.2)))
        img.alpha_composite(lay)
        img.convert("RGB").save(path(i))
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-framerate", str(FPS), "-i", os.path.join(TMP, "f%04d.png"),
                    "-frames:v", str(total), "-c:v", "libx264", "-pix_fmt", "yuv420p", "-crf", "17", SILENT], check=True)

    edit = {"edits": [{"film": [0, end_at], "track": track0, "fade_in": 0.0, "fade_out": 0.4},
                      {"film": [end_at, D], "track": end_bar, "fade_in": 0.4, "fade_out": 0.1}]}
    json.dump(edit, open(os.path.join(HERE, "music-edit.json"), "w"), indent=1)
    sfx = np.zeros((int(D * SR) + SR, 2), np.float32)
    cache = {}

    def put(nm, tt, g=1.0, dur=None):
        if nm not in cache:
            a = subprocess.run(["ffmpeg", "-loglevel", "error", "-i", os.path.join(A, rm.SFX[nm]), "-ac", "2", "-ar", str(SR), "-f", "f32le", "-"],
                               capture_output=True, check=True).stdout
            x = np.frombuffer(a, np.float32).reshape(-1, 2).copy(); cache[nm] = x / (np.abs(x).max() + 1e-9)
        x = cache[nm]
        if dur:
            x = x[: int(dur * SR)].copy(); x[-int(0.05 * SR):] *= np.linspace(1, 0, int(0.05 * SR))[:, None]
        j = int(tt * SR)
        if 0 <= j < len(sfx):
            x = x[: len(sfx) - j]; sfx[j:j + len(x)] += x * g

    panic = float(open(os.path.join(CLOSE, "battery/cues.txt")).read().split()[1])
    put("pop1", starts[0] + 0.3, 0.3)
    put("xylo", starts[1] + 0.4, 0.35)                     # the battery tree
    put("bell", starts[1] + panic, 0.45)                   # fifteen percent!
    put("squeak", starts[1] + panic + 0.35, 0.3)
    put("xylo_up", starts[2] + 0.6, 0.35)                  # the hug
    put("splash", starts[3] + 2.2, 0.35, dur=0.7)          # bath
    put("bell", starts[4] + 0.2, 0.4)                      # the polaroid memory
    put("pop3", end_at + 0.6, 0.45); put("pop1", end_at + 1.1, 0.35)
    sf.write(os.path.join(HERE, "sfx.wav"), sfx[: int(D * SR)], SR)
    subprocess.run([PY, os.path.join(SKILL, "scripts/mix.py"), "--video", SILENT, "--music", MUSIC,
                    "--music-edit", os.path.join(HERE, "music-edit.json"), "--sfx", os.path.join(HERE, "sfx.wav"),
                    "--levels", "music=-16,sfx=-21", "--duck-under-sfx", "1", "-o", OUT], check=True)
    print(OUT, "%.2fs" % D)
    print("\nSounds:\n" + "\n".join(CREDITS))


if __name__ == "__main__":
    main()
