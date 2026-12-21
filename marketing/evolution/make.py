"""Builds "every friend, on every screen": from our first friend by the fire to Floofs on phones and computers.

1. Scenes:   ./gradlew :app:testDebugUnitTest --tests app.thematic.marketing.EvolutionFilm   (app/screenshots/film-evolution)
2. Desktops: ./gradlew :desktop:test --tests app.thematic.desktop.DesktopFilm                (desktop/build/film-desktop)
3. Footage + sounds: marketing/assets (the maker's phone recordings; marketing/fetch.sh for colors.et sounds)
4. This:     python make.py → marketing/out/evolution.mp4

Music: "Life of Riley" by Kevin MacLeod, from bar 50.67 s so its lift (69.17 s) lands on "so we brought them with us";
every shot change sits on one of the track's own bar lines; the track's own ending plays under the end card.
"""
import json, os, subprocess, sys
import numpy as np
import soundfile as sf
from PIL import Image, ImageDraw, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(os.path.dirname(HERE), "roommates"))
import make as rm                                   # recordings: decode, paint over other apps, phone stage, pills

ROOT = rm.ROOT
A, FONT, SKILL, PY = rm.A, rm.FONT, rm.SKILL, rm.PY
EVO = os.path.join(ROOT, "app/screenshots/film-evolution")
DESK = os.path.join(ROOT, "desktop/build/film-desktop")
OUTD = os.path.join(ROOT, "marketing/out")
TMP = os.path.join(OUTD, "evolution-frames")
SILENT = os.path.join(OUTD, "evolution-silent.mp4")
OUT = os.path.join(OUTD, "evolution.mp4")
W, H, FPS, SR = rm.W, rm.H, rm.FPS, rm.SR
INK, CREAM, GOLD = rm.INK, rm.CREAM, rm.GOLD
MUSIC = os.path.join(A, "music/Life_of_Riley.mp3")
START = 50.67                     # a bar line; 8 bars later the track lifts
END_FROM = 223.61                 # the track's last bars, then its ending rings out
END_LEN = 5.6
DISSOLVE = 10

# (kind, source, bars, captions [(from bar fraction, to bar fraction, text)], label under a device)
SHOTS = [
    ("scene", "fire", 2, [(0, 1, "a long, long time ago, we made our first friend")], None),
    ("scene", "window", 2, [(0, 1, "then they moved into our homes")], None),
    ("scene", "pocket", 2, [(0, 1, "then we carried them in our pockets")], None),
    ("scene", "screens", 2, [(0, 0.5, "now our whole lives are on screens"), (0.5, 1, "…and our friends got left behind")], None),
    ("phone", "home", 2, [(0, 0.45, "so we brought them with us")], "Android"),
    ("laptop", "mac", 2, [], "Mac"),
    ("laptop", "win", 2, [], "Windows"),
    ("scene", "march", 2, [(0, 1, "every friend, on every screen")], None),
]
CREDITS = ['"Life of Riley" by Kevin MacLeod (incompetech.com), licensed CC BY 4.0',
           '"Mechanical keyboard sound" by bluszcz (https://opengameart.org/content/mechanical-keyboard-sound), licensed CC BY 3.0',
           '"Crickets" by dklon (https://opengameart.org/content/crickets), licensed CC BY 3.0',
           "Fire crackling, meow, 8-bit jump, pops, bell, xylophone, clicks: CC0 (OpenGameArt)"]
SFX = dict(rm.SFX, **{
    "fire": "sfx/fire-crackling/fire-1.wav", "crickets": "sfx/crickets/crickets.mp3", "meow": "sfx/meow/Meow.ogg",
    "jump": "sfx/8-bit-jump-1/SFX_Jump_31_0.mp3", "keys": "sfx/mechanical-keyboard-sound/keyboard02.ogg",
    "click": "sfx/51-ui-sound-effects-buttons-switches-and-clicks/click3.wav",
})


def frames_of(d):
    return sorted(os.path.join(d, f) for f in os.listdir(d) if f.endswith(".png"))


def laptop(screen_img, k):
    """A plain laptop on cream paper holding a computer's whole screen; k (0..1) pushes in on the bottom of the screen."""
    stage = Image.new("RGB", (W, H), (246, 238, 226))
    sw = 960; sh = round(sw * screen_img.height / screen_img.width)
    x0, y0 = (W - 150 - sw) // 2 + 40, 560
    d = ImageDraw.Draw(stage)
    d.rounded_rectangle((x0 - 22, y0 - 22, x0 + sw + 22, y0 + sh + 22), radius=34, fill=(23, 19, 31))
    d.polygon([(x0 - 70, y0 + sh + 22), (x0 + sw + 70, y0 + sh + 22), (x0 + sw + 30, y0 + sh + 62), (x0 - 30, y0 + sh + 62)], fill=(58, 50, 78))
    d.rounded_rectangle((x0 + sw / 2 - 70, y0 + sh + 22, x0 + sw / 2 + 70, y0 + sh + 34), radius=6, fill=(40, 34, 54))
    stage.paste(screen_img.resize((sw, sh), Image.LANCZOS), (x0, y0))
    if k <= 0:
        return stage
    # push in on the lower half of the screen (the Dock / taskbar, where the floofs meet), keeping its full width readable
    z = 1 + 1.15 * k
    cx, cy = x0 + sw / 2, y0 + sh * 0.78
    w2, h2 = W / z, H / z
    box = (cx - w2 / 2, cy - h2 * 0.62, cx + w2 / 2, cy + h2 * 0.38)
    return stage.crop(tuple(int(v) for v in box)).resize((W, H), Image.LANCZOS)


def ease(x):
    x = min(1.0, max(0.0, x)); return x * x * (3 - 2 * x)


def main():
    os.makedirs(TMP, exist_ok=True)
    beats = json.load(open(MUSIC.replace(".mp3", ".beats.json")))
    bars = [b["t"] for b in beats["bars"] if b["t"] >= START - 0.01]
    plate, painted = rm.painted_plate()
    cap = ImageFont.truetype(os.path.join(FONT, "fredoka_semibold.ttf"), 46)
    lab = ImageFont.truetype(os.path.join(FONT, "fredoka_semibold.ttf"), 64)
    big = ImageFont.truetype(os.path.join(FONT, "fredoka_semibold.ttf"), 128)
    small = ImageFont.truetype(os.path.join(FONT, "nunito_extrabold.ttf"), 44)
    path = lambda i: os.path.join(TMP, f"f{i:04d}.png")

    # shot times from the track's own bar lines
    edges, b = [], 0
    for sh in SHOTS:
        edges.append((bars[b] - START, bars[b + sh[2]] - START)); b += sh[2]
    end_at = edges[-1][1]
    D = end_at + END_LEN
    idx, bounds = 0, []
    for si, (kind, src, nb, _, _) in enumerate(SHOTS):
        t0, t1 = edges[si]
        if si == len(SHOTS) - 1:
            t1 = D
        n = int(round(t1 * FPS)) - int(round(t0 * FPS))
        if kind == "scene":
            fs = frames_of(os.path.join(EVO, src))
            for i in range(n):
                Image.open(fs[min(i, len(fs) - 1)]).convert("RGB").save(path(idx + i))
        elif kind == "phone":
            for i, fr in enumerate(rm.decode("home", 40.2, n / FPS, 1.0, n)):
                rm.shoot(rm.paint(fr, plate, painted), None, None, 0).save(path(idx + i))
        else:
            fs = frames_of(os.path.join(DESK, src))
            for i in range(n):
                tt = i / FPS
                k = ease((tt - 1.3) / 1.4)
                laptop(Image.open(fs[min(i, len(fs) - 1)]).convert("RGB"), k).save(path(idx + i))
        bounds.append((idx, idx + n)); idx += n
    total = idx
    # dissolves, except the cut into the phone: that one lands hard on the music's lift
    for k in range(len(bounds) - 1):
        if SHOTS[k + 1][0] == "phone":
            continue
        cut = bounds[k][1]
        last = Image.open(path(cut - 1)).copy()
        for j in range(DISSOLVE):
            Image.blend(last, Image.open(path(cut + j)).convert("RGB"), (j + 1) / (DISSOLVE + 1)).save(path(cut + j))
    for i in range(total):
        tt = i / FPS
        si = max(j for j, (a, _) in enumerate(edges) if a <= tt + 1e-6)
        a, e = edges[si]; length = e - a; local = tt - a
        img = Image.open(path(i)).convert("RGBA")
        lay = Image.new("RGBA", (W, H), (0, 0, 0, 0)); d = ImageDraw.Draw(lay)
        for fa, fb, text in SHOTS[si][3]:
            s0, s1 = fa * length, fb * length
            kk = max(0.0, min(1.0, (local - s0 - 0.3) / 0.2, (s1 - local - 0.12) / 0.15))
            if si == len(SHOTS) - 1:
                kk = max(0.0, min(1.0, (local - 0.4) / 0.2, (length - local - 0.12) / 0.15))
            if kk > 0:
                rm.pill(d, text, cap, 215, kk)
        label = SHOTS[si][4]
        if label:
            # the device's name takes the caption's place: at once on a laptop, after the line on the phone
            l0 = 0.45 * length if SHOTS[si][0] == "phone" else 0.25
            kk = max(0.0, min(1.0, (local - l0) / 0.2, (length - local - 0.1) / 0.15))
            if kk > 0:
                rm.pill(d, label, lab, 215, kk, fill=GOLD)
        if tt >= end_at:
            le = tt - end_at
            rm.pill(d, "Floofs", big, 330, max(0, min(1, (le - 0.2) / 0.2)), fill=GOLD)
            rm.pill(d, "Android · Mac · Windows · Linux", small, 480, max(0, min(1, (le - 0.7) / 0.2)))
        img.alpha_composite(lay)
        img.convert("RGB").save(path(i))
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-framerate", str(FPS), "-i", os.path.join(TMP, "f%04d.png"),
                    "-frames:v", str(total), "-c:v", "libx264", "-pix_fmt", "yuv420p", "-crf", "17", SILENT], check=True)

    edit = {"edits": [{"film": [0, end_at], "track": START, "fade_in": 0.0, "fade_out": 0.3},
                      {"film": [end_at, D], "track": END_FROM, "fade_in": 0.3, "fade_out": 0.4}]}
    json.dump(edit, open(os.path.join(HERE, "music-edit.json"), "w"), indent=1)
    sfx = np.zeros((int(D * SR) + SR, 2), np.float32)
    cache = {}

    def put(nm, tt, g=1.0, dur=None, fade=0.05):
        if nm not in cache:
            x = subprocess.run(["ffmpeg", "-loglevel", "error", "-i", os.path.join(A, SFX[nm]), "-ac", "2", "-ar", str(SR), "-f", "f32le", "-"],
                               capture_output=True, check=True).stdout
            x = np.frombuffer(x, np.float32).reshape(-1, 2).copy(); cache[nm] = x / (np.abs(x).max() + 1e-9)
        x = cache[nm]
        if dur:
            x = x[: int(dur * SR)].copy(); fn = int(fade * SR); x[-fn:] *= np.linspace(1, 0, fn)[:, None]; x[:fn] *= np.linspace(0, 1, fn)[:, None]
        j = int(tt * SR)
        if 0 <= j < len(sfx):
            x = x[: len(sfx) - j]; sfx[j:j + len(x)] += x * g

    fire0, fire1 = edges[0]
    put("crickets", fire0, 0.12, dur=fire1 - fire0 + 0.3, fade=0.6)
    for k in range(3):
        put("fire", fire0 + k * 2.6, 0.22, dur=2.8, fade=0.3)
    put("meow", edges[1][0] + 2.95, 0.4)                         # Biscuit's yawn
    for n in range(6):                                           # Byte's hops on the little screen
        put("jump", edges[2][0] + n / 1.2 + 0.05, 0.16)
    put("keys", edges[3][0] + 0.4, 0.25)
    put("pop3", edges[4][0], 0.5); put("xylo_up", edges[4][0] + 0.05, 0.45)   # the lift
    put("click", edges[5][0] + 0.5, 0.35); put("pop1", edges[5][0] + 1.2 + 1.3, 0.35)
    put("click", edges[6][0] + 0.5, 0.35); put("pop2", edges[6][0] + 1.2 + 1.3, 0.35)
    put("bell", end_at + 0.2, 0.45); put("pop1", end_at + 0.7, 0.35)
    sf.write(os.path.join(HERE, "sfx.wav"), sfx[: int(D * SR)], SR)
    subprocess.run([PY, os.path.join(SKILL, "scripts/mix.py"), "--video", SILENT, "--music", MUSIC,
                    "--music-edit", os.path.join(HERE, "music-edit.json"), "--sfx", os.path.join(HERE, "sfx.wav"),
                    "--levels", "music=-16,sfx=-21", "--duck-under-sfx", "1", "-o", OUT], check=True)
    print(OUT, "%.2fs" % D)
    print("\nSounds:\n" + "\n".join(CREDITS))


if __name__ == "__main__":
    main()
