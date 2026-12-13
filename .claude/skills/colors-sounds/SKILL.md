---
name: colors-sounds
description: The audio library for every video edit - music beds and sound effects come from colors.et/sounds (6,700+ CC0 and CC BY sounds from OpenGameArt, Kenney, Wikimedia Commons and Kevin MacLeod). Use whenever a video, reel, short, trailer or ad needs music, background audio, sound effects, UI sounds, whooshes, pops, boings or jingles. Search the library, download the files, and produce the credit lines for the post description.
---

# Colors sounds: the audio library

The user's rule: **for any video, music and sound effects come from https://colors.et/sounds.** Do not synthesise
music, do not use other libraries, and never use a voiceover unless the user asks for one. Code-made sounds are only
a fallback for a sound the library truly lacks, and you say so.

Every sound there is CC0 (no credit needed) or CC BY 3.0/4.0 (free to use, edit and sell, with a one-line credit).
The site lists each pack's licence and source link; the files themselves are downloaded from the source
(OpenGameArt, Kenney, Wikimedia Commons, incompetech.com).

## Workflow

```bash
S=~/.claude/skills/colors-sounds/scripts/colors.py      # or .claude/skills/colors-sounds/scripts/colors.py in the repo
python3 $S index                                        # once per machine: caches the library list (title, licence, source)
python3 $S search boing bounce cartoon                  # find packs by keywords (any word matches; ranked)
python3 $S search --music playful happy ukulele         # music beds only
python3 $S fetch https://opengameart.org/content/3-pop-sounds assets/sfx   # download a pack (zips unpacked)
python3 $S music "Monkeys Spinning Monkeys" assets/music # a Kevin MacLeod track by title (from incompetech.com)
python3 $S credits assets/                              # the credit lines for everything fetched, ready to paste
```

`fetch` and `music` write `CREDIT.txt` next to each download (title, author, source, licence). `credits` gathers them.

## Choosing

- **Music:** Kevin MacLeod (599 tracks, CC BY) is the deepest well. Playful and cute: "Monkeys Spinning Monkeys",
  "Fluffing a Duck", "Sneaky Snitch", "Merry Go", "Pixel Peeker Polka", "Carefree", "Wallpaper", "Easy Lemon".
  Run the video-studio skill's `beats.py` on candidates; cut on bar lines; land the track's own ending on the end card.
  Also: "85 Short music jingles" (CC0) for stings and end cards.
- **Cute / cartoon effects:** 3 Pop Sounds (CC0), Squeak toy sounds (CC0), Children's Xylophone (CC0),
  Funny Comic Cartoon Bounce Sound (CC BY), Cartoony Jump and Bounce (CC BY), Cute Cartoon Jump Sound Effect (CC BY),
  Shimmer glitter magic (CC BY), Swishes Sound Pack (CC0), Kenney UI packs (CC0: clicks, switches, rollovers).
- Prefer CC0 when two sounds are equally good: no credit to manage.

## Rules

- Always give the user the credit lines for CC BY sounds (one per line, under "Sounds:") with the video.
- Keep downloads out of git (assets folder in .gitignore); commit the script that fetches them instead.
- Wikimedia Commons rate-limits shared cloud machines (HTTP 429). For Kevin MacLeod use `music` (incompetech.com,
  same licence); for other Commons files retry later, slowly.
- Never send the user's name, email or account names to these sites (generic User-Agent only).
