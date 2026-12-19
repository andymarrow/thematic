# A pretend Hyprland for the build's check on a headless sway: answers Hyprland's questions (monitors, clients, layers, cursor
# position, a few dispatchers) from sway's own state, and announces window and workspace changes on socket2.
#   fakehypr.py SIG BAR_HEIGHT STATE_DIR
# STATE_DIR/cursor.txt: "x y" (the test harness writes where it put the pointer)
# STATE_DIR/layers.json: extra layers [{"namespace":..,"x":..,"y":..,"w":..,"h":..,"level":2}]
import json, os, socket, subprocess, sys, threading, time

SIG, BAR, ST = sys.argv[1], int(sys.argv[2]), sys.argv[3]
D = os.path.join(os.environ['XDG_RUNTIME_DIR'], 'hypr', SIG)
os.makedirs(D, exist_ok=True)
LOG = open(os.path.join(ST, 'fakehypr.log'), 'a', buffering=1)

def sway(*a):
    return subprocess.run(['swaymsg', *a], capture_output=True, text=True).stdout

def outputs():
    return json.loads(sway('-t', 'get_outputs', '-r') or '[]')

def tree():
    return json.loads(sway('-t', 'get_tree', '-r') or '{}')

def leaves(node, ws=None, out=None, acc=None):
    if acc is None: acc = []
    t = node.get('type')
    if t == 'workspace': ws = node
    if t == 'output': out = node
    kids = node.get('nodes', []) + node.get('floating_nodes', [])
    if t in ('con', 'floating_con') and not kids and node.get('pid'):
        acc.append((node, ws, out))
    for k in kids: leaves(k, ws, out, acc)
    return acc

def mons():
    res = []
    for i, o in enumerate(outputs()):
        if not o.get('active'): continue
        r = o['rect']; m = o.get('current_mode') or {}
        ws = o.get('current_workspace') or '1'
        res.append({'id': i, 'name': o['name'], 'x': r['x'], 'y': r['y'],
                    'width': m.get('width', r['width']), 'height': m.get('height', r['height']),
                    'scale': o.get('scale', 1.0), 'transform': 0, 'focused': o.get('focused', False),
                    'activeWorkspace': {'id': int(ws) if ws.isdigit() else 1, 'name': ws},
                    'specialWorkspace': {'id': 0, 'name': ''}, 'reserved': [0, BAR, 0, 0], 'disabled': False})
    return res

def clients():
    res = []
    n = 1
    for node, ws, out in leaves(tree()):
        r = node['rect']
        wid = int(ws['name']) if ws and ws.get('name', '').isdigit() else -99
        cls = node.get('app_id') or (node.get('window_properties') or {}).get('class') or ''
        res.append({'address': hex(node['id']), 'mapped': True, 'hidden': not node.get('visible', True),
                    'at': [r['x'], r['y']], 'size': [r['width'], r['height']],
                    'workspace': {'id': wid, 'name': str(wid)}, 'floating': node.get('type') == 'floating_con',
                    'pseudo': False, 'monitor': 0, 'class': cls, 'title': node.get('name') or '',
                    'initialClass': cls, 'pid': node.get('pid'), 'xwayland': node.get('shell') == 'xwayland',
                    'pinned': False, 'fullscreen': 2 if node.get('fullscreen_mode') == 1 else 0,
                    'focusHistoryID': 0 if node.get('focused') else (n := n + 1)})
    return res

def layers():
    m = mons()
    out = {}
    extra = []
    try: extra = json.load(open(os.path.join(ST, 'layers.json')))
    except Exception: pass
    for mo in m:
        w = round(mo['width'] / mo['scale'])
        lv = {'0': [], '1': [], '2': [{'address': '0x1', 'x': mo['x'], 'y': mo['y'], 'w': w, 'h': BAR, 'namespace': 'waybar', 'pid': 1}], '3': []}
        for e in extra:
            lv[str(e.get('level', 2))].append({'address': '0x2', 'x': e['x'], 'y': e['y'], 'w': e['w'], 'h': e['h'], 'namespace': e['namespace'], 'pid': 2})
        out[mo['name']] = {'levels': lv}
    return out

def cursor():
    try:
        x, y = open(os.path.join(ST, 'cursor.txt')).read().split()[:2]
        return {'x': float(x), 'y': float(y)}
    except Exception:
        return {'x': 0, 'y': 0}

def dispatch(args):
    LOG.write('dispatch %s\n' % args)
    name, _, rest = args.partition(' ')
    addr = None
    if 'address:' in rest:
        addr = rest.split('address:')[1].split(',')[0].strip()
    sel = '[con_id=%d]' % int(addr, 16) if addr else ''
    if name == 'setfloating': sway(sel + ' floating enable')
    elif name == 'movewindowpixel':
        p = rest.split(',')[0].split()
        if p[0] == 'exact': sway(sel + ' move absolute position %s %s' % (p[1], p[2]))
    elif name == 'resizewindowpixel':
        p = rest.split(',')[0].split()
        if p[0] == 'exact': sway(sel + ' resize set %s %s' % (p[1], p[2]))
    return 'ok'

def answer(cmd):
    cmd = cmd.strip()
    LOG.write('ask %s\n' % cmd)
    if cmd.startswith('j/'):
        what = cmd[2:]
        if what == 'monitors': return json.dumps(mons())
        if what == 'clients': return json.dumps(clients())
        if what == 'layers': return json.dumps(layers())
        if what == 'cursorpos': return json.dumps(cursor())
        if what.startswith('getoption xwayland:force_zero_scaling'):
            return json.dumps({'option': 'xwayland:force_zero_scaling', 'int': int(os.environ.get('FAKE_XZERO', '1')), 'set': True})
        return '{}'
    if cmd.startswith('dispatch '): return dispatch(cmd[9:])
    return 'unknown request'

def serve1():
    p = os.path.join(D, '.socket.sock')
    if os.path.exists(p): os.unlink(p)
    s = socket.socket(socket.AF_UNIX, socket.SOCK_STREAM); s.bind(p); s.listen(16)
    while True:
        c, _ = s.accept()
        try:
            c.settimeout(1.0)
            data = c.recv(65536).decode()
            c.sendall(answer(data).encode())
        except Exception as e:
            LOG.write('error %s\n' % e)
        finally:
            c.close()

subs = []
def serve2():
    p = os.path.join(D, '.socket2.sock')
    if os.path.exists(p): os.unlink(p)
    s = socket.socket(socket.AF_UNIX, socket.SOCK_STREAM); s.bind(p); s.listen(16)
    while True:
        c, _ = s.accept(); subs.append(c)

def say(line):
    LOG.write('event %s\n' % line)
    for c in list(subs):
        try: c.sendall((line + '\n').encode())
        except Exception: subs.remove(c)

def events():
    pr = subprocess.Popen(['swaymsg', '-t', 'subscribe', '-m', '["window","workspace"]'], stdout=subprocess.PIPE, text=True)
    for line in pr.stdout:
        try: e = json.loads(line)
        except Exception: continue
        ch = e.get('change'); con = e.get('container') or {}
        a = hex(con.get('id', 0))
        if 'current' in e:
            say('workspace>>%s' % (e['current'] or {}).get('name', ''))
        elif ch == 'new': say('openwindow>>%s,1,%s,%s' % (a[2:], con.get('app_id') or '', con.get('name') or ''))
        elif ch == 'close': say('closewindow>>%s' % a[2:])
        elif ch == 'focus': say('activewindowv2>>%s' % a[2:])
        elif ch == 'floating': say('changefloatingmode>>%s,%d' % (a[2:], 1 if con.get('type') == 'floating_con' else 0))
        elif ch == 'fullscreen_mode': say('fullscreen>>%d' % (1 if con.get('fullscreen_mode') else 0))
        elif ch == 'move': say('movewindowv2>>%s,1,1' % a[2:])

threading.Thread(target=serve1, daemon=True).start()
threading.Thread(target=serve2, daemon=True).start()
threading.Thread(target=events, daemon=True).start()
# a layer opening or closing (the harness rewrites layers.json): announced
last = None
while True:
    try: cur = open(os.path.join(ST, 'layers.json')).read()
    except Exception: cur = ''
    if cur != last:
        if last is not None: say('openlayer>>notifications' if cur.strip() not in ('', '[]') else 'closelayer>>notifications')
        last = cur
    time.sleep(0.2)
