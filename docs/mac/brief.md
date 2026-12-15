# Floofs for Mac: design brief

## Research (references → principles → where in Floofs for Mac)

| Reference | What it does well | Where it shows up |
|---|---|---|
| Desktop pet sheets, Pinterest search "desktop pet app" and "shimeji desktop pet" | A desktop pet is a full set of moves: walk, sit, climb the screen edges, hang from the top, fall, get dragged, sleep, stand on the taskbar. The screen itself is the playground. | The whole screen is terrain: screen edges are walls, the menu bar is a bar to hang from, the Dock is the floor, window tops are ledges. |
| Notch apps (Boring Notch, NotchNook, Notchkin), Pinterest "mac notch app" | The notch is treated as a living space: a black pill that matches the hardware, tiny signs of life beside it, more on hover. | The notch is the floofs' den: one peeks out of it, the squad sleeps in it at night, hovering it brings them out. |
| macOS menu bar popovers (Weather, Focus, Figma comments, usage meters), Pinterest "macos menu bar app ui", Dribbble "menu bar app" | Native, compact, system font, one line per row, icon + label, separators, no decoration. Settings windows are small and plain. | The menu bar menu (paw icon) and the Settings window follow the system look: plain rows, system font, no gradients. |
| One-permission-per-screen onboarding, Dribbble "macos onboarding permissions" (e.g. "Smart Lock App Onboarding Permission Access") | One permission per screen, one picture, one main button, a quiet second option. | First run: pick the squad, then one screen to let them see the Dock and menu bar. It moves on by itself once the switch is on. |
| Real cats and computers, Pinterest "cat sitting on top of computer monitor", "cat lying on laptop keyboard" | Cats drape over the top of the monitor with paws over the screen, sit right in front of what you're doing, nap next to the keyboard, stare at the pointer. | Big-screen moves: draping over the top of the window you're using, coming over when you've been busy too long, napping on the Dock, watching the pointer. |
| Pointer-aware mascots, Dribbble "mascot animation cursor" (e.g. "Rive Mascot Animation: Idle & Interactive States") | Idle and interactive states; eyes and head follow the pointer; hover changes the pose. | Eyes follow the pointer when it's near; resting the pointer by a floof brings it over; a wiggle starts a pounce. |
| Sprite move lists, Pinterest "pixel cat walking animation sprite" | Run, jump start, jump, fall, land, wall jump, loaf, groom, stretch, curl: every long move has an anticipation and a landing. | Long trips across a big screen use real gaits (walk, trot, run by distance) and jumps with a crouch before and a squash after. |
| Cosy pixel rooms, Pinterest "cozy desktop wallpaper pixel room mac" | The pet is part of the scene, often asleep, never demanding. Warm, calm at night. | Calm by default: most of the time they're doing their own thing at the edges, not in the middle of your work. Night pile on the Dock. |
| Pets tied to your day, Dribbble "virtual pet" (Neko health tracker, a savings pet, a habit-tracker pet) | The pet reflects real life: streaks, breaks, the time of day. | After a long stretch of work a floof walks out and stretches; they yawn in the evening; they cheer when you plug in. |

Contact sheets of everything looked at are kept with the working notes (not in this repository).

## Why the Mac is different from the phone

A phone screen is small and mostly covered by one app, so on Android each floof has a fixed spot (the battery,
the clock, an app icon) and short hops between them. A Mac screen is many times bigger, has many windows at once,
a pointer and often a second display. Copying the phone would leave four tiny animals in a corner of an empty sky.

So on the Mac the floofs **roam a landscape** made of what's on the screen:

- **Menu bar**: the bar they hang from, with the battery, Wi-Fi and clock as favourite spots, as on the phone.
- **Window tops**: ledges. They walk along them, hop from window to window, and climb a window's side.
- **The Dock**: the ground and their home base. They walk along it, sit on app icons and nap there at night.
- **Screen edges**: walls to climb.
- **The notch** (MacBooks that have one): their den.

## What they do (first version)

1. **Roam the windows.** They wander between window tops, the Dock and the menu bar with walks, hops and climbs.
2. **Ride along.** Move a window and whoever stands on it rides along; shake it and they hold on; close it and
   they drop to whatever is below.
3. **Hang out on the menu bar.** The battery, Wi-Fi and clock friends do what they do on the phone: cheer when you
   plug in, droop when the battery is low, worry when the Wi-Fi drops.
4. **Notice the pointer.** Eyes follow it when it's near. Rest the pointer next to one and it comes to say hi.
   Pick them up and fling them as on the phone.
5. **Stay out of the way.** They keep to the edges of the window you're using, step aside when the pointer
   comes close, and hide while a video plays full screen.
6. **Day and night.** Morning stretch, evening yawns, and late at night everyone gathers on the Dock to sleep.
7. **Together.** With room to move they meet up more: football along the Dock, chats on a window ledge.

Later: draping over the active window, the den in the notch with a panel on hover, a second display, break
reminders, the collection, boxes, battles and trading from the phone app, sign in with the same account and pass.

## How it looks

- The menu bar menu and Settings window use the system look: plain rows, system font, no gradients, no glows.
- Little text. No explanations under controls.
- The animals are exactly the phone's: the same drawing code runs on the Mac.

## How it's built

- `desktop/` is a Kotlin desktop app (Compose for Desktop). It compiles the phone's `character`, `engine`, `battle`
  and `world` code unchanged, on top of a small layer that gives that code the drawing calls it expects.
- One see-through window per display sits above everything. Clicks go straight through it except on a floof.
- The Mac tells us where the Dock icons, menu bar items and windows are; the engine turns that into ledges.
- The app is built into a Mac download on GitHub's Macs.
