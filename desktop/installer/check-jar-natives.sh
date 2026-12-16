#!/bin/bash
# Fails when any Mac part inside the app's jars is unsigned (an Apple-silicon Mac would refuse to load it).
#   desktop/installer/check-jar-natives.sh path/to/Floofs.app
set -euo pipefail
APP="$1"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
bad=0
for jar in "$APP"/Contents/app/*.jar; do
  jar_abs=$(cd "$(dirname "$jar")" && pwd)/$(basename "$jar")
  for e in $(unzip -Z1 "$jar_abs" | grep -E '\.(dylib|jnilib)$' | grep -i -E 'darwin|macos|mac/' || true); do
    rm -rf "$work/x" && mkdir -p "$work/x"
    (cd "$work/x" && unzip -o -q "$jar_abs" "$e")
    if codesign --verify "$work/x/$e" 2>/dev/null; then echo "ok   $(basename "$jar") : $e"; else echo "UNSIGNED $(basename "$jar") : $e"; bad=1; fi
  done
done
[ $bad = 0 ] || { echo "::error::Unsigned Mac parts inside the app's jars"; exit 1; }
