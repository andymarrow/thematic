#!/usr/bin/env bash
# Inside a fresh Linux (a container of Ubuntu, Debian, Fedora, openSUSE...): installs one of Floofs' downloads the
# way a person would (KIND=deb, rpm, arch or appimage, from ./downloads), opens it on a virtual screen and waits for the
# floofs to come out. The package manager brings what the .deb and .rpm need; the AppImage gets only what every
# desktop already has (X, OpenGL, fonts).
set -uo pipefail
kind="${KIND:-deb}"
. /etc/os-release
echo "== $PRETTY_NAME, $kind"
export DEBIAN_FRONTEND=noninteractive
if command -v apt-get > /dev/null; then
  apt-get update -qq > /dev/null
  base="xvfb fonts-dejavu-core x11-utils"
  if [ "$kind" = deb ]; then apt-get install -y -qq ./downloads/Floofs.deb $base > /dev/null || exit 1
  else apt-get install -y -qq $base libx11-6 libxext6 libxrender1 libxtst6 libxi6 libxrandr2 libgl1 libfontconfig1 > /dev/null || exit 1; fi
elif command -v dnf > /dev/null; then
  base="xorg-x11-server-Xvfb dejavu-sans-fonts xdpyinfo"
  if [ "$kind" = rpm ]; then dnf install -y -q ./downloads/Floofs.rpm $base || exit 1
  else dnf install -y -q $base libX11 libXext libXrender libXtst libXi libXrandr mesa-libGL fontconfig || exit 1; fi
elif command -v zypper > /dev/null; then
  base="xorg-x11-server-Xvfb dejavu-fonts xdpyinfo"
  if [ "$kind" = rpm ]; then zypper --non-interactive --quiet install --allow-unsigned-rpm ./downloads/Floofs.rpm $base || exit 1
  else zypper --non-interactive --quiet install $base libX11-6 libXext6 libXrender1 libXtst6 libXi6 libXrandr2 Mesa-libGL1 fontconfig || exit 1; fi
elif command -v pacman > /dev/null; then
  # Arch, and what's built on it (Omarchy, Manjaro, EndeavourOS): Arch's package, or the AppImage
  [ -s /etc/pacman.d/gnupg/trustdb.gpg ] || { pacman-key --init > /dev/null 2>&1 && pacman-key --populate archlinux > /dev/null 2>&1; }
  # (a container may not allow pacman's own download sandbox)
  sb=$(pacman -S --help 2>&1 | grep -q -- --disable-sandbox && echo --disable-sandbox)
  pacman -Syu --noconfirm --needed --quiet $sb xorg-server-xvfb ttf-dejavu xorg-xdpyinfo libx11 libxext libxrender libxtst libxi libxrandr mesa fontconfig > /dev/null || exit 1
  if [ "$kind" = arch ]; then pacman -U --noconfirm --quiet $sb ./downloads/Floofs.pkg.tar.zst || exit 1; pacman -Q floofs; fi
fi

case "$kind" in
  appimage) chmod +x downloads/Floofs.AppImage; app=(./downloads/Floofs.AppImage --appimage-extract-and-run) ;;
  *) test -x /opt/floofs/bin/Floofs || { echo "not installed in /opt/floofs"; exit 1; }
     test -L /usr/bin/floofs && test -f /usr/share/applications/app.thematic.floofs.desktop || { echo "no menu entry or command"; exit 1; }
     app=(floofs) ;;
esac

export DISPLAY=:5
Xvfb :5 -screen 0 1280x800x24 > /tmp/xvfb.log 2>&1 &
for _ in $(seq 1 20); do xdpyinfo > /dev/null 2>&1 && break; sleep 0.5; done
touch "$HOME/.floofs-quiet"
log="$HOME/.local/state/floofs/Floofs.log"
FLOOFS_CHECK=1 "${app[@]}" > /tmp/app.log 2>&1 &
for i in $(seq 1 120); do grep -q "floofs out" "$log" 2> /dev/null && break; sleep 1; done
echo "== after ${i}s:"
cat "$log" 2> /dev/null | head -20
grep -q "floofs out" "$log" 2> /dev/null || {
  echo "== the app said:"; tail -40 /tmp/app.log
  # a crash: Java's own report says which threads were where (the one that crashed first)
  for f in /tmp/floofs-crash-*.log; do [ -f "$f" ] && { echo "== $f:"; sed -n '1,/^Other Threads:/p' "$f" | head -160; }; done
  exit 1
}
