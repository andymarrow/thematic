# A pretend Omarchy 4 dock for the real-Hyprland check, laid out as Omarchy's own (shell/plugins/dock/DockWindow.qml,
# stock settings): a layer along the bottom, "omarchy-dock", 200 points tall and as wide as the screen (room for its
# menus), keeping no room for itself. Its icons: one row in the middle of the bottom edge, 9 slots of 48 points (the
# apps button and Omarchy's eight pinned apps), 51 points tall with the gap at the edge, on a see-through shelf. Only
# the row takes clicks (the rest of the layer lets them through); a click on it is said on the output ("dock clicked").
#   GEN=folder-with-gen python3 dock.py
import mmap, os, sys
sys.path.insert(0, os.environ['GEN'])
from pywayland.client import Display
from gen.wayland import WlCompositor, WlShm, WlSeat
from gen.wlr_layer_shell_unstable_v1 import ZwlrLayerShellV1

SLOTS, SLOT, GAP, ICON = 9, 48, 3, 36

# a click on the icons (the pointer as soon as the seat has one: a pretend mouse may come later)
at = {'x': 0, 'y': 0}
def motion(p, time, x, y): at['x'], at['y'] = x, y
def enter(p, serial, s, x, y): at['x'], at['y'] = x, y
def button(p, serial, time, b, st):
    if st == 1: print(f'dock clicked at {int(at["x"])},{int(at["y"])}', flush=True)
def caps(seat, c):
    if c & 1 and 'ptr' not in g:
        ptr = g['ptr'] = seat.get_pointer()
        ptr.dispatcher['enter'] = enter
        ptr.dispatcher['motion'] = motion
        ptr.dispatcher['button'] = button

d = Display(); d.connect()
reg = d.get_registry(); g = {}
def glob(r, name, iface, version):
    if iface == 'wl_compositor': g['comp'] = r.bind(name, WlCompositor, 4)
    if iface == 'wl_shm': g['shm'] = r.bind(name, WlShm, 1)
    if iface == 'wl_seat' and 'seat' not in g:
        g['seat'] = r.bind(name, WlSeat, 1); g['seat'].dispatcher['capabilities'] = caps
    if iface == 'zwlr_layer_shell_v1': g['ls'] = r.bind(name, ZwlrLayerShellV1, min(version, 4))
reg.dispatcher['global'] = glob
d.roundtrip(); d.roundtrip()
surf = g['comp'].create_surface()
layer = g['ls'].get_layer_surface(surf, None, 2, 'omarchy-dock')
layer.set_anchor(2 | 4 | 8)   # bottom, left, right
layer.set_size(0, 200)
layer.set_exclusive_zone(0)

state = {}
def configure(l, serial, w, h):
    l.ack_configure(serial)
    w = w or 1024; h = h or 200
    stride = w * 4; size = stride * h
    fd = os.memfd_create('dock'); os.ftruncate(fd, size)
    m = mmap.mmap(fd, size)
    bw, bh = SLOTS * SLOT, SLOT + GAP
    bx, by = (w - bw) // 2, h - bh
    clear = b'\x00\x00\x00\x00'
    shelf = b'\x30\x26\x22\xd9'   # the shelf, see-through a little (premultiplied ARGB, little-endian)
    icon = b'\xa0\x8c\x7a\xff'
    # the shelf: 44 tall, 2 below the row's top, 2 wider each side; an icon in the middle of each slot
    sy, sh = by + 2, SLOT - 4
    row_clear = clear * w
    row_shelf = clear * (bx - 2) + shelf * (bw + 4) + clear * (w - bx - bw - 2)
    iy = by + (SLOT - ICON) // 2
    row_icons = bytearray(row_shelf)
    for i in range(SLOTS):
        x0 = bx + i * SLOT + (SLOT - ICON) // 2
        row_icons[x0 * 4:(x0 + ICON) * 4] = icon * ICON
    row_icons = bytes(row_icons)
    for y in range(h):
        m[y * stride:(y + 1) * stride] = row_icons if iy <= y < iy + ICON else row_shelf if sy <= y < sy + sh else row_clear
    pool = g['shm'].create_pool(fd, size)
    buf = pool.create_buffer(0, w, h, stride, 0)   # ARGB8888
    reg_ = g['comp'].create_region(); reg_.add(bx, by, bw, bh)
    surf.set_input_region(reg_)
    surf.attach(buf, 0, 0); surf.damage(0, 0, w, h); surf.commit()
    state['m'] = m; state['buf'] = buf
    print(f'dock shown: {w}x{h}, icons {bw}x{bh} at {bx},{by}', flush=True)
layer.dispatcher['configure'] = configure
surf.commit()
while d.dispatch(block=True) != -1:
    pass
