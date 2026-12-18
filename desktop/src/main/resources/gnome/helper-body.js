// Floofs' little helper inside GNOME Shell. On GNOME's Wayland desktop, Floofs (an X program there) can't see the other
// apps' windows by itself; the Shell can. While Floofs is running, this sends it where the windows are, front to back,
// which one is in front and whether it fills the screen: boxes only, never titles or contents. When Floofs isn't
// running it does nothing at all.
const FLOOFS = 'app.thematic.floofs';
let watchId = 0, timer = 0, last = '', present = false;
let sigs = [], winSigs = new Map();

function later() {
    if (timer) return;
    timer = GLib.timeout_add(GLib.PRIORITY_DEFAULT, 60, () => { timer = 0; send(); return GLib.SOURCE_REMOVE; });
}

function send() {
    if (!present) return;
    const ws = global.workspace_manager.get_active_workspace();
    const focus = global.display.focus_window;
    const out = [];
    for (const actor of global.get_window_actors()) {
        const w = actor.meta_window;
        if (!w || w.is_override_redirect()) continue;
        const t = w.get_window_type();
        if (t !== Meta.WindowType.NORMAL && t !== Meta.WindowType.DIALOG && t !== Meta.WindowType.MODAL_DIALOG) continue;
        const r = w.get_frame_rect();
        out.push({
            id: String(w.get_id()), x: r.x, y: r.y, w: r.width, h: r.height, cls: w.get_wm_class() || '',
            dock: false, full: w.is_fullscreen(), min: w.minimized,
            here: w.is_on_all_workspaces() || w.get_workspace() === ws, front: w === focus,
        });
    }
    let area = null;
    try {
        const a = ws.get_work_area_for_monitor(global.display.get_primary_monitor());
        area = { x: a.x, y: a.y, w: a.width, h: a.height };
    } catch (e) {}
    const json = JSON.stringify({ windows: out, area, screen: { w: global.stage.width, h: global.stage.height } });
    if (json === last) return;
    last = json;
    Gio.DBus.session.call(FLOOFS, '/KWin', 'app.thematic.Floofs', 'Windows', new GLib.Variant('(s)', [json]),
        null, Gio.DBusCallFlags.NO_AUTO_START, 1000, null, null);
}

function watchWindow(w) {
    if (!w || winSigs.has(w)) return;
    const ids = ['position-changed', 'size-changed', 'notify::minimized', 'notify::fullscreen', 'workspace-changed']
        .map(s => { try { return w.connect(s, later); } catch (e) { return 0; } }).filter(id => id);
    ids.push(w.connect('unmanaged', () => { unwatchWindow(w); later(); }));
    winSigs.set(w, ids);
}

function unwatchWindow(w) {
    const ids = winSigs.get(w);
    if (ids) for (const id of ids) try { w.disconnect(id); } catch (e) {}
    winSigs.delete(w);
}

function hook() {
    const d = global.display, wm = global.workspace_manager;
    sigs.push([d, d.connect('window-created', (_d, w) => { watchWindow(w); later(); })]);
    sigs.push([d, d.connect('restacked', later)]);
    sigs.push([d, d.connect('notify::focus-window', later)]);
    sigs.push([d, d.connect('in-fullscreen-changed', later)]);
    sigs.push([wm, wm.connect('active-workspace-changed', later)]);
    for (const a of global.get_window_actors()) watchWindow(a.meta_window);
    last = '';
    later();
}

function unhook() {
    for (const [o, id] of sigs) try { o.disconnect(id); } catch (e) {}
    sigs = [];
    for (const w of [...winSigs.keys()]) unwatchWindow(w);
    if (timer) { GLib.source_remove(timer); timer = 0; }
}

function start() {
    watchId = Gio.bus_watch_name(Gio.BusType.SESSION, FLOOFS, Gio.BusNameWatcherFlags.NONE,
        () => { present = true; hook(); }, () => { present = false; unhook(); });
}

function stop() {
    if (watchId) { Gio.bus_unwatch_name(watchId); watchId = 0; }
    present = false;
    unhook();
}
