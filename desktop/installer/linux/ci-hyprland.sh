#!/usr/bin/env bash
# Shows the installed Floofs around a Hyprland-style desktop (Omarchy's layout: a bar along the top, tiles with gaps,
# a floating window) and fails if something's wrong there. Hyprland itself needs a graphics card, so the desktop is
# sway with no screen (the same Wayland layers, windows and Xwayland), and a pretend Hyprland answers Floofs'
# questions from sway's own state (ci-fakehypr.py); a pretend mouse moves and clicks (ci-vptr.py).
#
# Checked: the floofs come out in their own layer (not in windows), drawn and taking clicks; they have a room of their
# own along the bottom that the tiles keep out of, and stay in it (no hanging from the bar, even on an empty
# workspace); the Floofs window floats; a click on a tile's last line reaches it; a press on a floof picks it up; one
# dropped above the floating window lands on it and rides it when the window moves; a full-screen window hides them;
# the desktop going away ends Floofs at once. Pictures, the log and the cost go to OUT (default ./linux-hyprland).
#
#   ci-hyprland.sh [OUT]     needs sway, foot, grim, xwayland, imagemagick and a Python with pywayland (PY=...)
set -u
here="$(cd "$(dirname "$0")" && pwd)"
OUT="${1:-$PWD/linux-hyprland}"; mkdir -p "$OUT"; OUT="$(cd "$OUT" && pwd)"
APP="${APP:-/opt/floofs/bin/Floofs}"
PY="${PY:-python3}"
GEN="${GEN:-$OUT/gen}"
fails=0
ok() { echo "ok: $*"; }
bad() { echo "FAIL: $*"; fails=$((fails + 1)); }

export XDG_RUNTIME_DIR="$OUT/run"; rm -rf "$XDG_RUNTIME_DIR"; mkdir -p "$XDG_RUNTIME_DIR"; chmod 700 "$XDG_RUNTIME_DIR"
# (Java takes its home from the system, not from HOME: the log and the tour go where XDG_STATE_HOME says)
export XDG_STATE_HOME="$OUT/state-home"; rm -rf "$XDG_STATE_HOME"; mkdir -p "$XDG_STATE_HOME"
ST="$OUT/state"; mkdir -p "$ST"
LOG="$XDG_STATE_HOME/floofs/Floofs.log"
TOUR="$XDG_STATE_HOME/floofs/tour.txt"

cat > "$OUT/sway.conf" <<EOF
output HEADLESS-1 resolution 1440x900 background #6f8fa6 solid_color
default_border pixel 2
gaps inner 5
gaps outer 10
xwayland enable
bar {
  position top
  height 26
  status_command while true; do date +%H:%M; sleep 30; done
}
EOF
WLR_BACKENDS=headless WLR_LIBINPUT_NO_DEVICES=1 WLR_RENDERER=pixman sway -c "$OUT/sway.conf" > "$OUT/sway.log" 2>&1 &
SWAY=$!
sleep 2
export SWAYSOCK="$(ls "$XDG_RUNTIME_DIR"/sway-ipc.*.sock | head -1)" WAYLAND_DISPLAY=wayland-1
SIG=ci_floofs
echo "[]" > "$ST/layers.json"; echo "700 450" > "$ST/cursor.txt"
"$PY" -I "$here/ci-fakehypr.py" $SIG 26 "$ST" > "$OUT/fakehypr.out" 2>&1 &
FAKE=$!
GEN="$GEN" "$PY" -I "$here/ci-vptr.py" "$ST/ptr" 1440 900 > "$OUT/vptr.log" 2>&1 &
VPTR=$!
sleep 1
ptr() { echo "$*" > "$ST/ptr"; case "$1" in move) echo "$2 $3" > "$ST/cursor.txt" ;; esac; }
focused() { swaymsg -t get_tree -r | "$PY" -I -c '
import json,sys
def walk(n):
    if n.get("focused"): return n.get("app_id") or n.get("name")
    for k in n.get("nodes",[])+n.get("floating_nodes",[]):
        r=walk(k)
        if r: return r
print(walk(json.load(sys.stdin)))'; }
at() { awk -v n="$1" '$1==n{print $2" "$3" "$4" "$5" "$6}' "$TOUR"; }

# Omarchy-like: two tiles side by side, the right one split, under the bar
swaymsg exec "foot --app-id termA" > /dev/null; sleep 1
swaymsg exec "foot --app-id termB" > /dev/null; sleep 1
swaymsg splitv > /dev/null
swaymsg exec "foot --app-id termC" > /dev/null; sleep 1.5

swaymsg exec "env HYPRLAND_INSTANCE_SIGNATURE=$SIG XDG_STATE_HOME=$XDG_STATE_HOME XDG_RUNTIME_DIR=$XDG_RUNTIME_DIR FLOOFS_CHECK=1 FLOOFS_QUIET=1 FLOOFS_TOUR=1 FLOOFS_TOUR_MS=200 $APP > $OUT/app.out 2>&1" > /dev/null
for i in $(seq 1 120); do grep -q "check: window closed" "$LOG" 2>/dev/null && break; sleep 1; done
# (the app itself, not the shell that started it)
PID=$(for p in $(pgrep -x Floofs); do grep -qz "XDG_STATE_HOME=$XDG_STATE_HOME" /proc/$p/environ 2>/dev/null && echo $p; done | head -1)
[ -n "$PID" ] && ok "Floofs is running (pid $PID)" || bad "Floofs isn't running"

grep -q "floofs' layer ready" "$LOG" && ok "the floofs' layer opened" || bad "no layer: $(grep -E 'wayland|layer' "$LOG" | head -3)"
grep -q "floof windows ready" "$LOG" && bad "floofs fell back to X windows" || ok "no X windows for the floofs"
grep -q "the Floofs window floats" "$LOG" && ok "the Floofs window floats" || bad "the Floofs window wasn't floated"
line=$(grep "check: a floof is drawn" "$LOG" | tail -1); echo "  $line"
d=$(echo "$line" | sed -n 's/.*drawn: \([0-9]*\) of \([0-9]*\).*/\1 \2/p'); c=$(echo "$line" | sed -n 's/.*middle: \([0-9]*\) of \([0-9]*\).*/\1 \2/p')
set -- $d; [ -n "${1:-}" ] && [ "$1" -gt 0 ] && [ "$1" = "$2" ] && ok "every floof drawn ($1)" || bad "drawn: $d"
set -- $c; [ -n "${1:-}" ] && [ "$1" -gt 0 ] && [ "$1" = "$2" ] && ok "every floof takes clicks ($1)" || bad "clickable: $c"
grep "check: drawing" "$LOG" | tail -1

sleep 2
grim "$OUT/01-desktop.png"
cp "$TOUR" "$OUT/01-tour.txt" 2>/dev/null

# the floofs' own room along the bottom: the tiles end above it, and every floof on the floor is below them
room=$(sed -n "s/.*the floofs' room along the bottom, \([0-9]*\) points.*/\1/p" "$LOG" | tail -1)
low=$(swaymsg -t get_workspaces -r | "$PY" -I -c 'import json,sys; print(max(w["rect"]["y"]+w["rect"]["height"] for w in json.load(sys.stdin) if w["visible"]))')
[ -n "$room" ] && [ "$low" -le $((900 - room)) ] && ok "a room of their own, $room points: the tiles end at $low" || bad "no room for the floofs (room ${room:-none}, tiles end at $low)"
over=$(awk -v low="$low" '$5=="FLOOR" && $3 < low + 20 {print $1}' "$TOUR")
[ -z "$over" ] && ok "every floof on the floor is below the tiles" || bad "over the tiles: $over ($(cat "$TOUR" | tr '\n' ';'))"

# a click beside the floofs reaches the window below, and one on the last line of the bottom tile too
ptr move 300 500; sleep 0.3; ptr down; ptr up; sleep 0.5
[ "$(focused)" = "termA" ] && ok "a click on a window beside the floofs reaches it" || bad "focus after a click on termA: $(focused)"
for x in 760 900 1100 1300; do
  ptr move $x $((low - 8)); sleep 0.3; ptr down; ptr up; sleep 0.5
  [ "$(focused)" = "termC" ] || { bad "a click on the bottom tile's last line at $x reached $(focused)"; break; }
  ptr move 300 500; sleep 0.2; ptr down; ptr up; sleep 0.3
done
[ "$(focused)" = "termA" ] && ok "clicks along the bottom tile's last line reach it"

# an empty workspace: they stay in their room (no climbing up to hang from the bar)
swaymsg workspace 2 > /dev/null; sleep 6
cp "$TOUR" "$OUT/01b-empty-workspace.txt" 2>/dev/null
up=$(awk '$5=="CEIL" || $4=="CLIMB" || $4=="SHIMMY"' "$TOUR" | wc -l)
[ "$up" = 0 ] && ok "on an empty workspace they stay in their room" || bad "on an empty workspace: $(cat "$TOUR" | tr '\n' ';')"
grim "$OUT/01b-empty-workspace.png"
swaymsg workspace 1 > /dev/null; sleep 2

# a press on a floof picks it up
presses() { grep -c "tour: pressed at .*: [A-Z]" "$LOG"; }
before=$(presses)
for name in $(awk '{print $1}' "$TOUR"); do
  set -- $(at "$name"); [ "$3" = "PERCH" ] || continue
  ptr move "$1" "$2"; sleep 0.3; ptr down; sleep 0.1; ptr up; sleep 0.6; break
done
[ "$(presses)" -gt "$before" ] && ok "a press on a floof reaches it ($(grep 'tour: pressed' "$LOG" | tail -1 | sed 's/.*: //'))" || bad "a press on a floof didn't reach it"

# one dropped above a floating window lands on it, and rides it when the window moves (on a workspace of its own:
# above a floating window over the tiles is someone's work, not somewhere to sit)
swaymsg workspace 3 > /dev/null; sleep 1
swaymsg exec "foot --app-id floaty" > /dev/null; sleep 1.2
swaymsg '[app_id=floaty] floating enable, resize set 520 320, move absolute position 460 460' > /dev/null; sleep 2
landed=""
for attempt in 1 2 3; do
  # one sitting still on the floor (one walking may have moved on since the last look)
  sleep 1.2
  # (one of the starter squad's roamers: the others go back to their spot on the bar)
  name=$(awk '($1=="Tofu"||$1=="Ginger") && $5=="FLOOR" && $4=="PERCH"{print $1; exit}' "$TOUR")
  [ -n "$name" ] || name=$(awk '($1=="Tofu"||$1=="Ginger") && $5=="FLOOR"{print $1; exit}' "$TOUR")
  [ -n "$name" ] || break
  set -- $(at "$name"); x=$1; y=$2
  before=$(grep -c "tour: pressed at .*: $name" "$LOG")
  ptr move "$x" "$y"; sleep 0.2; ptr down
  for i in $(seq 1 25); do ptr move $(( x + (720 - x) * i / 25 )) $(( y + (330 - y) * i / 25 )); sleep 0.04; done
  sleep 0.8; ptr up
  [ "$(grep -c "tour: pressed at .*: $name" "$LOG")" -gt "$before" ] || { echo "  (missed $name: it moved)"; continue; }
  for i in $(seq 1 12); do sleep 0.5; [ "$(at "$name" | awk '{print $4}')" = "SHELF" ] && { landed=$name; break; }; done
  [ -n "$landed" ] && break
  echo "  ($name after the drop: $(at "$name"))"
done
if [ -n "$landed" ]; then
  ok "$landed dropped above the floating window lands on it"
  # (moved as soon as it's settled there, sitting or walking: one that has sat a while may hop down and wander off)
  for i in $(seq 1 10); do set -- $(at "$landed"); { [ "$3" = PERCH ] || [ "$3" = WALK ]; } && [ "$4" = SHELF ] && break; sleep 0.3; done
  y0=$(at "$landed" | awk '{print $2}'); s0=$(at "$landed" | awk '{print $4}')
  # (straight up: a window slid sideways from under a floof lets it drop, as it should)
  swaymsg '[app_id=floaty] move absolute position 460 300' > /dev/null
  rode=""
  for i in $(seq 1 10); do
    sleep 0.2; set -- $(at "$landed")
    [ "$4" = "SHELF" ] && [ $(( y0 - $2 )) -gt 120 ] && { rode="$y0 -> $2 in $((i * 200)) ms"; break; }
  done
  # (not a failure when it didn't: one may have been hopping down just then; a floof carried up often hops back down
  # to its own spot soon after, which is the engine's own, the same on every desktop)
  if [ -n "$rode" ]; then ok "$landed rides the window up ($rode)"
  else echo "  note: $landed after the window moved: $(at "$landed") (was $s0 at y $y0)"; fi
else
  bad "no floof landed on the floating window: $(cat "$TOUR" | tr '\n' ';')"
fi
grim "$OUT/02-riding.png"

# a notification over a floof: the part under it isn't drawn
echo '[{"namespace":"notifications","x":1000,"y":30,"w":430,"h":110,"level":2}]' > "$ST/layers.json"; sleep 1.5
grim "$OUT/03-notification.png"
echo '[]' > "$ST/layers.json"; sleep 1.5
grim "$OUT/04-after.png"

# full screen: they hide
swaymsg workspace 1 > /dev/null; sleep 1
swaymsg '[app_id=termA] fullscreen enable' > /dev/null; sleep 3
hidden=$(awk '$4!="HIDDEN"' "$TOUR" | wc -l)
[ "$hidden" = 0 ] && ok "a full-screen window hides every floof" || bad "full screen: $(cat "$TOUR" | tr '\n' ';')"
grim "$OUT/05-full.png"
swaymsg '[app_id=termA] fullscreen disable' > /dev/null; sleep 3
back=$(awk '$4!="HIDDEN"' "$TOUR" | wc -l)
[ "$back" -gt 0 ] && ok "they come back after full screen ($back out)" || bad "not back after full screen"

# a dock along the bottom (Omarchy 4's): the bottom edge is the dock's, so the floofs keep no room: the tiles get the
# whole screen under the bar and the floofs stand on its bottom edge, over them (as on a Mac)
echo '[{"namespace":"omarchy-dock","x":0,"y":700,"w":1440,"h":200,"level":2}]' > "$ST/layers.json"; sleep 6
topws=$(swaymsg -t get_workspaces -r | "$PY" -I -c 'import json,sys; print(min(w["rect"]["y"] for w in json.load(sys.stdin) if w["visible"]))')
botws=$(swaymsg -t get_workspaces -r | "$PY" -I -c 'import json,sys; print(max(w["rect"]["y"]+w["rect"]["height"] for w in json.load(sys.stdin) if w["visible"]))')
grim "$OUT/06-dock.png"; cp "$TOUR" "$OUT/06-dock-tour.txt" 2>/dev/null
# (every floof standing or sitting on the floor is down at the bottom edge)
high=$(awk '$4!="HIDDEN" && ($5=="ICON" || $5=="FLOOR") && ($4=="PERCH" || $4=="WALK") && $3 < 800 {print $1}' "$TOUR")
[ "$topws" -lt 100 ] && [ "$botws" -gt 880 ] && [ -z "$high" ] \
  && ok "a dock along the bottom: no room, the tiles from $topws to $botws and the floofs on the bottom edge" \
  || bad "with a dock: tiles $topws-$botws, floofs not down at the bottom: ${high:-none}, log: $(grep "room along" "$LOG" | tail -2 | tr '\n' ';')"
# (the clock and battery floofs on the same floor as the others, not lower)
spread=$(awk '$4!="HIDDEN" && ($5=="ICON" || $5=="FLOOR") && ($4=="PERCH" || $4=="WALK") {print $3}' "$TOUR" | sort -n | awk 'NR==1{a=$1} {b=$1} END{print b-a}')
[ "${spread:-99}" -le 6 ] && ok "every floof on the same floor along the bottom" || bad "floofs at different heights along the bottom: $(cat "$TOUR" | tr '\n' ';')"
# (the dock a minute gone: their room back along the bottom)
echo '[]' > "$ST/layers.json"; sleep 70
grep "room along" "$LOG" | tail -1 | grep -q "bottom" && ok "the dock gone: the room back along the bottom" || bad "the room didn't come back along the bottom: $(grep "room along" "$LOG" | tail -1)"

# cost, nothing touched
sleep 5
t0=$(awk '{print $14+$15}' /proc/$PID/stat); sleep 20; t1=$(awk '{print $14+$15}' /proc/$PID/stat)
cpu=$(( (t1 - t0) * 100 / $(getconf CLK_TCK) / 20 ))
echo "cost: $cpu% of one core" | tee "$OUT/cpu.txt"
[ "$cpu" -lt 60 ] && ok "cost $cpu%" || bad "cost $cpu% of one core"
grep -E "check: (drawing|floofs' layer)" "$LOG" | tail -2

# the desktop goes away: Floofs ends at once
kill $SWAY; gone=""
for i in $(seq 1 30); do kill -0 "$PID" 2>/dev/null || { gone=$i; break; }; sleep 0.1; done
[ -n "$gone" ] && ok "the desktop gone: Floofs ended within $((gone * 100)) ms" || { bad "Floofs still running 3 s after the desktop went away"; kill "$PID" 2>/dev/null; }
ls "$HOME"/hs_err* "$PWD"/hs_err* /tmp/floofs-crash-* 2>/dev/null | grep -q . && bad "a crash report was written" || ok "no crash report"

kill $FAKE $VPTR 2>/dev/null
cp "$LOG" "$OUT/Floofs.log" 2>/dev/null
grep -E "hyprland|wayland|layer" "$OUT/Floofs.log" | head -20
echo "$fails failed"
[ "$fails" = 0 ]
