# A pretend mouse for a headless sway (the build's Hyprland check): commands, one per line, from the named pipe given:
#   move X Y        (screen points)
#   down / up       (the left button)
#   quit
# ci-vptr.py PIPE WIDTH HEIGHT, with GEN pointing at a folder holding "gen", the Python made by pywayland's scanner
# from wayland.xml and wlr-virtual-pointer-unstable-v1.xml.
import os, sys, time
sys.path.insert(0, os.environ.get('GEN', os.path.dirname(os.path.abspath(__file__))))
from pywayland.client import Display
from gen.wayland import WlSeat, WlOutput
from gen.wlr_virtual_pointer_unstable_v1 import ZwlrVirtualPointerManagerV1

fifo = sys.argv[1]
W, H = int(sys.argv[2]), int(sys.argv[3])
d = Display(); d.connect()
reg = d.get_registry()
found = {}
def glob(r, name, iface, version):
    if iface == 'wl_seat' and 'seat' not in found: found['seat'] = r.bind(name, WlSeat, 1)
    if iface == 'zwlr_virtual_pointer_manager_v1': found['vpm'] = r.bind(name, ZwlrVirtualPointerManagerV1, 1)
reg.dispatcher['global'] = glob
d.roundtrip(); d.roundtrip()
vp = found['vpm'].create_virtual_pointer(found['seat'])
d.flush()
def ms(): return int(time.monotonic() * 1000) & 0xffffffff
if not os.path.exists(fifo): os.mkfifo(fifo)
print('virtual pointer ready', flush=True)
while True:
    with open(fifo) as f:
        for line in f:
            p = line.split()
            if not p: continue
            if p[0] == 'quit': sys.exit(0)
            if p[0] == 'move':
                vp.motion_absolute(ms(), int(float(p[1])), int(float(p[2])), W, H); vp.frame()
            elif p[0] == 'down':
                vp.button(ms(), 272, 1); vp.frame()
            elif p[0] == 'up':
                vp.button(ms(), 272, 0); vp.frame()
            d.flush(); d.dispatch(block=False) if hasattr(d, 'dispatch') else None
