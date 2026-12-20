# A pretend Omarchy 4 dock for the real-Hyprland check: a layer along the bottom, "omarchy-dock", 200 points tall and as
# wide as the screen (room for its menus), keeping no room for itself, with a dark pill of icons at the bottom middle
# that takes the clicks (the rest of it lets them through), the way Omarchy's own dock is made.
#   GEN=folder-with-gen python3 dock.py
import mmap, os, sys, time
sys.path.insert(0, os.environ['GEN'])
from pywayland.client import Display
from gen.wayland import WlCompositor, WlShm
from gen.wlr_layer_shell_unstable_v1 import ZwlrLayerShellV1, ZwlrLayerSurfaceV1

d = Display(); d.connect()
reg = d.get_registry(); g = {}
def glob(r, name, iface, version):
    if iface == 'wl_compositor': g['comp'] = r.bind(name, WlCompositor, 4)
    if iface == 'wl_shm': g['shm'] = r.bind(name, WlShm, 1)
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
    bw, bh = min(560, w - 40), 64
    bx, by = (w - bw) // 2, h - bh - 8
    row_clear = b'\x00\x00\x00\x00' * w
    row_body = b'\x00\x00\x00\x00' * bx + b'\x30\x26\x22\xff' * bw + b'\x00\x00\x00\x00' * (w - bx - bw)
    for y in range(h): m[y * stride:(y + 1) * stride] = row_body if by <= y < by + bh else row_clear
    pool = g['shm'].create_pool(fd, size)
    buf = pool.create_buffer(0, w, h, stride, 0)   # ARGB8888
    reg_ = g['comp'].create_region(); reg_.add(bx, by, bw, bh)
    surf.set_input_region(reg_)
    surf.attach(buf, 0, 0); surf.damage(0, 0, w, h); surf.commit()
    state['m'] = m; state['buf'] = buf
    print(f'dock shown: {w}x{h}, body {bw}x{bh} at {bx},{by}', flush=True)
layer.dispatcher['configure'] = configure
surf.commit()
while d.dispatch(block=True) != -1:
    pass
