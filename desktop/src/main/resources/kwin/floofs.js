// Floofs' little helper inside KDE's window manager (KWin). On KDE's Wayland desktop, Floofs (an X program) can't see
// the other apps' windows by itself; KWin can. This sends Floofs where the windows and panels are, front to back,
// which one is in front and whether it fills the screen: boxes only, never titles or contents. Works with KWin 5 and 6.
var floofsSent = "";
var floofsPopsSent = "";

// Plasma's own notifications, menus, tooltips and on-screen messages, and the apps' menus and lists: while one is up,
// the floofs under it step aside (never the floofs' own windows, nor something being dragged)
function floofsPopup(w) {
    if (w.dndIcon || String(w.resourceClass || "").toLowerCase() === "floofs") return false;
    return !!(w.popupWindow || w.notification || w.criticalNotification || w.onScreenDisplay || w.tooltip || w.popupMenu ||
        w.dropdownMenu || w.comboBox);
}

function floofsWindows() {
    return workspace.stackingOrder || workspace.clientList();
}

function floofsOnDesk(w) {
    if (w.onAllDesktops) return true;
    if (w.desktops !== undefined) {
        for (var i = 0; i < w.desktops.length; i++) if (w.desktops[i] === workspace.currentDesktop) return true;
        return false;
    }
    return w.desktop === workspace.currentDesktop;
}

function floofsSend() {
    var list = floofsWindows();
    var active = workspace.activeWindow || workspace.activeClient;
    var out = [];
    var pops = [];
    for (var i = 0; i < list.length; i++) {
        var w = list[i];
        if (!w || w.deleted) continue;
        if (floofsPopup(w) && !w.minimized) {
            var p = w.frameGeometry;
            pops.push([Math.floor(p.x), Math.floor(p.y), Math.ceil(p.x + p.width), Math.ceil(p.y + p.height)]);
            continue;
        }
        var dock = !!w.dock;
        if (!dock && !w.normalWindow && !w.dialog) continue;
        var g = w.frameGeometry;
        out.push({
            id: String(w.internalId || w.windowId || i),
            x: Math.round(g.x), y: Math.round(g.y), w: Math.round(g.width), h: Math.round(g.height),
            cls: String(w.resourceClass || ""),
            dock: dock,
            full: !!w.fullScreen,
            min: !!w.minimized,
            here: floofsOnDesk(w),
            front: w === active
        });
    }
    var area = null;
    try {
        var a = workspace.clientArea(KWin.MaximizeArea, workspace.activeScreen, workspace.currentDesktop);
        area = { x: Math.round(a.x), y: Math.round(a.y), w: Math.round(a.width), h: Math.round(a.height) };
    } catch (e) {}
    var screen = null;
    try { var v = workspace.virtualScreenSize; screen = { w: Math.round(v.width), h: Math.round(v.height) }; } catch (e) {}
    var popsJson = JSON.stringify({ popups: pops, screen: screen });
    if (popsJson !== floofsPopsSent) {
        floofsPopsSent = popsJson;
        callDBus("app.thematic.floofs", "/KWin", "app.thematic.Floofs", "Popups", popsJson);
    }
    var json = JSON.stringify({ windows: out, area: area, screen: screen });
    if (json === floofsSent) return;
    floofsSent = json;
    callDBus("app.thematic.floofs", "/KWin", "app.thematic.Floofs", "Windows", json);
}

function floofsWatch(w) {
    if (!w) return;
    var sig = [w.frameGeometryChanged, w.fullScreenChanged, w.minimizedChanged, w.desktopsChanged, w.desktopChanged, w.stackingOrderChanged];
    for (var i = 0; i < sig.length; i++) if (sig[i] && sig[i].connect) sig[i].connect(floofsSend);
}

var floofsAll = floofsWindows();
for (var i = 0; i < floofsAll.length; i++) floofsWatch(floofsAll[i]);
var floofsAdded = workspace.windowAdded || workspace.clientAdded;
if (floofsAdded) floofsAdded.connect(function (w) { floofsWatch(w); floofsSend(); });
var floofsGone = workspace.windowRemoved || workspace.clientRemoved;
if (floofsGone) floofsGone.connect(floofsSend);
var floofsFront = workspace.windowActivated || workspace.clientActivated;
if (floofsFront) floofsFront.connect(floofsSend);
if (workspace.stackingOrderChanged) workspace.stackingOrderChanged.connect(floofsSend);
if (workspace.currentDesktopChanged) workspace.currentDesktopChanged.connect(floofsSend);
if (workspace.screensChanged) workspace.screensChanged.connect(floofsSend);
floofsSend();
