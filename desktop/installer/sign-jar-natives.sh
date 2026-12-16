#!/bin/bash
# Apple-silicon Macs only load signed code, and that includes the Mac parts packed inside the app's jars (JNA's bridge
# to macOS: windows, the Dock, the menu bar, Accessibility and the floofs' see-through layer). Packaging on an Intel
# Mac leaves them unsigned, and Floofs 1.1.0 then ran with none of it. Sign each one ad hoc, put it back in its jar,
# and check every one of them before the app itself is signed.
#   desktop/installer/sign-jar-natives.sh path/to/Floofs.app
set -euo pipefail
APP="$1"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
count=0
for jar in "$APP"/Contents/app/*.jar; do
  jar_abs=$(cd "$(dirname "$jar")" && pwd)/$(basename "$jar")
  entries=$(unzip -Z1 "$jar_abs" | grep -E '\.(dylib|jnilib)$' | grep -i -E 'darwin|macos|mac/' || true)
  [ -n "$entries" ] || continue
  rm -rf "$work/x" && mkdir -p "$work/x"
  while IFS= read -r e; do
    (cd "$work/x" && unzip -o -q "$jar_abs" "$e")
    codesign --force --sign - "$work/x/$e"
    codesign --verify --verbose=1 "$work/x/$e"
    (cd "$work/x" && zip -q "$jar_abs" "$e")
    echo "signed $(basename "$jar") : $e ($(lipo -archs "$work/x/$e"))"
    count=$((count + 1))
  done <<< "$entries"
done
echo "$count Mac parts inside jars signed"
