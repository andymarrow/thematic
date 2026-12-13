"""Builds the "8% battery" reel.

1. Frames:  ./gradlew :app:testDebugUnitTest --tests app.thematic.marketing.BatteryFilm  (app/screenshots/film-battery)
2. Voice:   KOKORO_DIR=~/.claude/skills/video-studio/models python voice.py vo/script.json   (video-studio skill)
3. Music:   python music.py           (original, synthesised)
4. Sound:   python sfx.py render sfx.json sfx.wav --duration 18 --key "C major"
5. This:    python make.py            captions burned in, then mix.py puts voice, music and sound on it
Output: marketing/out/battery-8.mp4
"""
import os, subprocess
from PIL import Image, ImageDraw, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))
SRC = os.path.join(ROOT, "app/screenshots/film-battery")
TMP = os.path.join(ROOT, "marketing/out/battery-frames")
SILENT = os.path.join(ROOT, "marketing/out/battery-silent.mp4")
OUT = os.path.join(ROOT, "marketing/out/battery-8.mp4")
FONT = os.path.join(ROOT, "app/src/main/res/font")
SKILL = os.path.expanduser("~/.claude/skills/video-studio")
PY = os.path.join(SKILL, ".venv/bin/python")
W, H, FPS = 1080, 1920, 30
INK = (43, 34, 53, 255)
CREAM = (255, 248, 236, 255)
GOLD = (244, 193, 80, 255)

# one short line at a time, in step with the voice
LINES = [
    ("my phone hit 8%", 0.0, 2.95),
    ("power party!", 3.05, 5.5),
    ("new message? Patches has it", 5.75, 8.0),
    ("don't shake your phone", 8.15, 10.7),
    ("now they walk all the way home", 11.3, 14.3),
]
CX, CY = 465, 330          # centre of the safe area, under the top bar


def pill(d, text, font, cy, k, fill=CREAM, ink=INK):
    """A sticker label: cream, ink outline, no shadow. k = 0..1 pop-in."""
    if k <= 0:
        return
    s = 0.86 + 0.14 * k
    tw = d.textlength(text, font=font)
    asc, desc = font.getmetrics()
    th = asc + desc
    pw, ph = (tw + 64) * s, (th + 30) * s
    box = (CX - pw / 2, cy - ph / 2, CX + pw / 2, cy + ph / 2)
    a = int(255 * min(1, k * 1.5))
    d.rounded_rectangle(box, radius=ph / 2, fill=fill[:3] + (a,), outline=ink[:3] + (a,), width=5)
    f = font.font_variant(size=max(8, int(font.size * s)))
    tw2 = d.textlength(text, font=f)
    d.text((CX - tw2 / 2, cy - (asc + desc) * s / 2 + 2), text, font=f, fill=ink[:3] + (a,))


def ramp(t, a, b, dur=0.14):
    return max(0.0, min(1.0, (t - a) / dur, (b - t) / dur))


def main():
    os.makedirs(TMP, exist_ok=True)
    cap = ImageFont.truetype(os.path.join(FONT, "fredoka_semibold.ttf"), 66)
    big = ImageFont.truetype(os.path.join(FONT, "fredoka_semibold.ttf"), 120)
    small = ImageFont.truetype(os.path.join(FONT, "nunito_extrabold.ttf"), 46)
    frames = sorted(f for f in os.listdir(SRC) if f.endswith(".png"))
    for i, name in enumerate(frames):
        t = i / FPS
        img = Image.open(os.path.join(SRC, name)).convert("RGBA")
        lay = Image.new("RGBA", (W, H), (0, 0, 0, 0))
        d = ImageDraw.Draw(lay)
        for text, a, b in LINES:
            k = ramp(t, a, b)
            if k > 0:
                # close-ups: under the action, in the empty wallpaper; wide shots: at the top
                pill(d, text, cap, 1300 if a < 8 else CY, k)
        k = ramp(t, 14.7, 99)
        if k > 0:
            pill(d, "Floofs", big, 300, k, fill=GOLD)
            k2 = ramp(t, 15.1, 99)
            if k2 > 0:
                pill(d, "coming soon to Android", small, 440, k2)
        img.alpha_composite(lay)
        img.convert("RGB").save(os.path.join(TMP, f"f{i:04d}.png"))
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-framerate", str(FPS), "-i", os.path.join(TMP, "f%04d.png"),
                    "-c:v", "libx264", "-pix_fmt", "yuv420p", "-crf", "17", SILENT], check=True)
    subprocess.run([PY, os.path.join(SKILL, "scripts/mix.py"), "--video", SILENT,
                    "--voice-cues", os.path.join(HERE, "vo/cues.json"),
                    "--music", os.path.join(HERE, "music.wav"),
                    "--sfx", os.path.join(HERE, "sfx.wav"), "-o", OUT], check=True)
    print(OUT)


if __name__ == "__main__":
    main()
