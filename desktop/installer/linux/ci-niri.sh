#!/usr/bin/env bash
# Shows Floofs around niri, inside a fresh Arch container, and fails if something's wrong there. niri needs a
# graphics card for a screen of its own, so it runs in a window of a sway with no screen (Mesa's software drawing),
# with Waybar along the top and two terminals side by side, the way niri's own settings start. Floofs asks niri what
# it asks Hyprland (Niri.kt answers in Hyprland's words); X programs, the Floofs window among them, come through
# xwayland-satellite, which niri starts.
#
# Checked: the floofs come out in their own layer (no X windows for them), drawn and taking clicks; what niri's bars
# leave free is measured; the floofs have a room of their own along the bottom, the tiles end above it, and every floof
# on the floor is below them; the Floofs window opens floating in the middle (never as a tile first) and is somewhere
# to sit; a full-screen window and niri's overview hide them; a floating window on an empty workspace is somewhere to
# sit; Floofs and xwayland-satellite are still the same processes after MINUTES; no crash. Pictures (niri's own
# screenshots), the log and the cost go to OUT.
#
#   docker run --rm --cap-add SYS_NICE -v "$PWD:/w" -w /w archlinux:latest bash desktop/installer/linux/ci-niri.sh [OUT] [MINUTES]
#   (sway carries the cap_sys_nice file capability: without --cap-add SYS_NICE it isn't allowed to start)
#   APP="..." runs something else than ./downloads/Floofs.AppImage (a build's own java command, say)
set -u
OUT="${1:-$PWD/linux-niri}"; MIN="${2:-5}"
mkdir -p "$OUT"; OUT="$(cd "$OUT" && pwd)"
fails=0
ok() { echo "ok: $*"; }
bad() { echo "FAIL: $*"; fails=$((fails + 1)); }

if command -v pacman > /dev/null && ! command -v niri > /dev/null; then
  [ -s /etc/pacman.d/gnupg/trustdb.gpg ] || { pacman-key --init > /dev/null 2>&1 && pacman-key --populate archlinux > /dev/null 2>&1; }
  sb=$(pacman -S --help 2>&1 | grep -q -- --disable-sandbox && echo --disable-sandbox)
  pacman -Syu --noconfirm --needed --quiet $sb niri xwayland-satellite xorg-xwayland sway foot waybar mesa python ttf-dejavu \
    libx11 libxext libxrender libxtst libxi libxrandr fontconfig > "$OUT/pacman.log" 2>&1 || { tail -20 "$OUT/pacman.log"; exit 1; }
fi
echo "== $(niri --version), $(pacman -Q xwayland-satellite 2>/dev/null)"

export XDG_RUNTIME_DIR="$OUT/run"; rm -rf "$XDG_RUNTIME_DIR"; mkdir -p "$XDG_RUNTIME_DIR"; chmod 700 "$XDG_RUNTIME_DIR"
export XDG_STATE_HOME="$OUT/state-home"; rm -rf "$XDG_STATE_HOME"; mkdir -p "$XDG_STATE_HOME"
export LIBGL_ALWAYS_SOFTWARE=1 GALLIUM_DRIVER=llvmpipe
LOG="$XDG_STATE_HOME/floofs/Floofs.log"
TOUR="$XDG_STATE_HOME/floofs/tour.txt"

cat > "$OUT/sway.conf" <<EOF
output HEADLESS-1 resolution 1440x900 background #303030 solid_color
default_border none
xwayland disable
EOF
cat > "$OUT/niri.kdl" <<EOF
input {
    keyboard {
        xkb {
        }
    }
}
layout {
    gaps 16
    center-focused-column "never"
    default-column-width { proportion 0.5; }
    focus-ring {
        width 4
        active-color "#7fc8ff"
        inactive-color "#505050"
    }
    border {
        off
    }
}
spawn-at-startup "waybar"
prefer-no-csd
hotkey-overlay {
    skip-at-startup
}
animations {
    off
}
screenshot-path null
EOF
WLR_BACKENDS=headless WLR_LIBINPUT_NO_DEVICES=1 WLR_RENDERER=pixman sway -c "$OUT/sway.conf" > "$OUT/sway.log" 2>&1 &
SWAY=$!
for _ in $(seq 1 50); do [ -S "$XDG_RUNTIME_DIR/wayland-1" ] && break; sleep 0.1; done
WAYLAND_DISPLAY=wayland-1 niri --config "$OUT/niri.kdl" > "$OUT/niri.log" 2>&1 &
NIRI=$!
for _ in $(seq 1 100); do ls "$XDG_RUNTIME_DIR"/niri.wayland-2.*.sock > /dev/null 2>&1 && break; sleep 0.2; done
export NIRI_SOCKET="$(ls "$XDG_RUNTIME_DIR"/niri.wayland-2.*.sock 2>/dev/null | head -1)" WAYLAND_DISPLAY=wayland-2
[ -S "$NIRI_SOCKET" ] && ok "niri is up" || { bad "niri didn't start: $(tail -5 "$OUT/niri.log")"; kill $SWAY; exit 1; }
export DISPLAY="$(sed -n 's/.*listening on X11 socket: \(:[0-9]*\).*/\1/p' "$OUT/niri.log" | tail -1)"; DISPLAY="${DISPLAY:-:0}"

# niri's answers: one line of JSON each (python's own, nothing to install)
ask() { python3 -I -c '
import json, os, socket, sys
s = socket.socket(socket.AF_UNIX); s.connect(os.environ["NIRI_SOCKET"]); f = s.makefile("rwb")
for q in sys.argv[1:]:
    f.write(q.encode() + b"\n"); f.flush(); print(f.readline().decode().rstrip())' "$@"; }
windows() { ask '"Windows"' | python3 -I -c '
import json, sys
for w in json.loads(sys.stdin.read())["Ok"]["Windows"]:
    l = w["layout"]; print(w["id"], w["app_id"], "float" if w["is_floating"] else "tile", l["tile_size"], l["tile_pos_in_workspace_view"])'; }
idof() { ask '"Windows"' | python3 -I -c "import json,sys; print([w['id'] for w in json.loads(sys.stdin.read())['Ok']['Windows'] if w['app_id']=='$1'][0])"; }
shot() { ask "{\"Action\":{\"ScreenshotScreen\":{\"write_to_disk\":true,\"show_pointer\":false,\"path\":\"$OUT/$1.png\"}}}" > /dev/null; }
satpid() { pgrep -x xwayland-satell | head -1; }
out() { awk '$4!="HIDDEN"' "$TOUR" | wc -l; }

for _ in $(seq 1 50); do ask '"Layers"' | grep -q waybar && break; sleep 0.2; done
foot --app-id termA > /dev/null 2>&1 & sleep 1.5
foot --app-id termB > /dev/null 2>&1 & sleep 2

if [ -n "${APP:-}" ]; then app=($APP)
else chmod +x downloads/Floofs.AppImage; app=(./downloads/Floofs.AppImage --appimage-extract-and-run); fi
touch "$HOME/.floofs-quiet"
FLOOFS_CHECK=1 FLOOFS_QUIET=1 FLOOFS_TOUR=1 FLOOFS_TOUR_MS=500 "${app[@]}" > "$OUT/app.out" 2>&1 &
for _ in $(seq 1 90); do grep -q "floofs' layer" "$LOG" 2> /dev/null && break; sleep 1; done
sleep 8
PID=$(pgrep -f 'app.thematic.desktop.MainKt|/Floofs$' | head -1)
SAT=$(satpid)
grep -q "floofs' layer ready" "$LOG" && ok "the floofs' layer opened" || bad "no layer: $(grep -E 'wayland|layer|niri' "$LOG" | head -3)"
grep -q "floof windows ready" "$LOG" && bad "the floofs fell back to X windows" || ok "no X windows for the floofs"
grep -q "the bars leave" "$LOG" && ok "$(grep 'the bars leave' "$LOG" | tail -1 | sed 's/.*wayland: //')" || bad "what the bars leave free wasn't measured"
# (niri opens it floating: it opens at a fixed size, which it is free of once niri has it floating)
grep -q "the Floofs window can change its size (floating" "$LOG" && ! grep -q "the Floofs window floats" "$LOG" \
  && ok "the Floofs window opened floating, then can change its size" || bad "the Floofs window: $(grep -i 'floofs window' "$LOG" | head -3 | tr '\n' ';')"
windows
mid=$(windows | awk '$2=="Floofs" && $3=="float"' | sed 's/.*\] \[\([0-9.]*\), \([0-9.]*\)\]$/\1 \2/' | python3 -I -c 'import sys; x,y=map(float,sys.stdin.read().split()); print(1 if abs(x-70)<20 and 94<=y<160 else 0)' 2>/dev/null)
[ "$mid" = 1 ] && ok "in the middle, room above it for a floof" || bad "the Floofs window isn't in its place: $(windows | grep Floofs)"
grep "windows here" "$LOG" | grep -q "to sit on (Floofs)" && ok "the Floofs window is somewhere to sit" || bad "the Floofs window was never a seat: $(grep 'windows here' "$LOG" | tail -2 | tr '\n' ';')"
shot 01-window

sleep 5
room=$(sed -n "s/.*the floofs' room along the bottom, \([0-9]*\) points.*/\1/p" "$LOG" | tail -1)
low=$(ask '"Windows"' | python3 -I -c '
import json, sys
t = [w for w in json.loads(sys.stdin.read())["Ok"]["Windows"] if not w["is_floating"]]
print(int(max(46 + w["layout"]["tile_size"][1] if w["layout"]["tile_pos_in_workspace_view"] is None else w["layout"]["tile_pos_in_workspace_view"][1] + w["layout"]["tile_size"][1] for w in t)))')
[ -n "$room" ] && [ "$low" -le $((900 - room)) ] && ok "a room of their own, $room points: the tiles end at $low" || bad "room ${room:-none}, tiles end at $low"

for _ in $(seq 1 40); do grep -q "check: window closed" "$LOG" && break; sleep 1; done
line=$(grep "check: a floof is drawn" "$LOG" | tail -1); echo "  $line"
d=$(echo "$line" | sed -n 's/.*drawn: \([0-9]*\) of \([0-9]*\).*/\1 \2/p'); c=$(echo "$line" | sed -n 's/.*middle: \([0-9]*\) of \([0-9]*\).*/\1 \2/p')
set -- $d; [ -n "${1:-}" ] && [ "$1" -gt 0 ] && [ "$1" = "$2" ] && ok "every floof drawn ($1)" || bad "drawn: $d"
# (one on its way somewhere, in the air, may be a step ahead of where it was last drawn: every one sitting or standing)
moving=$(grep "check: [A-Z][a-z]*/" "$LOG" | tail -n "${2:-0}" | awk '$4!="PERCH" && $4!="WALK"' | wc -l)
set -- $c; [ -n "${1:-}" ] && [ "$1" -gt 0 ] && [ $(( $1 + moving )) -ge "$2" ] && ok "every floof takes clicks ($1 of $2, $moving in the air)" || bad "clickable: $c ($moving in the air)"
sleep 3
shot 02-out; cp "$TOUR" "$OUT/02-tour.txt"
over=$(awk -v low="$low" '$5=="FLOOR" && $3 < low {print $1}' "$TOUR")
[ -z "$over" ] && ok "every floof on the floor is below the tiles" || bad "over the tiles: $over"

A=$(idof termA)
ask "{\"Action\":{\"FocusWindow\":{\"id\":$A}}}" "{\"Action\":{\"FullscreenWindow\":{\"id\":$A}}}" > /dev/null; sleep 3
[ "$(out)" = 0 ] && ok "a full-screen window hides every floof" || bad "full screen: $(tr '\n' ';' < "$TOUR")"
shot 03-full
ask "{\"Action\":{\"FullscreenWindow\":{\"id\":$A}}}" > /dev/null; sleep 3
[ "$(out)" -gt 0 ] && ok "they come back after full screen" || bad "not back after full screen"
ask '{"Action":{"OpenOverview":{}}}' > /dev/null; sleep 3
[ "$(out)" = 0 ] && ok "niri's overview hides every floof" || bad "overview: $(tr '\n' ';' < "$TOUR")"
shot 04-overview
ask '{"Action":{"CloseOverview":{}}}' > /dev/null; sleep 3
[ "$(out)" -gt 0 ] && ok "they come back after the overview" || bad "not back after the overview"

ask '{"Action":{"FocusWorkspace":{"reference":{"Index":2}}}}' > /dev/null
foot --app-id floaty > /dev/null 2>&1 & sleep 2
F=$(idof floaty)
ask "{\"Action\":{\"MoveWindowToFloating\":{\"id\":$F}}}" "{\"Action\":{\"SetWindowWidth\":{\"id\":$F,\"change\":{\"SetFixed\":520}}}}" \
  "{\"Action\":{\"SetWindowHeight\":{\"id\":$F,\"change\":{\"SetFixed\":320}}}}" \
  "{\"Action\":{\"MoveFloatingWindow\":{\"id\":$F,\"x\":{\"SetFixed\":460},\"y\":{\"SetFixed\":380}}}}" > /dev/null
sleep 4
grep "windows here" "$LOG" | tail -1 | grep -q "1 to sit on (floaty)" && ok "a floating window on an empty workspace is somewhere to sit" \
  || bad "no seat: $(grep 'windows here' "$LOG" | tail -1)"
shot 05-seat
ask '{"Action":{"FocusWorkspace":{"reference":{"Index":1}}}}' > /dev/null

echo "== left alone for $MIN minutes"
for m in $(seq 1 "$MIN"); do sleep 60; echo "  minute $m: Floofs $(kill -0 "$PID" 2>/dev/null && echo running || echo GONE), satellite $(satpid)"; done
kill -0 "$PID" 2>/dev/null && ok "Floofs still running after $MIN minutes" || bad "Floofs ended: $(tail -5 "$OUT/app.out")"
[ "$(satpid)" = "$SAT" ] && ok "the same xwayland-satellite all along" || bad "xwayland-satellite started again ($SAT -> $(satpid))"
grep -q "crash:" "$LOG" && bad "a crash in the log: $(grep crash: "$LOG" | head -2)" || ok "no crash in the log"
t0=$(awk '{print $14+$15}' /proc/$PID/stat); sleep 20; t1=$(awk '{print $14+$15}' /proc/$PID/stat)
echo "cost: $(( (t1 - t0) * 100 / $(getconf CLK_TCK) / 20 ))% of one core (software drawing)" | tee "$OUT/cpu.txt"
shot 06-end

kill "$PID" 2>/dev/null; sleep 1
kill $NIRI $SWAY 2>/dev/null; sleep 1
cp "$LOG" "$OUT/Floofs.log" 2>/dev/null
# (the sockets and the rest of the desktop's runtime folder: nothing to keep)
rm -rf "$XDG_RUNTIME_DIR"
grep -E "niri|wayland|layer" "$OUT/Floofs.log" | head -20
echo "$fails failed"
[ "$fails" = 0 ]
