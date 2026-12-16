# Floofs for Mac: the Den (design brief v3)

The owner's ask after trying v2: the sidebar looks industrial and the app looks exactly like the phone. Be much more
creative, make it beautiful, with a wow in the layout and in every interaction. Research first.

## Research (December 2026)

Searched for the product, not for a look: Dribbble "virtual pet app", "character collection game ui",
"creative navigation app", "cozy game menu", "game hub desktop ui", "illustrated website characters interactive",
"pet room game", "bento grid playful"; Pinterest "cute pet game app ui", "cozy game ui menu inventory".
Contact sheets of everything looked at are kept with the session notes, not in the repository.

| Reference | What it does well | Principle taken | Where it is used |
|---|---|---|---|
| Cozy game journals on Pinterest (quest book with QUEST / SKILLS / ITEMS / EQUIP / STATUS tabs; spiral notebook with Items / Reminders / Notes tabs) | Navigation is a row of paper tabs along the top of one big sheet. Each tab has its own flat colour; the open tab is the sheet's own colour and joins it. | Tabs on a sheet instead of a sidebar or a tab bar. | The tab row in the window, the open tab joined to the page under it. |
| Pet-sim games on Pinterest (pet in a room with a rug and a bowl, actions in a small tray) | The pet lives in a place you look into; the screen is the room first and the menus second. | The squad lives in the window, in a strip of their own above the pages. | The den at the top of the window, running the same engine as the desktop. |
| Pet shop shots on Dribbble ("Pet Store Mobile App UI", "Pet Shop Mobile App UI") | The animal's paws hang over the edge of the panel below it: the panel's edge is a place to sit. | Edges are furniture. | Floofs stand on the tabs and on the sheet's top edge, and walk behind the tabs. |
| "Merge Pals" home screen (Pinterest) | The whole cast lined up on one shelf is the welcome. | The cast is the header. | The den replaces the app title bar area. |
| "Virtual Pet App — Welcome" (PetFinder) and "For Pets with Love" on Dribbble | One solid, saturated colour block, big bold type, a big flat character. No gradients. | One strong flat colour for the den; big wordmark. | The den uses the theme's strong colour; the wordmark sits in it. |
| Bento grids on Dribbble (playful bingo landing page, "Tasty Takeaway" mockup grid) | Blocks of different flat colours read as different places. | Each tab gets its own colour from the theme. | Tab colours: highlight, peach, lilac, mint, sky, paper. |
| Cat on Chair (Mac app, researched for v2) | One calm scene is the app; minimal chrome; Mac-native window. | Transparent title bar: the den goes under the traffic lights. | The window. |

## The Den

- **Den strip** at the top of the window, in the theme's strong colour, under a transparent title bar. The real
  squad lives there (their own copies, sized for the window): they walk the floor (the top of the page), hop onto
  the tabs and onto the wordmark, and can be tapped, dragged and thrown like on the desktop.
- **Tabs** along the den's floor: paper tabs, each its own flat colour, emoji and one word. The open tab is the
  page's colour and joins it. Hover lifts a tab a little; click squishes it, and the floof nearest to it hops on.
- **The page** is one big sheet with rounded top corners: every screen of the app opens on it, pack and care pages
  included, so you never leave the den.
- Two quick things in the den, top right: Snack time and Call them over. They work on the den and on the desktop.
- First run and setup have no den: the whole window is theirs.

## Rules kept

Flat: no gradients, glows, coloured shadows, floating or tilted things, no confetti. Little text. Every theme
works (Sweet, Arcade, Street, Paper; Paper's hard outlines apply to the tabs). The phone is unchanged.

## v3.1: use the width (after the owner tried the den)

The owner: the pages still think vertically, you scroll a lot and everything feels squashed and small; think like a
senior Mac designer and research the best Mac apps. Researched on Dribbble ("macos app", "mac app settings",
"macos widgets bento", "desktop app dashboard playful", "game collection desktop app") and Pinterest
("macos app ui design").

| Reference | Principle taken | Where it is used |
|---|---|---|
| macOS widget boards and bento dashboards on Dribbble | Tiles of different sizes side by side fill the width; most of a page is in view at once. | Every wide page is columns of the phone's cards (`ui/Wide.kt`). |
| Mac settings shots (System Settings-like panes, theme pickers as big picture tiles) | Switches in a narrow column, big visual pickers in a wide one. | Settings: switches, permissions, size, behaviour left; looks and outfits right. |
| Finder, Mail and the game hub "Leaderboard / Customize" shot | List and detail side by side: the picture stays while the list scrolls. | My squad: a big live Mac on the left, the gang scrolling on the right. A pack: its box and live Mac left, gang, size, moves and buttons right. |
| Game collection hubs | A grid as wide as the window. | Packs: four to a row, title and quiz side by side. Care: squad three to a row next to the streak and goals. |

## v3.2: the town and a friend's page (after the owner tried v3.1)

The owner: in World the "Happening now" card runs from edge to edge and covers the town; on a friend's Care page the
character could sit on one side with the rest scrolling beside it. Researched on Dribbble ("macos app split view",
"mac app inspector panel", "map app sidebar desktop", "game library desktop app detail", "pet profile desktop").

| Reference | Principle taken | Where it is used |
|---|---|---|
| Map dashboards ("District of Inazuma", property and delivery maps with a list beside them) | The map gets the canvas; what you read about it sits in a panel docked at the side, never over the middle. | World on a Mac: the town fills the left; name, time, Happening now, the person you picked and every place are in a 360dp panel on the right. |
| Split views ("Orders" with "Shipment" detail beside it) and character screens ("Leaderboard / Customize") | The thing you're looking at stays big and still; its details scroll in their own pane. | A friend's Care page: header, stage, needs and the tray on the left; their story, wardrobe, friends, memories and facts scroll on the right. |
