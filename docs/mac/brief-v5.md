# Mac v5: the Mall, sounds, new packs (research and principles)

The owner (2026-12-16): soft, cute, never-disturbing sounds for the floofs (Mac only); developer and job packs; a Mall
with lots of clothes (hats, glasses, shoes, coats...) that any floof can wear, and movements like Mixamo, everyday and
rare, free ones plus everything with the one-time pass. Mac first; the phone later if it works.

## References → principles → where they show up

| Reference | Principle taken | Where in the Mall |
|---|---|---|
| Dribbble "Indie" character customize (frog-hat kid on a pedestal) | The character stands centre stage; what it wears sits in slots round it | Fitting room on the left: your floof on a little stage, its worn pieces as chips under it; a chip jumps to that shelf |
| Dribbble "Koby saved" bear | Item grid under the character; the main button names the thing ("Equip blue cap") | One button that says what it does: "Wear the beanie", "Teach them Moonwalk" |
| Dribbble Nendoroid "Build your own" | Each part tile shows the part on a face, not an icon | Every clothes tile draws a floof wearing it, in that colour |
| Mixamo (animation library) | A grid of moves where each thumbnail plays; pick one and it plays big on your own character | Moves shelves: hover a tile and its floof does the move; click and your floof does it big in the fitting room |
| Dribbble "Commander" duck shop, Wilds tiers | Rarity colour on special items | Rare moves carry the tier colours we already use for box creatures |
| Dribbble CuddleGift / pastel shops | Colour as dots under one product, not a new product per colour | One tile per piece, colour dots under it (6–10 colourways) |
| Dribbble kids' wardrobe illustration, LEGO parts | Clothes laid out flat by kind, like shelves | "Aisles": Hats, Glasses, Round the neck, Tops & coats, Shoes, Capes & more; then Moves: Everyday, Dance, Tricks, Rare |

UX rules:
- Trying on is free and instant, locked or not: click anything and your floof wears it (or does it) in the fitting room.
  A locked item shows the pass instead of "Wear". People fall for it first; nothing is sold by the piece.
- Prices stay true: free items for everyone, everything else with the $4.99 pass. No coins, no per-item prices.
- Wear it on this floof or on everyone (one switch next to the button).
- Not tabs: one long mall you scroll, with a small directory at the top that jumps to Clothes or Moves, and a search box.
- Moves a floof knows get done on their own now and then on the desktop (never big, never in the way: everything stays
  round the floof). The fitting room plays any move on demand.

## Sounds (Mac only)

Principle: sounds answer your own touch, never interrupt. Poke = soft bubble pop; pick up = tiny squeak; fling = swish;
landing = soft footstep thud; petting = one xylophone note (cats: sometimes a soft meow); double-click hop = small
boing; rare moves = shimmer; trying clothes on = soft tick. Short (< 0.6 s), quiet (about -26 dB RMS), a few percent of
random pitch so they never repeat exactly, at most a few a second. A Sounds switch in Settings, on by default.

Sources (colors.et/sounds): 3 Pop Sounds, Squeak toy sounds, Swishes Sound Pack, Children's Xylophone, Meow,
Fantozzi's Footsteps, Kenney 51 UI sound effects (all CC0); Cute Cartoon Jump Sound Effect and Shimmer glitter magic
by qubodup (CC BY 3.0, credited in desktop/src/main/resources/sounds/CREDITS.txt).

## Packs (Mac only for now)

Developer squads and job squads, original characters, using the existing species, outfits and props.

## The Mall on the phone (research, Dec 2026)

Looked at (Dribbble searches "avatar customization app mobile", "pet game shop mobile", "mobile tab bar 6 tabs";
contact sheets kept privately): the "Nova" avatar wardrobe and "Loomi3D" avatar maker, the "Customize character"
blob editor, the "Paw Care" / "Better Food, Happier Tails" pet shops, and floating pill tab bars.

Principles taken, and where they show up:
- **Character first, and it stays put.** Every avatar wardrobe keeps the character big at the top while the items
  scroll underneath. Phone Mall: the fitting-room stage stays at the top; only the shelf below scrolls.
- **One row of shelf chips under the stage** (Jackets · Shoes · Accessories). Phone Mall: Hats · Glasses · Neck ·
  Tops · Shoes · Capes · Moves, one shelf at a time, instead of the Mac's long list of every aisle.
- **Three tiles across, each showing the item on the character**, with a small lock or tick in the corner. Phone
  tiles are the Mac's portrait tiles, smaller; the colours move under the stage for the piece being tried.
- **One clear button under the stage** that says what it does ("Put it on everyone", "Teach them Backflip",
  "Get everything · $4.99").
- **Crowded tab bars stay icons only, the open tab gets its word.** The phone's tab bar already works this way;
  with the Mall it fits seven by measuring the screen and narrowing the closed tabs on small phones.
- No search on the phone (one shelf at a time is short), no sounds anywhere on the phone.
