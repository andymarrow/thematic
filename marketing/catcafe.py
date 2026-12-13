"""Cat Café idle clip: paper, shelves, captions over the frames from CatCafeIdleFilm, then mp4.
Run after: ./gradlew :app:testDebugUnitTest --tests app.thematic.marketing.CatCafeIdleFilm
"""
import os, subprocess, sys
import numpy as np
from PIL import Image, ImageDraw, ImageFont

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SRC = os.path.join(ROOT, "app/screenshots/film-catcafe")
TMP = os.path.join(ROOT, "marketing/out/catcafe-frames")
OUT = os.path.join(ROOT, "marketing/out/catcafe-idle.mp4")
FONT = os.path.join(ROOT, "app/src/main/res/font")
W, H, FPS = 1080, 1920, 30
INK = (43, 34, 53)
PAPER = (246, 238, 226)
WOOD, WOOD_EDGE = (214, 170, 122), (176, 128, 84)

def paper():
    rng = np.random.default_rng(7)
    base = np.array(PAPER, np.float32)[None, None, :].repeat(H, 0).repeat(W, 1)
    base += rng.normal(0, 3.2, (H, W, 1))          # fine grain, no gradient
    img = Image.fromarray(base.clip(0, 255).astype(np.uint8))
    d = ImageDraw.Draw(img)
    for y in (1060, 1500):                          # flat shelves under each row
        d.rounded_rectangle((110, y - 2, 920, y + 26), 10, fill=WOOD, outline=INK, width=4)
        d.line((122, y + 14, 908, y + 14), fill=WOOD_EDGE, width=3)
    return img

def centered(d, y, text, font, alpha):
    w = d.textlength(text, font=font)
    x = (W - 150 - w) / 2 + 40                      # centred in the safe area (right column kept clear)
    d.text((x, y), text, font=font, fill=INK + (int(255 * alpha),))

def ease(t, a, b):
    return max(0.0, min(1.0, (t - a) / (b - a)))

def main():
    os.makedirs(TMP, exist_ok=True)
    head = ImageFont.truetype(os.path.join(FONT, "fredoka_semibold.ttf"), 76)
    big = ImageFont.truetype(os.path.join(FONT, "fredoka_semibold.ttf"), 128)
    small = ImageFont.truetype(os.path.join(FONT, "nunito_extrabold.ttf"), 50)
    bg = paper()
    frames = sorted(f for f in os.listdir(SRC) if f.endswith(".png"))
    for i, name in enumerate(frames):
        t = i / FPS
        img = bg.copy().convert("RGBA")
        img.alpha_composite(Image.open(os.path.join(SRC, name)).convert("RGBA"))
        txt = Image.new("RGBA", (W, H), (0, 0, 0, 0))
        d = ImageDraw.Draw(txt)
        hook = 1 - ease(t, 6.6, 7.0)
        if hook > 0:
            centered(d, 330, "POV: four cats moved", head, hook)
            centered(d, 425, "into your phone", head, hook)
        end = ease(t, 7.3, 7.7) * (1 - ease(t, 9.75, 10.0))
        if end > 0:
            centered(d, 300, "Floofs", big, end)
            centered(d, 460, "coming soon to Android", small, end)
        img.alpha_composite(txt)
        img.convert("RGB").save(os.path.join(TMP, f"f{i:04d}.png"))
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-framerate", str(FPS), "-i", os.path.join(TMP, "f%04d.png"),
                    "-c:v", "libx264", "-pix_fmt", "yuv420p", "-crf", "18", "-movflags", "+faststart", OUT], check=True)
    print(OUT)

if __name__ == "__main__":
    main()
