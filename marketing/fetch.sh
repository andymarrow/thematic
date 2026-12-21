#!/usr/bin/env bash
# Downloads the licensed music and sound effects the reels use into marketing/assets/ (kept out of git).
# All were found through colors.et/sounds; licences are listed in each reel's make.py (CREDITS).
set -e
cd "$(dirname "$0")"
mkdir -p assets/music assets/sfx
UA="Mozilla/5.0"
curl -sSL -A "$UA" -o assets/music/Monkeys_Spinning_Monkeys.mp3 "https://incompetech.com/music/royalty-free/mp3-royaltyfree/Monkeys%20Spinning%20Monkeys.mp3"
for slug in 3-pop-sounds squeak-toy-sounds childrens-xylophone funny-comic-cartoon-bounce-sound cartoony-jump-and-bounce \
            cute-cartoon-jump-sound-effect shimmer-glitter-magic 51-ui-sound-effects-buttons-switches-and-clicks; do
  mkdir -p "assets/sfx/$slug"
  for u in $(curl -s -A "$UA" "https://opengameart.org/content/$slug" | grep -oE "https://opengameart.org/sites/default/files/[^\"'<> ]+\.(wav|ogg|mp3|zip)" | sort -u); do
    curl -s -A "$UA" -o "assets/sfx/$slug/$(basename "$u")" "$u"
  done
  (cd "assets/sfx/$slug" && for z in *.zip; do [ -f "$z" ] && unzip -oq "$z"; done; true)
done
python3 ~/.claude/skills/video-studio/scripts/beats.py assets/music/Monkeys_Spinning_Monkeys.mp3 --json assets/music/Monkeys_Spinning_Monkeys.beats.json
python3 ../.claude/skills/colors-sounds/scripts/colors.py fetch https://opengameart.org/content/swishes-sound-pack assets/sfx
python3 ../.claude/skills/colors-sounds/scripts/colors.py fetch https://opengameart.org/content/scratch-speed assets/sfx
python3 ../.claude/skills/colors-sounds/scripts/colors.py fetch https://opengameart.org/content/slide-whistle-down assets/sfx
python3 ../.claude/skills/colors-sounds/scripts/colors.py fetch https://opengameart.org/content/6-short-water-splashes assets/sfx
python3 ../.claude/skills/colors-sounds/scripts/colors.py fetch https://opengameart.org/content/doorbell-ring assets/sfx
python3 ../.claude/skills/colors-sounds/scripts/colors.py fetch https://opengameart.org/content/point-bell assets/sfx
python3 ../.claude/skills/colors-sounds/scripts/colors.py fetch https://opengameart.org/content/fire-crackling assets/sfx
python3 ../.claude/skills/colors-sounds/scripts/colors.py fetch https://opengameart.org/content/meow assets/sfx
python3 ../.claude/skills/colors-sounds/scripts/colors.py fetch https://opengameart.org/content/8-bit-jump-1 assets/sfx
python3 ../.claude/skills/colors-sounds/scripts/colors.py fetch https://opengameart.org/content/mechanical-keyboard-sound assets/sfx
python3 ../.claude/skills/colors-sounds/scripts/colors.py fetch https://opengameart.org/content/crickets assets/sfx
python3 ../.claude/skills/colors-sounds/scripts/colors.py music "Life of Riley" assets/music
