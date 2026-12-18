# Are the floofs really on screen? For each of Floofs' windows that is showing, compares the pixels where it takes
# clicks (the floof itself) with the colour around the window. A floof that is drawn differs from its surroundings at
# most of those points; one the screen doesn't draw (a compositor that missed its window) shows the background at
# nearly all of them. Prints one line per window and a last line "floof windows N not drawn M".
import collections
from Xlib import X, display
from Xlib.ext import shape

d = display.Display()
root = d.screen().root
W, H = d.screen().width_in_pixels, d.screen().height_in_pixels
img = root.get_image(0, 0, W, H, X.ZPixmap, 0xffffffff)
data = img.data
row = len(data) // H


def at(x, y):
    if 0 <= x < W and 0 <= y < H:
        o = y * row + x * 4
        return bytes(data[o:o + 3])
    return None


shown = missing = 0
for w in root.query_tree().children:
    try:
        a = w.get_attributes()
        cls = w.get_wm_class()
    except Exception:
        continue
    if not (a.override_redirect and cls and cls[1] == "Floofs" and a.map_state == X.IsViewable):
        continue
    g = w.get_geometry()
    rects = [(r.x, r.y, r.width, r.height) for r in w.shape_get_rectangles(shape.SK.Input).rectangles]
    if not rects:
        continue
    shown += 1
    around = collections.Counter()
    for x in range(g.x - 6, g.x + g.width + 6, 3):
        for y in (g.y - 6, g.y + g.height + 5):
            p = at(x, y)
            if p is not None:
                around[p] += 1
    for y in range(g.y - 6, g.y + g.height + 6, 3):
        for x in (g.x - 6, g.x + g.width + 5):
            p = at(x, y)
            if p is not None:
                around[p] += 1
    bg = around.most_common(1)[0][0] if around else None
    points = [(g.x + x, g.y + y) for (rx, ry, rw, rh) in rects for y in range(ry, ry + rh, 3) for x in range(rx, rx + rw, 3)]
    same = sum(1 for (x, y) in points if at(x, y) == bg)
    gone = same > 0.85 * max(1, len(points))
    missing += gone
    print("window %s at %d,%d (%dx%d): %d of %d points show the background: %s" % (
        hex(w.id), g.x, g.y, g.width, g.height, same, len(points), "NOT DRAWN" if gone else "drawn"))
print("floof windows %d not drawn %d" % (shown, missing))
