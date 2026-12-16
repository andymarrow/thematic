#!/usr/bin/env bash
# Makes the Mac app's little sounds (desktop/src/main/resources/sounds/*.wav) from packs on colors.et/sounds.
# Downloads go to a temporary folder, never into git; only the short, quiet, trimmed results are kept.
#   desktop/sounds/make-sounds.sh
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
repo="$(cd "$here/../.." && pwd)"
out="$repo/desktop/src/main/resources/sounds"
tmp="$(mktemp -d)"; trap 'rm -rf "$tmp"' EXIT
colors="$repo/.claude/skills/colors-sounds/scripts/colors.py"
for u in \
  https://opengameart.org/content/3-pop-sounds \
  https://opengameart.org/content/squeak-toy-sounds \
  https://opengameart.org/content/swishes-sound-pack \
  https://opengameart.org/content/childrens-xylophone \
  https://opengameart.org/content/meow \
  https://opengameart.org/content/51-ui-sound-effects-buttons-switches-and-clicks \
  https://opengameart.org/content/fantozzis-footsteps-grasssand-stone \
  https://opengameart.org/content/cute-cartoon-jump-sound-effect \
  https://opengameart.org/content/shimmer-glitter-magic; do
  python3 "$colors" fetch "$u" "$tmp" > /dev/null
done
mkdir -p "$out"
# name  source  start  length  low-pass  volume (dB, after the loudness is evened out)
make() {
  local name="$1" src="$2" ss="$3" t="$4" lp="$5" vol="$6"
  ffmpeg -v error -y -ss "$ss" -t "$t" -i "$tmp/$src" -ac 1 -ar 44100 \
    -af "lowpass=f=$lp,loudnorm=I=-24:TP=-6:LRA=7,volume=${vol}dB,afade=t=in:d=0.004,afade=t=out:st=$(python3 -c "print(max(0.0,$t-0.06))"):d=0.06" \
    -c:a pcm_s16le "$out/$name.wav"
}
make poke   "3-pop-sounds/3pops/pop1.ogg" 0.08 0.26 6000 -2
make poke2  "3-pop-sounds/3pops/pop3.ogg" 0.05 0.24 5000 -4
make grab   "squeak-toy-sounds/squeak toy/squeak toy - squeak2.wav" 0.02 0.19 5200 -6
make fling  "swishes-sound-pack/swishes/swish-9.wav" 0.0 0.2 6000 -6
make land   "fantozzis-footsteps-grasssand-stone/fallfantozi.ogg" 0.42 0.22 2400 -2
make love   "childrens-xylophone/child's_xylophone-1.wav" 0.03 0.7 7000 -6
make meow   "meow/Meow.ogg" 0.0 0.5 5000 -9
make hop    "cute-cartoon-jump-sound-effect/qubodup-cfork-ccby3-jump.flac" 0.0 0.38 6000 -8
make sparkle "shimmer-glitter-magic/shimmer_1.flac" 0.0 0.65 7000 -10
make wear   "51-ui-sound-effects-buttons-switches-and-clicks/rollover1.wav" 0.0 0.2 8000 0
ls -la "$out"
