// Floofs' little helper inside Cinnamon (Linux Mint). Cinnamon draws its panel's menus, calendar, tooltips and
// notifications itself, above every program's own windows, Floofs' included; while Floofs runs, this tells it where
// any of them is open, so the floofs there step aside until it closes. It does nothing while Floofs isn't running.
const Gio = imports.gi.Gio;
const GLib = imports.gi.GLib;
const PopupMenu = imports.ui.popupMenu;
const Tooltips = imports.ui.tooltips;
const Main = imports.ui.main;

const FLOOFS = 'app.thematic.floofs';
let watchId = 0, present = false, timer = 0, until = 0, last = '';
let open = new Set();
let saved = [];
let binSigs = [];

// the notification that drops in at the top of the screen, while one shows
function banner() {
    try {
        const b = Main.messageTray._notificationBin;
        return b && b.visible && b.child ? b : null;
    } catch (e) { return null; }
}

function later() {
    send();
    // a menu or banner only gets its place on screen a frame or two after it opens, and then slides or grows:
    // look again every frame until nothing has happened for a moment (only what changed is sent)
    until = GLib.get_monotonic_time() + 400000;
    if (timer) return;
    timer = GLib.timeout_add(GLib.PRIORITY_DEFAULT, 16, () => {
        send();
        if (GLib.get_monotonic_time() < until) return GLib.SOURCE_CONTINUE;
        timer = 0;
        return GLib.SOURCE_REMOVE;
    });
}

function send() {
    if (!present) return;
    const rects = [];
    const shown = banner();
    for (const a of shown ? [...open, shown] : open) {
        try {
            if (!a || !a.visible || !a.mapped) continue;
            const [x, y] = a.get_transformed_position();
            const [w, h] = a.get_transformed_size();
            if (w > 0 && h > 0) rects.push([Math.floor(x), Math.floor(y), Math.ceil(x + w), Math.ceil(y + h)]);
        } catch (e) {}
    }
    const json = JSON.stringify(rects);
    if (json === last) return;
    last = json;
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

function init(meta) {}

function enable() {
    patch(PopupMenu.PopupMenu.prototype, 'open', m => { open.add(m.actor); later(); });
    patch(PopupMenu.PopupMenu.prototype, 'close', m => { open.delete(m.actor); later(); });
    // every kind of tooltip: the panel's own (its applets', the clock's, the tray's) shows itself its own way
    for (const k of Object.keys(Tooltips)) {
        const c = Tooltips[k];
        if (!/Tooltip$/.test(k) || k === 'TooltipBase' || !c || !c.prototype) continue;
        if (Object.prototype.hasOwnProperty.call(c.prototype, 'show')) patch(c.prototype, 'show', t => { if (t._tooltip) { open.add(t._tooltip); later(); } });
        if (Object.prototype.hasOwnProperty.call(c.prototype, 'hide')) patch(c.prototype, 'hide', t => { if (t._tooltip) { open.delete(t._tooltip); later(); } });
    }
    try {
        const b = Main.messageTray._notificationBin;
        if (b) for (const s of ['notify::visible', 'notify::y', 'notify::height', 'notify::child']) binSigs.push(b.connect(s, later));
    } catch (e) {}
    watchId = Gio.bus_watch_name(Gio.BusType.SESSION, FLOOFS, Gio.BusNameWatcherFlags.NONE,
        () => { present = true; last = ''; send(); }, () => { present = false; });
}

function disable() {
    for (const [proto, name, orig] of saved) proto[name] = orig;
    saved = [];
    try { const b = Main.messageTray._notificationBin; for (const id of binSigs) b.disconnect(id); } catch (e) {}
    binSigs = [];
    if (watchId) { Gio.bus_unwatch_name(watchId); watchId = 0; }
    if (timer) { GLib.source_remove(timer); timer = 0; }
    open.clear();
    present = false;
}
