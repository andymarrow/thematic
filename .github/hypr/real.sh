#!/usr/bin/env bash
# Floofs on REAL Hyprland (not sway pretending): runs inside an Arch container on a machine with a virtual screen
# (vkms) and no graphics card, so Hyprland draws in software (Mesa's llvmpipe). Omarchy-like: Waybar along the top,
# two tiles under it, then a pretend Omarchy 4 dock along the bottom. Floofs is installed from Arch's package (or, from
# a build without one, the AppImage).
#
# Looks at, and writes down: Hyprland starting at all; the floofs' layer and its level; the floofs picked up and
# dragged with a pretend mouse, with no window open, with two tiles and with the dock showing; floofs perched on the
# tiles' tops under the bar's empty parts. Pictures (grim), Floofs' log, hyprctl's layers and clients, all in OUT.
#
#   docker run --rm --privileged -v /dev/dri:/dev/dri -v "$PWD:/w" -w /w archlinux:latest bash .github/hypr/real.sh OUT
set -u
OUT="${1:-$PWD/hypr-real}"
mkdir -p "$OUT"; OUT="$(cd "$OUT" && pwd)"
fails=0
ok() { echo "ok: $*" | tee -a "$OUT/checks.txt"; }
bad() { echo "FAIL: $*" | tee -a "$OUT/checks.txt"; fails=$((fails + 1)); }
note() { echo "-- $*" | tee -a "$OUT/checks.txt"; }
keep() {  # whatever happened, keep what Hyprland and Floofs wrote
  cp "${XDG_STATE_HOME:-/nowhere}/floofs/Floofs.log" "$OUT/Floofs.log" 2> /dev/null
  cp "${XDG_RUNTIME_DIR:-/nowhere}"/hypr/*/hyprland.log "$OUT/hyprland.log" 2> /dev/null
  hyprctl layers > "$OUT/layers-end.txt" 2> /dev/null; hyprctl clients > "$OUT/clients-end.txt" 2> /dev/null
  chmod -R a+rw "$OUT" 2> /dev/null
}
trap keep EXIT

[ -s /etc/pacman.d/gnupg/trustdb.gpg ] || { pacman-key --init > /dev/null 2>&1 && pacman-key --populate archlinux > /dev/null 2>&1; }
sb=$(pacman -S --help 2>&1 | grep -q -- --disable-sandbox && echo --disable-sandbox)
pacman -Syu --noconfirm --needed --quiet $sb hyprland waybar foot grim jq python python-pywayland wlr-protocols pkgconf \
  wayland-protocols xorg-xwayland mesa ttf-dejavu otf-font-awesome libx11 libxext libxrender libxtst libxi libxrandr \
  fontconfig > "$OUT/pacman.log" 2>&1 || { tail -20 "$OUT/pacman.log"; exit 1; }
note "$(Hyprland --version | head -1)"

# the virtual screen's card (vkms), and Mesa's software drawing on it
CARD=""
for c in /sys/class/drm/card*; do
  [ -e "$c/device/driver" ] || continue
  drv=$(basename "$(readlink -f "$c/device/driver")"); dev=$(basename "$(readlink -f "$c/device")")
  note "$(basename "$c"): $dev ($drv)"
  # (on newer kernels vkms hangs off the "faux" bus: its device is named vkms, its driver faux_driver)
  { [ "$drv" = vkms ] || [ "$dev" = vkms ]; } && CARD=/dev/dri/$(basename "$c")
done
[ -n "$CARD" ] || { bad "no virtual screen (vkms) here: $(ls -la /dev/dri 2>&1 | tr '\n' ' ')"; exit 1; }
export AQ_DRM_DEVICES="$CARD" LIBGL_ALWAYS_SOFTWARE=1 GALLIUM_DRIVER=llvmpipe LIBSEAT_BACKEND=noop
export XDG_RUNTIME_DIR=/tmp/run; rm -rf "$XDG_RUNTIME_DIR"; mkdir -p "$XDG_RUNTIME_DIR"; chmod 700 "$XDG_RUNTIME_DIR"
export HOME=/tmp/home; rm -rf "$HOME"; mkdir -p "$HOME/.config/waybar" "$HOME/.config/hypr"
# (Java takes its home from the system, not from HOME: Waybar's settings are found where XDG_CONFIG_HOME says)
export XDG_CONFIG_HOME="$HOME/.config"
export XDG_STATE_HOME="$OUT/state-home"; rm -rf "$XDG_STATE_HOME"; mkdir -p "$XDG_STATE_HOME"
LOG="$XDG_STATE_HOME/floofs/Floofs.log"
TOUR="$XDG_STATE_HOME/floofs/tour.txt"

# pywayland's bindings for the pretend mouse and the pretend dock
GEN=/tmp/gen; mkdir -p $GEN/gen
python -m pywayland.scanner -i /usr/share/wayland/wayland.xml \
  /usr/share/wlr-protocols/unstable/wlr-virtual-pointer-unstable-v1.xml \
  /usr/share/wlr-protocols/unstable/wlr-layer-shell-unstable-v1.xml \
  /usr/share/wayland-protocols/stable/xdg-shell/xdg-shell.xml -o $GEN/gen > "$OUT/scanner.log" 2>&1 || { bad "pywayland scanner: $(tail -3 "$OUT/scanner.log")"; }
touch $GEN/gen/__init__.py
export GEN

# Omarchy's Waybar (its modules, along the top)
cat > "$HOME/.config/waybar/config.jsonc" <<'EOF'
{ "layer": "top", "position": "top", "height": 26,
  "modules-left": ["custom/omarchy", "hyprland/workspaces"],
  "modules-center": ["clock", "custom/update", "custom/screenrecording-indicator"],
  "modules-right": ["group/tray-expander", "bluetooth", "network", "pulseaudio", "cpu", "battery"],
  "custom/omarchy": { "format": "O" }, "clock": { "format": "{:%A %H:%M}" } }
EOF
cat > "$HOME/.config/hypr/hyprland.lua" <<'EOF'
hl.monitor({ output = "", mode = "1920x1080@60", position = "auto", scale = 1 })
hl.config({ general = { gaps_in = 5, gaps_out = 10 } })
hl.config({ misc = { disable_hyprland_logo = true, disable_splash_rendering = true, force_default_wallpaper = 0 } })
hl.config({ animations = { enabled = false } })
hl.config({ debug = { disable_logs = false, enable_stdout_logs = true } })
EOF

Hyprland --i-am-really-stupid -c "$HOME/.config/hypr/hyprland.lua" > "$OUT/hyprland.out" 2>&1 &
HPID=$!
for i in $(seq 1 60); do ls "$XDG_RUNTIME_DIR"/hypr/*/.socket.sock > /dev/null 2>&1 && break; sleep 1; done
if ! ls "$XDG_RUNTIME_DIR"/hypr/*/.socket.sock > /dev/null 2>&1; then
  bad "Hyprland didn't start: $(grep -iE 'error|fail|what' "$OUT/hyprland.out" | head -5 | tr '\n' ' ')"
  tail -40 "$OUT/hyprland.out"; exit 1
fi
export HYPRLAND_INSTANCE_SIGNATURE=$(basename "$(dirname "$(ls "$XDG_RUNTIME_DIR"/hypr/*/.socket.sock | head -1)")")
export WAYLAND_DISPLAY=$(ls "$XDG_RUNTIME_DIR" | grep -E '^wayland-[0-9]+$' | head -1)
sleep 2
hyprctl monitors -j > "$OUT/monitors.json"
W=$(jq '.[0].width' "$OUT/monitors.json"); H=$(jq '.[0].height' "$OUT/monitors.json")
ok "real Hyprland is up: $(jq -r '.[0] | "\(.name) \(.width)x\(.height) scale \(.scale)"' "$OUT/monitors.json")"
K=1  # the screen's scale
shot() { grim "$OUT/$1.png" 2> /dev/null || note "no picture $1"; }
run() { hyprctl dispatch "hl.dsp.exec_cmd(\"$1\")" > /dev/null; }

waybar > "$OUT/waybar.log" 2>&1 &
sleep 3
hyprctl monitors -j > "$OUT/monitors-bar.json"
note "with the bar: reserved $(jq -c '.[0].reserved' "$OUT/monitors-bar.json")"

# the pretend mouse
mkfifo /tmp/ptr
python -I /w/desktop/installer/linux/ci-vptr.py /tmp/ptr "$W" "$H" > "$OUT/vptr.log" 2>&1 &
sleep 2
ptr() { echo "$*" > /tmp/ptr; }

# Floofs: Arch's package, installed as on Omarchy (or, from a build that has none, the AppImage unpacked: no FUSE here)
if [ -f /w/downloads/Floofs.pkg.tar.zst ]; then
  pacman -U --noconfirm /w/downloads/Floofs.pkg.tar.zst > "$OUT/install.log" 2>&1 && APP=/usr/bin/floofs \
    || { bad "Arch's package didn't install: $(tail -3 "$OUT/install.log" | tr '\n' ' ')"; exit 1; }
  ok "installed: $(pacman -Q floofs)"
else
  cd /tmp && /w/downloads/Floofs.AppImage --appimage-extract > /dev/null 2>&1; cd /w
  APP=/tmp/squashfs-root/AppRun
  [ -x "$APP" ] || { bad "no AppImage to run"; exit 1; }
fi
# (opened by Hyprland, as from Omarchy's menu: with Hyprland's own settings, the X screen for the Floofs window too)
run "env FLOOFS_CHECK=1 FLOOFS_QUIET=1 FLOOFS_TOUR=1 FLOOFS_TOUR_MS=200 $APP > $OUT/app.out 2>&1"
for i in $(seq 1 120); do grep -q "check: window closed" "$LOG" 2>/dev/null && break; sleep 1; done
grep -q "floofs' layer ready" "$LOG" && ok "the floofs' layer opened" || bad "no layer: $(grep -E 'wayland|layer' "$LOG" | head -3 | tr '\n' ' ')"
grep -q "floof windows ready" "$LOG" && bad "floofs fell back to X windows" || ok "no X windows for the floofs"
hyprctl layers -j > "$OUT/layers-1.json"; hyprctl clients -j > "$OUT/clients-1.json"
shot 01-empty
cp "$TOUR" "$OUT/01-tour.txt" 2> /dev/null

# a drag with the pretend mouse: press on a floof standing on the floor, carry it up, let go
drag() {  # $1: label
  local line name fx fy
  line=$(awk '$4!="HIDDEN" && ($5=="FLOOR" || $5=="ICON") && $4=="PERCH"' "$TOUR" | head -1)
  [ -n "$line" ] || { bad "$1: no floof sitting on the floor to pick up: $(tr '\n' ';' < "$TOUR")"; return; }
  read -r name fx fy _ <<< "$line"
  # (the tour says where in the screen's pixels; the pretend mouse goes by points)
  fx=$(awk -v a="$fx" -v k="$K" 'BEGIN { printf "%d", a / k }'); fy=$(awk -v a="$fy" -v k="$K" 'BEGIN { printf "%d", a / k }')
  local before=$(grep -c "tour: pressed at .*: $name" "$LOG")
  ptr "move $fx $fy"; sleep 0.4; ptr down; sleep 0.2
  for i in $(seq 1 10); do ptr "move $((fx - i * 15)) $((fy - i * 25))"; sleep 0.06; done
  sleep 0.3
  local held=$(awk -v n="$name" '$1==n{print $4}' "$TOUR")
  shot "$1-held"
  ptr up; sleep 1
  [ "$(grep -c "tour: pressed at .*: $name" "$LOG")" -gt "$before" ] \
    && ok "$1: a press on $name reached it (while held: $held)" \
    || bad "$1: a press on $name at $fx,$fy didn't reach it (log: $(grep 'tour: pressed' "$LOG" | tail -1))"
  [ "$held" = DRAG ] && ok "$1: $name followed the mouse" || bad "$1: $name didn't follow the mouse ($held)"
  ptr "move 20 $((H / 2))"
}
drag 02-drag-empty

# two tiles under the bar: perches on their tops where the bar is empty
foot > /dev/null 2>&1 & T1=$!; sleep 1.5; foot > /dev/null 2>&1 & T2=$!; sleep 4
hyprctl clients -j > "$OUT/clients-2.json"
grep "perches on" "$LOG" | tail -1 | tee -a "$OUT/checks.txt"
for i in $(seq 1 24); do awk '$4!="HIDDEN" && $5=="SHELF" && $3 < 60' "$TOUR" | grep -q . && break; sleep 5; done
p=$(awk '$4!="HIDDEN" && $5=="SHELF" && $3 < 60' "$TOUR" | head -1)
[ -n "$p" ] && ok "a floof perched on a tile's top under the bar: $p" || bad "no floof perched under the bar in 2 minutes: $(tr '\n' ';' < "$TOUR")"
shot 03-tiles
drag 04-drag-tiles
# (and then, beside the floofs, a click reaches the window under it: the layer takes clicks only on a floof again)
sleep 1
for t in 0 1; do
  read -r cx cy cpid <<< "$(jq -r ".[$t] | \"\(.at[0] + .size[0] / 2 | floor) \(.at[1] + .size[1] / 2 | floor) \(.pid)\"" "$OUT/clients-2.json")"
  ptr "move $cx $cy"; sleep 0.3; ptr down; sleep 0.1; ptr up; sleep 0.6
  got=$(hyprctl activewindow -j | jq -r .pid)
  [ "$got" = "$cpid" ] && ok "after the drag, a click beside the floofs reaches the window there ($t)" \
    || bad "after the drag, a click at $cx,$cy reached pid $got, not the window there ($cpid)"
done

# the pretend Omarchy dock along the bottom (no windows: Omarchy shows it then): the floofs can still be picked up
kill $T1 $T2 2> /dev/null; sleep 2
python -I /w/.github/hypr/dock.py > "$OUT/dock.log" 2>&1 & DOCK=$!
sleep 8
hyprctl layers -j > "$OUT/layers-dock.json"
grep -E "overlay|top level" "$LOG" | tail -2 | tee -a "$OUT/checks.txt"
lvl=$(jq -r '.. | objects | select(.levels?) | .levels | to_entries[] | select(.value[]?.namespace == "floofs") | .key' "$OUT/layers-dock.json" 2>/dev/null | head -1)
note "floofs' layer level with the dock: ${lvl:-?}"
# Omarchy's stock dock: 9 icons of 48 points in the middle of the bottom edge. No floof sits in front of them (a
# click there is for an app), and a click on one reaches the dock
DL=$(( (W - 432) / 2 )); DR=$(( DL + 432 ))
grep "the dock's icons" "$LOG" | tail -1 | tee -a "$OUT/checks.txt"
infront() { awk -v l="$DL" -v r="$DR" -v k="$K" '$4=="PERCH" && ($5=="FLOOR" || $5=="ICON") && $2 / k > l - 10 && $2 / k < r + 10 {print $1}' "$TOUR" | tr '\n' ' '; }
for i in $(seq 1 30); do sat=$(infront); [ -z "$sat" ] && break; sleep 2; done
[ -z "$sat" ] && ok "no floof sits in front of the dock's icons ($DL..$DR)" || bad "sitting in front of the dock's icons ($DL..$DR): $sat ($(tr '\n' ';' < "$TOUR"))"
shot 05-dock
ptr "move $((W / 2)) $((H - 25))"; sleep 0.3; ptr down; sleep 0.1; ptr up; sleep 0.6
grep -q "dock clicked" "$OUT/dock.log" && ok "a click on the dock's middle icon reaches the dock" || bad "a click on the dock's middle icon didn't reach it"
drag 06-drag-dock
# (one dropped by the dock walks off its icons)
for i in $(seq 1 30); do sat=$(infront); [ -z "$sat" ] && break; sleep 2; done
[ -z "$sat" ] && ok "after the drag, still no floof in front of the dock's icons" || bad "after the drag, sitting in front of the dock's icons: $sat"
shot 06b-dock-after

kill $DOCK 2> /dev/null
sleep 3

# at 1.5x, as on many laptops: drawn at the screen's own pixels, and still picked up
sed -i 's/scale = 1 })/scale = 1.5 })/' "$HOME/.config/hypr/hyprland.lua"; hyprctl reload > /dev/null; sleep 8
hyprctl monitors -j > "$OUT/monitors-scaled.json"
note "now: $(jq -r '.[0] | "\(.width)x\(.height) scale \(.scale)"' "$OUT/monitors-scaled.json")"
LW=$(jq '.[0] | (.width / .scale | round)' "$OUT/monitors-scaled.json"); LH=$(jq '.[0] | (.height / .scale | round)' "$OUT/monitors-scaled.json")
ptr quit; sleep 0.5
python -I /w/desktop/installer/linux/ci-vptr.py /tmp/ptr "$LW" "$LH" >> "$OUT/vptr.log" 2>&1 &
sleep 2; W=$LW; H=$LH; K=$(jq '.[0].scale' "$OUT/monitors-scaled.json")
drawn=$(grep "floofs' layer drawn at" "$LOG" | tail -1)
echo "$drawn" | grep -q "(1.50x)" && ok "at 1.5x: ${drawn#* }" || bad "not redrawn at 1.5x: $drawn"
shot 07-scaled
drag 08-drag-scaled

hyprctl layers -j > "$OUT/layers-end.json"; hyprctl clients -j > "$OUT/clients-end.json"
echo; echo "$fails failed"
exit $fails
