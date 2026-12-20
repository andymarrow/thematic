#!/usr/bin/env bash
# Makes Floofs' three Linux downloads from the app folder Gradle builds (:desktop:createDistributable):
#   Floofs.AppImage   one file for any Linux: download, open, done
#   Floofs.deb        Ubuntu, Mint, Debian, Pop!_OS, Zorin, elementary
#   Floofs.rpm        Fedora, openSUSE
#   Floofs.pkg.tar.zst  Arch, Omarchy, Manjaro, EndeavourOS
# (plain names: they're what people see in their Downloads folder)
# into desktop/build/installer, each with its SHA-256. Needs nfpm and appimagetool on the PATH (or NFPM= and
# APPIMAGETOOL= pointing at them); appimagetool runs without FUSE here (--appimage-extract-and-run).
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
root="$(cd "$here/../../.." && pwd)"
app="$root/desktop/build/compose/binaries/main/app/Floofs"
out="$root/desktop/build/installer"
stage="$root/desktop/build/linux-stage"
ver="$(sed -n 's/^val linuxVersion = "\(.*\)"/\1/p' "$root/desktop/build.gradle.kts")"
nfpm="${NFPM:-nfpm}"
ait="${APPIMAGETOOL:-appimagetool}"
[ -x "$app/bin/Floofs" ] || { echo "no app folder at $app: run ./gradlew :desktop:createDistributable first" >&2; exit 1; }

rm -rf "$stage" && mkdir -p "$stage/icons" "$out"
rm -f "$out"/Floofs.AppImage* "$out"/Floofs.deb* "$out"/Floofs.rpm* "$out"/Floofs.pkg.tar.zst*

# the icon at the sizes desktops ask for, from the 256-pixel one Windows uses too
for s in 48 64 128 256; do
  mkdir -p "$stage/icons/$s"
  if [ "$s" = 256 ]; then cp "$root/desktop/icon/Floofs-win.png" "$stage/icons/$s/app.thematic.floofs.png"
  else convert "$root/desktop/icon/Floofs-win.png" -filter Lanczos -resize "${s}x${s}" "$stage/icons/$s/app.thematic.floofs.png"; fi
done
sed "s#@EXEC@#/opt/floofs/bin/Floofs#" "$here/app.thematic.floofs.desktop" > "$stage/app.thematic.floofs.desktop"
sed -e "s#@VERSION@#$ver#" -e "s#@DATE@#$(date -u +%Y-%m-%d)#" "$here/app.thematic.floofs.metainfo.xml" > "$stage/app.thematic.floofs.metainfo.xml"
cp "$here/after-install.sh" "$here/after-remove.sh" "$stage/"

# .deb, .rpm and Arch's package
sed -e "s#\${FLOOFS_VERSION}#$ver#g" -e "s#\${FLOOFS_APP}#$app#g" -e "s#\${FLOOFS_STAGE}#$stage#g" "$here/nfpm.yaml" > "$stage/nfpm.yaml"
"$nfpm" package --config "$stage/nfpm.yaml" --packager deb --target "$out/Floofs.deb"
"$nfpm" package --config "$stage/nfpm.yaml" --packager rpm --target "$out/Floofs.rpm"
"$nfpm" package --config "$stage/nfpm.yaml" --packager archlinux --target "$out/Floofs.pkg.tar.zst"

# the AppImage: the app folder inside, its entry and icon at the top
appdir="$stage/Floofs.AppDir"
mkdir -p "$appdir/usr/lib" "$appdir/usr/share/applications" "$appdir/usr/share/metainfo"
cp -a "$app" "$appdir/usr/lib/floofs"
cp "$here/AppRun" "$appdir/AppRun"
sed "s#@EXEC@#floofs#" "$here/app.thematic.floofs.desktop" > "$appdir/app.thematic.floofs.desktop"
cp "$appdir/app.thematic.floofs.desktop" "$appdir/usr/share/applications/"
cp "$stage/app.thematic.floofs.metainfo.xml" "$appdir/usr/share/metainfo/"
cp "$stage/icons/256/app.thematic.floofs.png" "$appdir/app.thematic.floofs.png"
ln -sf app.thematic.floofs.png "$appdir/.DirIcon"
for s in 48 64 128 256; do mkdir -p "$appdir/usr/share/icons/hicolor/${s}x${s}/apps"; cp "$stage/icons/$s/app.thematic.floofs.png" "$appdir/usr/share/icons/hicolor/${s}x${s}/apps/"; done
ARCH=x86_64 "$ait" --appimage-extract-and-run --no-appstream "$appdir" "$out/Floofs.AppImage"

cd "$out"
for f in Floofs.AppImage Floofs.deb Floofs.rpm Floofs.pkg.tar.zst; do
  sha256sum "$f" > "$f.sha256"
  echo "$f $(stat -c %s "$f") bytes, SHA-256 $(cut -d' ' -f1 "$f.sha256")"
done
