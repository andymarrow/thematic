// Floofs' little helper inside GNOME Shell. On GNOME's Wayland desktop, Floofs (an X program there) can't see the other
// apps' windows by itself; the Shell can. While Floofs is running, this sends it where the windows are, front to back,
// which one is in front and whether it fills the screen: boxes only, never titles or contents. When Floofs isn't
// running it does nothing at all.
// GNOME keeps the floofs above every app window and menu, and draws its own banners, menus and overview there too:
// while one of those or an app's menu or tooltip is up, it sends where, so the floofs there step aside until it's gone.
const FLOOFS = 'app.thematic.floofs';
let watchId = 0, timer = 0, last = '', present = false;
let sigs = [], winSigs = new Map();
let popTimer = 0, popLate = 0, lastPops = '', openMenus = new Set(), saved = [];
const popupKinds = [Meta.WindowType.MENU, Meta.WindowType.DROPDOWN_MENU, Meta.WindowType.POPUP_MENU, Meta.WindowType.COMBO,
    Meta.WindowType.TOOLTIP, Meta.WindowType.NOTIFICATION];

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

function rectOf(a) {
    if (!a || !a.visible || !a.mapped || a.opacity === 0) return null;
    const [x, y] = a.get_transformed_position();
    const [w, h] = a.get_transformed_size();
    if (!(w > 0 && h > 0)) return null;
    return [Math.floor(x), Math.floor(y), Math.ceil(x + w), Math.ceil(y + h)];
}

// once at once, again as it slides into place, and once it has settled
function popsLater() {
    if (!popTimer) popTimer = GLib.timeout_add(GLib.PRIORITY_DEFAULT, 30, () => { popTimer = 0; sendPopups(); return GLib.SOURCE_REMOVE; });
    if (popLate) GLib.source_remove(popLate);
    popLate = GLib.timeout_add(GLib.PRIORITY_DEFAULT, 400, () => { popLate = 0; sendPopups(); return GLib.SOURCE_REMOVE; });
}

function sendPopups() {
    if (!present) return;
    const out = [];
    try { if (Main.overview.visible) out.push([0, 0, global.stage.width, global.stage.height]); } catch (e) {}
    try {
        const bin = Main.messageTray._bannerBin;
        if (bin) for (const c of bin.get_children()) { const r = rectOf(c); if (r) out.push(r); }
    } catch (e) {}
    for (const a of openMenus) { try { const r = rectOf(a); if (r) out.push(r); } catch (e) {} }
    // the apps' own menus, lists and tooltips (X programs' are X windows: Floofs sees those itself)
    for (const actor of global.get_window_actors()) {
        try {
            const w = actor.meta_window;
            if (!w || w.is_override_redirect() || !popupKinds.includes(w.get_window_type()) || !actor.visible) continue;
            const r = w.get_frame_rect();
            if (r.width > 0 && r.height > 0) out.push([r.x, r.y, r.x + r.width, r.y + r.height]);
        } catch (e) {}
    }
    const json = JSON.stringify({ popups: out, screen: { w: global.stage.width, h: global.stage.height } });
    if (json === lastPops) return;
    lastPops = json;
    Gio.DBus.session.call(FLOOFS, '/KWin', 'app.thematic.Floofs', 'Popups', new GLib.Variant('(s)', [json]),
        null, Gio.DBusCallFlags.NO_AUTO_START, 1000, null, null);
}

function patch(proto, name, after) {
    const orig = proto[name];
    if (typeof orig !== 'function') return;
    proto[name] = function () {
        const r = orig.apply(this, arguments);
        try { after(this); } catch (e) {}
        return r;
    };
    saved.push([proto, name, orig]);
}

function watchWindow(w) {
    if (!w || winSigs.has(w)) return;
    const ids = ['position-changed', 'size-changed', 'notify::minimized', 'notify::fullscreen', 'workspace-changed']
        .map(s => { try { return w.connect(s, later); } catch (e) { return 0; } }).filter(id => id);
    ids.push(w.connect('unmanaged', () => { unwatchWindow(w); later(); popsLater(); }));
    if (popupKinds.includes(w.get_window_type())) for (const s of ['position-changed', 'size-changed', 'shown'])
        try { ids.push(w.connect(s, popsLater)); } catch (e) {}
    winSigs.set(w, ids);
}

function unwatchWindow(w) {
    const ids = winSigs.get(w);
    if (ids) for (const id of ids) try { w.disconnect(id); } catch (e) {}
    winSigs.delete(w);
}

function hook() {
    const d = global.display, wm = global.workspace_manager;
    sigs.push([d, d.connect('window-created', (_d, w) => { watchWindow(w); later(); popsLater(); })]);
    sigs.push([d, d.connect('restacked', later)]);
    sigs.push([d, d.connect('notify::focus-window', later)]);
    sigs.push([d, d.connect('in-fullscreen-changed', later)]);
    sigs.push([wm, wm.connect('active-workspace-changed', later)]);
    for (const a of global.get_window_actors()) watchWindow(a.meta_window);
    // GNOME's own: notification banners, every menu (the top bar's, the dock's, the desktop's), the overview
    try {
        const bin = Main.messageTray._bannerBin;
        if (bin) for (const s of ['child-added', 'child-removed', 'notify::y', 'notify::visible'])
            sigs.push([bin, bin.connect(s, popsLater)]);
    } catch (e) {}
    try { for (const s of ['showing', 'shown', 'hiding', 'hidden']) sigs.push([Main.overview, Main.overview.connect(s, popsLater)]); } catch (e) {}
    // the top bar's menus say so themselves too (a few open their own way)
    try {
        for (const k of Object.keys(Main.panel.statusArea)) {
            const m = Main.panel.statusArea[k] && Main.panel.statusArea[k].menu;
            if (m && m.connect && m.actor) sigs.push([m, m.connect('open-state-changed', (_m, on) => { if (on) openMenus.add(m.actor); else openMenus.delete(m.actor); popsLater(); })]);
        }
    } catch (e) {}
    patch(PopupMenu.PopupMenu.prototype, 'open', m => { openMenus.add(m.actor); popsLater(); });
    patch(PopupMenu.PopupMenu.prototype, 'close', m => { openMenus.delete(m.actor); popsLater(); });
    last = '';
    lastPops = '';
    later();
    popsLater();
}

function unhook() {
    for (const [o, id] of sigs) try { o.disconnect(id); } catch (e) {}
    sigs = [];
    for (const w of [...winSigs.keys()]) unwatchWindow(w);
    if (timer) { GLib.source_remove(timer); timer = 0; }
    if (popTimer) { GLib.source_remove(popTimer); popTimer = 0; }
    if (popLate) { GLib.source_remove(popLate); popLate = 0; }
    for (const [proto, name, orig] of saved.reverse()) proto[name] = orig;
    saved = [];
    openMenus.clear();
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
