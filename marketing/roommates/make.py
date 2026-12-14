"""Builds "my phone has tiny roommates now" from real screen recordings of Floofs on a phone.

Footage (not in git): marketing/assets/footage/{home,tour,onboarding}.mp4, recorded on the maker's phone.
Sounds: colors.et/sounds (marketing/fetch.sh). Run: python make.py → marketing/out/roommates.mp4

The edit: nine shots cut on the beat of "Monkeys Spinning Monkeys" (143.5 BPM), joined by quick vertical whips.
Other apps' icons and names on the real home screen are painted over with plain generic icons wherever no
character is in front of them (a clean plate of the wallpaper is made from the recording itself), so no
third-party logos appear. The Floofs icon stays.
"""
import json, os, subprocess
import numpy as np
import soundfile as sf
from PIL import Image, ImageDraw, ImageFilter, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))
A = os.path.join(ROOT, "marketing/assets")
FOOT = os.path.join(A, "footage")
OUTD = os.path.join(ROOT, "marketing/out")
TMP = os.path.join(OUTD, "roommates-frames")
SILENT = os.path.join(OUTD, "roommates-silent.mp4")
OUT = os.path.join(OUTD, "roommates.mp4")
FONT = os.path.join(ROOT, "app/src/main/res/font")
SKILL = os.path.expanduser("~/.claude/skills/video-studio")
PY = os.path.join(SKILL, ".venv/bin/python")
W, H, FPS, SR = 1080, 1920, 30, 48000
SW, SH = 576, 1280                       # the recordings
INK, CREAM, GOLD = (43, 34, 53), (255, 248, 236), (244, 193, 80)
CX = 465
MUSIC = os.path.join(A, "music/Monkeys_Spinning_Monkeys.mp3")
TRACK_END_BAR, TRACK_LEN = 121.974, 125.07
WHIP = 3                                 # frames each side of a cut

# shot: file, source start, speed, beats, crop (cx, cy, w) at start and end, paint icons, caption
SHOTS = [
    ("home", 40.2, 1.0, 6, (288, 700, 576), (300, 600, 470), True, "my phone has tiny roommates now"),
    ("home", 73.6, 1.0, 4, (300, 862, 470), (300, 907, 420), True, None),
    ("onboarding", 33.0, 2.0, 5, (288, 640, 576), (288, 640, 536), False, None),
    ("home", 21.9, 1.1, 7, (288, 640, 480), (288, 640, 400), False, "someone new moved in today"),
    ("tour", 101.8, 2.0, 5, (288, 520, 420), (288, 520, 380), False, "bath day"),
    ("tour", 108.6, 1.2, 3, (288, 520, 380), (288, 520, 380), False, "bath day"),
    ("tour", 111.3, 1.0, 4, (288, 690, 500), (288, 690, 470), False, None),
    ("tour", 127.0, 9.0, 6, (288, 450, 440), (288, 440, 410), False, "dressed up for Christmas"),
    ("tour", 86.0, 1.0, 5, (288, 560, 540), (288, 600, 480), False, "turns out they have a whole town"),
]
END = ("home", 64.0, 1.0, (288, 640, 576), (288, 660, 540), True)

# other apps on the home screen → generic icon (box), and their names → a generic name (label box)
ICONS = [((58, 272, 114, 353), (36, 362, 136, 385), "Radio", (125, 196, 164)),
         ((328, 272, 384, 353), (296, 362, 414, 385), "Videos", (239, 122, 141)),
         ((451, 272, 529, 353), (428, 362, 550, 385), "Files", (111, 127, 216)),
         ((451, 746, 529, 826), (424, 838, 556, 860), "Games", (242, 166, 90)),
         ((48, 905, 124, 985), (30, 996, 142, 1018), "Notes", (183, 156, 224)),
         ((317, 905, 395, 985), (296, 996, 410, 1018), "Calls", (111, 168, 220)),
         ((317, 1122, 393, 1209), None, None, (244, 193, 80))]
CREDITS = [
    '"Monkeys Spinning Monkeys" by Kevin MacLeod (incompetech.com), licensed CC BY 4.0',
    "Swishes, pops, doorbell, bell, water splashes, squeak toy, xylophone: CC0 (OpenGameArt: artisticdude, wubitog, qubodup, haeldb, bart, antumdeluge)",
]
SFX = {
    "swish": "sfx/swishes-sound-pack/swishes/swish-7.wav",
    "pop1": "sfx/3-pop-sounds/3pops/pop1.ogg", "pop2": "sfx/3-pop-sounds/3pops/pop2.ogg", "pop3": "sfx/3-pop-sounds/3pops/pop3.ogg",
    "doorbell": "sfx/doorbell-ring/doorbell-old-tring.ogg",
    "bell": "sfx/point-bell/sd_0.wav",
    "splash": "sfx/6-short-water-splashes/ws.mp3",
    "squeak": "sfx/squeak-toy-sounds/squeak toy/squeak toy - squeak2.wav",
    "xylo_up": "sfx/childrens-xylophone/child's_xylophone-2.wav",
    "xylo": "sfx/childrens-xylophone/child's_xylophone-1.wav",
}


def decode(name, t0, dur_src, speed, n):
    raw = subprocess.run(["ffmpeg", "-v", "error", "-ss", str(t0), "-t", str(dur_src + 0.5), "-i", os.path.join(FOOT, name + ".mp4"),
                          "-vf", f"setpts=(PTS-STARTPTS)/{speed},fps={FPS}", "-f", "rawvideo", "-pix_fmt", "rgb24", "-"],
                         capture_output=True, check=True).stdout
    fr = np.frombuffer(raw, np.uint8).reshape(-1, SH, SW, 3)
    if len(fr) < n:
        fr = np.concatenate([fr, np.repeat(fr[-1:], n - len(fr), 0)])
    return fr[:n]


def painted_plate():
    plate = Image.open(os.path.join(FOOT, "home-plate.png")).convert("RGB")
    d = ImageDraw.Draw(plate)
    f = ImageFont.truetype(os.path.join(FONT, "nunito_semibold.ttf"), 17)
    for box, lab, name, col in ICONS:
        x0, y0, x1, y1 = box
        d.rectangle(box, fill=(0, 0, 0))
        s = min(x1 - x0, y1 - y0) - 6
        cx, cy = (x0 + x1) / 2, (y0 + y1) / 2
        d.rounded_rectangle((cx - s / 2, cy - s / 2, cx + s / 2, cy + s / 2), radius=s * 0.3, fill=col)
        d.rounded_rectangle((cx - s * 0.2, cy - s * 0.2, cx + s * 0.2, cy + s * 0.2), radius=s * 0.08, fill=(255, 255, 255))
        if lab:
            d.rectangle(lab, fill=(0, 0, 0))
            tw = d.textlength(name, font=f)
            d.text(((lab[0] + lab[2]) / 2 - tw / 2, lab[1]), name, font=f, fill=(255, 255, 255))
    return np.asarray(Image.open(os.path.join(FOOT, "home-plate.png")).convert("RGB")).astype(np.int16), np.asarray(plate)


def paint(frame, plate, painted):
    out = frame.copy()
    for box, lab, _, _ in ICONS:
        for b in (box, lab):
            if b is None:
                continue
            x0, y0, x1, y1 = b
            fr = frame[y0:y1, x0:x1].astype(np.int16)
            diff = np.abs(fr - plate[y0:y1, x0:x1]).max(axis=2) > 46          # a character is in front
            m = Image.fromarray((diff * 255).astype(np.uint8)).filter(ImageFilter.MaxFilter(5)).filter(ImageFilter.GaussianBlur(1.2))
            k = (np.asarray(m) / 255.0)[..., None]
            out[y0:y1, x0:x1] = (fr * k + painted[y0:y1, x0:x1] * (1 - k)).astype(np.uint8)
    return out


def ease(x):
    x = min(1.0, max(0.0, x))
    return x * x * (3 - 2 * x)


# the whole app screen, never cropped: the recording sits in a plain phone on cream paper
SCR_H = 1500
SCR_W = round(SCR_H * SW / SH)            # 675
SCR_X = 470 - SCR_W // 2                  # centred left of the platform's right-hand buttons
SCR_Y = 310
BEZ = 16


def _stage():
    rng = np.random.default_rng(7)
    paper = np.full((H, W, 3), (246, 238, 226), np.float32) + rng.normal(0, 3, (H, W, 1))
    bg = Image.fromarray(paper.clip(0, 255).astype(np.uint8))
    d = ImageDraw.Draw(bg)
    d.rounded_rectangle((SCR_X - BEZ, SCR_Y - BEZ, SCR_X + SCR_W + BEZ, SCR_Y + SCR_H + BEZ), radius=74, fill=(23, 19, 31))
    d.rounded_rectangle((SCR_X + SCR_W + BEZ - 2, SCR_Y + 260, SCR_X + SCR_W + BEZ + 6, SCR_Y + 400), radius=4, fill=(23, 19, 31))
    mask = Image.new("L", (SCR_W, SCR_H), 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, SCR_W - 1, SCR_H - 1), radius=60, fill=255)
    return bg, mask


STAGE, SCREEN_MASK = None, None


def shoot(frame, c0, c1, k):
    global STAGE, SCREEN_MASK
    if STAGE is None:
        STAGE, SCREEN_MASK = _stage()
    im = Image.fromarray(frame).resize((SCR_W, SCR_H), Image.LANCZOS).filter(ImageFilter.UnsharpMask(radius=1.5, percent=50, threshold=2))
    out = STAGE.copy()
    out.paste(im, (SCR_X, SCR_Y), SCREEN_MASK)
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
    d.rounded_rectangle((CX - pw / 2, cy - ph / 2, CX + pw / 2, cy + ph / 2), radius=ph / 2, fill=fill + (a,), outline=INK + (a,), width=5)
    d.text((CX - tw / 2, cy - (asc + desc) / 2 + 2), text, font=f, fill=INK + (a,))


def whip(a, b, j, n):
    """A quick vertical whip between two frames: a slides up and smears, b comes in from below."""
    p = (j + 0.5) / n
    off = int(H * (p * p * (3 - 2 * p)))
    c = Image.new("RGB", (W, H))
    c.paste(a, (0, -off)); c.paste(b, (0, H - off))
    blur = int(40 * (1 - abs(2 * p - 1))) + 1
    return c.resize((W, max(1, H // blur)), Image.BILINEAR).resize((W, H), Image.BILINEAR) if blur > 1 else c


def main():
    os.makedirs(TMP, exist_ok=True)
    beats = json.load(open(MUSIC.replace(".mp3", ".beats.json")))
    beat = beats["beat_s"]; track0 = beats["bars"][0]["t"]
    plate, painted = painted_plate()
    cap = ImageFont.truetype(os.path.join(FONT, "fredoka_semibold.ttf"), 52)
    big = ImageFont.truetype(os.path.join(FONT, "fredoka_semibold.ttf"), 110)
    small = ImageFont.truetype(os.path.join(FONT, "nunito_extrabold.ttf"), 46)

    # ---- picture: each shot rendered straight to disk (keeps memory small), whips patched in after
    starts, t = [], 0.0
    plan = [(sh[0], sh[1], sh[2], sh[3] * beat, sh[4], sh[5], sh[6]) for sh in SHOTS]
    end_at = sum(p[3] for p in plan)
    D = end_at + (TRACK_LEN - TRACK_END_BAR) + 0.35
    plan.append((END[0], END[1], END[2], D - end_at, END[3], END[4], END[5]))
    idx = 0
    bounds = []
    for name, t0, speed, dur, c0, c1, icons in plan:
        n = int(round((t + dur) * FPS)) - int(round(t * FPS))
        src = decode(name, t0, dur * speed, speed, n)
        starts.append(t); bounds.append((idx, idx + n))
        for i, fr in enumerate(src):
            shoot(paint(fr, plate, painted) if icons else fr, c0, c1, i / max(1, n - 1)).save(os.path.join(TMP, f"f{idx + i:04d}.png"))
        idx += n; t += dur
    total = idx
    path = lambda i: os.path.join(TMP, f"f{i:04d}.png")
    for k in range(len(bounds) - 1):
        cut = bounds[k][1]
        la, fb = Image.open(path(cut - WHIP - 1)).copy(), Image.open(path(cut + WHIP)).copy()
        for j in range(2 * WHIP):
            whip(la, fb, j, 2 * WHIP).save(path(cut - WHIP + j))
    captions = [(s, s + sh[3] * beat, sh[7]) for s, sh in zip(starts, SHOTS) if sh[7]]
    for i in range(total):
        tt = i / FPS
        img = Image.open(path(i)).convert("RGBA")
        lay = Image.new("RGBA", (W, H), (0, 0, 0, 0))
        d = ImageDraw.Draw(lay)
        for s, e, text in captions:
            k = max(0.0, min(1.0, (tt - s - 0.05) / 0.14, (e - tt - 0.02) / 0.1))
            if k > 0:
                pill(d, text, cap, 215, k)
        if tt >= end_at:
            pill(d, "Floofs", big, 760, max(0, min(1, (tt - end_at - 0.15) / 0.14)), fill=GOLD)
            pill(d, "coming soon to Android", small, 890, max(0, min(1, (tt - end_at - 0.45) / 0.14)))
        img.alpha_composite(lay)
        img.convert("RGB").save(path(i))
    frames = range(total)
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-framerate", str(FPS), "-i", os.path.join(TMP, "f%04d.png"),
                    "-frames:v", str(len(frames)), "-c:v", "libx264", "-pix_fmt", "yuv420p", "-crf", "17", SILENT], check=True)

    # ---- sound
    edit = {"edits": [{"film": [0, end_at], "track": track0, "fade_in": 0.0, "fade_out": 0.05},
                      {"film": [end_at, D], "track": TRACK_END_BAR, "fade_in": 0.03, "fade_out": 0.3}]}
    json.dump(edit, open(os.path.join(HERE, "music-edit.json"), "w"), indent=1)
    sfx = np.zeros((int(D * SR) + SR, 2), np.float32)
    cache = {}

    def put(nm, tt, g=1.0, dur=None):
        if nm not in cache:
            a = subprocess.run(["ffmpeg", "-loglevel", "error", "-i", os.path.join(A, SFX[nm]), "-ac", "2", "-ar", str(SR), "-f", "f32le", "-"],
                               capture_output=True, check=True).stdout
            x = np.frombuffer(a, np.float32).reshape(-1, 2).copy(); cache[nm] = x / (np.abs(x).max() + 1e-9)
        x = cache[nm]
        if dur:
            x = x[: int(dur * SR)].copy(); x[-int(0.05 * SR):] *= np.linspace(1, 0, int(0.05 * SR))[:, None]
        j = int(tt * SR)
        if 0 <= j < len(sfx):
            x = x[: len(sfx) - j]; sfx[j:j + len(x)] += x * g

    for s in starts[1:]:
        put("swish", s - WHIP / FPS, 0.3)
    put("pop1", starts[0] + 0.1, 0.4)                        # hook caption
    put("doorbell", starts[3] + 0.05, 0.4, dur=1.4)           # someone new moved in
    put("pop3", starts[3] + 1.6 / 1.1, 0.55)                  # the box opens
    put("xylo_up", starts[3] + 1.75 / 1.1, 0.45)
    put("squeak", starts[4] + 0.6, 0.3)                       # scrub scrub
    put("splash", starts[5] + 0.1, 0.45, dur=0.7)             # rinse
    put("bell", starts[6] + 0.15, 0.5)                        # the polaroid memory
    put("xylo", starts[7] + 0.1, 0.45)                        # outfits
    put("pop2", starts[8] + 0.1, 0.4)                         # the town
    put("pop3", end_at + 0.15, 0.55); put("pop1", end_at + 0.45, 0.45)
    sf.write(os.path.join(HERE, "sfx.wav"), sfx[: int(D * SR)], SR)
    subprocess.run([PY, os.path.join(SKILL, "scripts/mix.py"), "--video", SILENT, "--music", MUSIC,
                    "--music-edit", os.path.join(HERE, "music-edit.json"), "--sfx", os.path.join(HERE, "sfx.wav"),
                    "--levels", "music=-16,sfx=-19", "--duck-under-sfx", "1", "-o", OUT], check=True)
    print(OUT, "%.2fs" % D)
    print("\nSounds:\n" + "\n".join(CREDITS))


if __name__ == "__main__":
    main()
