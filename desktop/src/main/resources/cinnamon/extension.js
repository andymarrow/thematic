// Floofs' little helper inside Cinnamon (Linux Mint). Cinnamon draws its panel's menus, calendar and tooltips itself,
// above every program's own windows, Floofs' included; while Floofs runs, this tells it where any of them is open, so
// the floofs there step aside until it closes. It does nothing while Floofs isn't running.
const Gio = imports.gi.Gio;
const GLib = imports.gi.GLib;
const PopupMenu = imports.ui.popupMenu;
const Tooltips = imports.ui.tooltips;

const FLOOFS = 'app.thematic.floofs';
let watchId = 0, present = false, timer = 0, last = '';
let open = new Set();
let saved = [];

function later() {
    if (timer) return;
    // once now, once the menu has finished opening and found its place
    send();
    timer = GLib.timeout_add(GLib.PRIORITY_DEFAULT, 250, () => { timer = 0; send(); return GLib.SOURCE_REMOVE; });
}

function send() {
    if (!present) return;
    const rects = [];
    for (const a of open) {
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
    watchId = Gio.bus_watch_name(Gio.BusType.SESSION, FLOOFS, Gio.BusNameWatcherFlags.NONE,
        () => { present = true; last = ''; send(); }, () => { present = false; });
}

function disable() {
    for (const [proto, name, orig] of saved) proto[name] = orig;
    saved = [];
    if (watchId) { Gio.bus_unwatch_name(watchId); watchId = 0; }
    if (timer) { GLib.source_remove(timer); timer = 0; }
    open.clear();
    present = false;
}
