#!/usr/bin/env bash
# Runs the installed Floofs on one Linux desktop on a virtual screen and shows it around, the way a person would use
# it: a window to ride, moved and shaken, maximised and back, a floof picked up and thrown, a click next to a floof
# (it must reach the window under it), a full-screen window, a locked screen. Pictures of each moment, a contact
# sheet and a GIF, the log and what it cost go to OUT (default ./linux-<desktop>). Fails when the floofs never come
# out, a click on a floof misses it, or a click beside one doesn't reach the window below.
#
#   ci-desktop.sh xfce       Xfce: a bar along the top, a dock along the bottom, effects on
#   ci-desktop.sh cinnamon   Linux Mint's desktop: a panel along the bottom
#   ci-desktop.sh plain      Openbox with a bottom panel and no effects: see-through windows can't blend there
#   ci-desktop.sh xfce-late  Xfce starting a few seconds after Floofs, as at logging in (its effects come late)
#
# Also: every floof showing must really be drawn (ci-vis.py), Cinnamon restarting brings them back, and when the
# screen itself goes away (logging out) Floofs ends at once without a crash report.
#
# FLOOFS (default /opt/floofs/bin/Floofs) is the program to run; the AppImage works too.
set -uo pipefail
name="${1:-xfce}"
desk="$name"
late=0
[ "$desk" = xfce-late ] && { desk=xfce; late=4; }
here="$(dirname "$(readlink -f "$0")")"
app="${FLOOFS:-/opt/floofs/bin/Floofs}"
out="$(realpath -m "${OUT:-linux-$name}")"
mkdir -p "$out/frames"
export DISPLAY=":${DISPLAY_NUM:-31}"
W=1440; H=900
log="${XDG_STATE_HOME:-$HOME/.local/state}/floofs/Floofs.log"
pos="${XDG_STATE_HOME:-$HOME/.local/state}/floofs/tour.txt"
rm -f "$log" "$pos"
# a build machine isn't a person: Floofs doesn't check in from here
touch "$HOME/.floofs-quiet"

Xvfb "$DISPLAY" -screen 0 ${W}x${H}x24 +extension GLX +extension Composite > "$out/xvfb.log" 2>&1 &
xvfb=$!
sleep 1.5
eval "$(dbus-launch --sh-syntax)"
desktop() {
case "$desk" in
  xfce)
    xfwm4 --compositor=on > "$out/wm.log" 2>&1 &
    sleep 1
    xfce4-panel > "$out/panel.log" 2>&1 &
    export XDG_CURRENT_DESKTOP=XFCE ;;
  cinnamon)
    XDG_SESSION_TYPE=x11 XDG_CURRENT_DESKTOP=X-Cinnamon LIBGL_ALWAYS_SOFTWARE=1 cinnamon --replace > "$out/wm.log" 2>&1 &
    export XDG_CURRENT_DESKTOP=X-Cinnamon ;;
  plain)
    openbox > "$out/wm.log" 2>&1 &
    sleep 1
    mkdir -p "$out/tint2"
    printf 'panel_position = bottom center horizontal\npanel_size = 100%% 40\npanel_items = TSC\nstrut_policy = follow_size\nwm_menu = 0\nsystray_padding = 4 4 4\ntime1_format = %%H:%%M\n' > "$out/tint2/tint2rc"
    tint2 -c "$out/tint2/tint2rc" > "$out/panel.log" 2>&1 &
    export XDG_CURRENT_DESKTOP=Openbox ;;
  *) echo "unknown desktop $desk"; exit 2 ;;
esac
}
[ "$late" = 0 ] && { desktop; sleep 8; }

n=0
frame() { import -window root "$out/frames/$(printf %03d $n)-$1.png" 2> /dev/null; n=$((n + 1)); }
frames() { for _ in $(seq 1 "$2"); do frame "$1"; sleep "$3"; done; }
waitfor() { for _ in $(seq 1 "$2"); do grep -q "$1" "$log" 2> /dev/null && return 0; sleep 1; done; return 1; }
# a floof sitting somewhere easy to reach; else any sitting one (on the wall, under the bar)
floof() { awk -v want="$1" '$4 == "PERCH" && ($5 == "FLOOR" || $5 == "ICON" || $5 == "SHELF" || $5 == want) { print $2, $3; f = 1; exit }
  END { if (!f) while ((getline l < FILENAME) > 0) { split(l, a, " "); if (a[4] == "PERCH") { print a[2], a[3]; exit } } }' "$pos"; }
# every floof showing is really on screen
drawn() {
  python3 "$here/ci-vis.py" > "$out/vis-$1.txt" 2>&1
  if grep -q "not drawn 0$" "$out/vis-$1.txt"; then echo "drawn ($1): $(tail -1 "$out/vis-$1.txt")" | tee -a "$out/checks.txt"
  else echo "::error::Floofs not drawn on $desk ($1): $(tail -1 "$out/vis-$1.txt")"; echo "drawn ($1): FAILED" >> "$out/checks.txt"; ok=0; fi
}
active() { xprop -root _NET_ACTIVE_WINDOW 2> /dev/null | grep -o '0x[0-9a-f]*' | head -1; }

# a starter squad out at once, the window closing after a while, where each floof is written every second
FLOOFS_CHECK=1 FLOOFS_TOUR=1 "$app" > "$out/app.log" 2>&1 &
apppid=$!
ok=1
# at logging in: the desktop (and its compositor) a few seconds behind Floofs
[ "$late" != 0 ] && { sleep "$late"; desktop; sleep 8; }
if ! waitfor "check: window closed" 150; then echo "::error::The floofs never came out on $desk"; ok=0; fi
sleep 2
frames resting 3 0.5
drawn resting

# what it costs when nobody touches it (window closed): CPU over 20 seconds, memory
pid=$(grep -o 'pid [0-9]*' "$log" | head -1 | cut -d' ' -f2)
if [ -n "$pid" ]; then
  t0=$(awk '{print $14 + $15}' "/proc/$pid/stat"); sleep 20; t1=$(awk '{print $14 + $15}' "/proc/$pid/stat")
  hz=$(getconf CLK_TCK); rss=$(awk '/VmRSS/ {print int($2 / 1024)}' "/proc/$pid/status")
  echo "$desk, window closed, the floofs on their own: CPU $(echo "scale=1; 100 * ($t1 - $t0) / $hz / 20" | bc)% of one core, memory $rss MB" | tee "$out/usage.txt"
fi

# a window to sit on, then riding it
xterm -geometry 70x18+220+260 -T Notes -e sleep 900 > /dev/null 2>&1 &
sleep 2; term=$(timeout 20 xdotool search --sync --name '^Notes$' | head -1)
frames window-open 8 0.5
for i in $(seq 0 20); do xdotool windowmove "$term" $((220 + i * 12)) 260; sleep 0.09; [ $((i % 4)) = 0 ] && frame sliding; done
frames slid 4 0.4
for i in $(seq 0 9); do xdotool windowmove "$term" $(( i % 2 ? 520 : 400 )) 260; sleep 0.07; [ $((i % 2)) = 1 ] && frame shaking; done
frames shaken 6 0.4
wmctrl -i -r "$term" -b add,maximized_vert,maximized_horz; frames maximised 5 0.5
wmctrl -i -r "$term" -b remove,maximized_vert,maximized_horz; frames restored 5 0.5

# a click next to a floof goes to the window under it: the terminal (behind another window) comes to the front
xterm -geometry 40x10+900+120 -T Other -e sleep 900 > /dev/null 2>&1 &
sleep 1.5; other=$(timeout 20 xdotool search --sync --name '^Other$' | head -1); xdotool windowactivate "$other" 2> /dev/null; sleep 0.8
geo=$(xdotool getwindowgeometry --shell "$term"); eval "$geo"
cx=$((X + WIDTH / 2)); cy=$((Y + HEIGHT / 2))
xdotool mousemove "$cx" "$cy" click 1; sleep 0.8
if [ "$(printf '%d' "$(active)")" = "$(printf '%d' "$term")" ]; then echo "click-through: a click on the terminal reached it" | tee -a "$out/checks.txt"
else echo "::error::A click on the terminal didn't reach it on $desk"; echo "click-through: FAILED" >> "$out/checks.txt"; ok=0; fi
xdotool windowkill "$other" 2> /dev/null

# pick up a floof and throw it
read -r fx fy < <(floof ICON)
if [ -n "${fx:-}" ]; then
  xdotool mousemove "$fx" "$fy"; sleep 0.3; xdotool mousedown 1
  for i in $(seq 1 12); do xdotool mousemove $((fx - i * 12)) $((fy - i * 30)); sleep 0.03; [ $((i % 4)) = 0 ] && frame dragging; done
  xdotool mouseup 1
  frames thrown 10 0.25
  if grep -q "tour: pressed at $fx,$fy: [A-Z]" "$log"; then echo "a press on a floof reached it" | tee -a "$out/checks.txt"
  else echo "::error::A press on a floof missed it on $desk"; echo "floof press: FAILED" >> "$out/checks.txt"; ok=0; fi
  xdotool mousemove 700 120
else echo "::warning::no floof to throw on $desk"; fi
frames settled 8 0.5

# a full-screen window: they step aside, then come back
wmctrl -i -r "$term" -b add,fullscreen; xdotool windowactivate "$term" 2> /dev/null; frames full-screen 4 0.5
wmctrl -i -r "$term" -b remove,fullscreen; frames after-full-screen 4 0.5

# a locked screen: none of them on it
if command -v i3lock > /dev/null; then
  i3lock -c 2a2840 -n > /dev/null 2>&1 & lk=$!
  sleep 2; frames locked 3 0.5
  kill "$lk" 2> /dev/null; sleep 2; frames unlocked 3 0.5
fi
xdotool windowkill "$term" 2> /dev/null; frames window-closed 4 0.5

# Cinnamon restarting itself (as after an update): the floofs come back, drawn
if [ "$desk" = cinnamon ]; then
  XDG_SESSION_TYPE=x11 XDG_CURRENT_DESKTOP=X-Cinnamon LIBGL_ALWAYS_SOFTWARE=1 cinnamon --replace > "$out/wm2.log" 2>&1 &
  sleep 15; frames restarted 3 0.5
  drawn restarted
fi

# the screen going away (logging out): Floofs ends at once, leaving no crash report behind
kill -9 "$xvfb" 2> /dev/null
gone=no
for _ in $(seq 1 30); do kill -0 "${pid:-$apppid}" 2> /dev/null || { gone=yes; break; }; sleep 0.1; done
crash=$(ls hs_err_pid*.log "$HOME"/hs_err_pid*.log /tmp/floofs-crash-*.log 2> /dev/null | head -1)
if [ "$gone" = yes ] && [ -z "$crash" ]; then echo "screen gone: Floofs ended at once, no crash report" | tee -a "$out/checks.txt"
else echo "::error::When the screen went away on $desk: ended $gone, crash report ${crash:-none}"; echo "screen gone: FAILED" >> "$out/checks.txt"; ok=0; fi
cp "$log" "$out/Floofs.log" 2> /dev/null
# only the Floofs this tour started (another may be running on the same machine)
pkill -P "$apppid" 2> /dev/null; kill "$apppid" 2> /dev/null
grep -E "check: |screen (covered|uncovered|locked|unlocked)|tray:|floof windows" "$out/Floofs.log" | tee "$out/summary.txt"
convert -delay 50 -loop 0 "$out/frames/*.png" -resize 50% "$out/tour.gif" 2> /dev/null
montage "$out/frames/*.png" -label '%t' -tile 6x -geometry 320x200+3+3 -pointsize 11 "$out/sheet.png" 2> /dev/null
if grep -q "a floof is inside its window: 0 of" "$out/Floofs.log"; then echo "::error::The floofs' windows aren't where the floofs are on $desk"; ok=0; fi
kill "$DBUS_SESSION_BUS_PID" 2> /dev/null; rm -f "/tmp/.X${DISPLAY#:}-lock"
[ "$ok" = 1 ]
