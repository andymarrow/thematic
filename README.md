# Thematic

Tiny animated characters that live on your Android phone. They hang off the battery icon, nap on the clock, deliver notifications, sit on your app icons and react to what you do: charging, shaking, tilting, typing, opening Instagram or Claude, late nights and more.

## Install the test build

1. Download `Thematic-0.3.0.apk` and open it on your phone. Allow "install unknown apps" for your browser or file manager if Android asks.
2. Open Thematic and pick a look (Sweet, Arcade, Street or Paper). You can change it any time in **My squad → App look**.
3. The app checks your phone (brand, Android skin, status bar, camera cut-out), then walks you through two switches:
   - **Accessibility** (the full experience). On Android 13 and newer, sideloaded apps need an extra step first: **App info → ⋮ (top right) → Allow restricted settings**. Then **Settings → Accessibility → Downloaded apps → Thematic → On**.
   - **Display over other apps** (backup mode). Characters still float around, but without knowing exactly where your icons are.
4. Pick a pack, choose a size (S, M, L or XL; M is the small default), tap **Wear this pack**, and go to your home screen.

Builds are signed with the shared key in `keystore/debug.keystore`, so newer builds install over older ones without losing your squad.

## What they react to

| You do | They do |
| --- | --- |
| Plug in / unplug | Power party, charging sparkles, a wave goodbye |
| Battery under 20% / 8% | Tired, then exhausted (hanging by one paw) |
| New notification | The notification buddy carries a letter with the app's icon |
| Open Instagram / camera | Paparazzi pose with a flash |
| Open Claude / ChatGPT | Big-thinker sparkle |
| Open YouTube / TikTok / Netflix | Movie night popcorn |
| Music playing / headphones in | Dancing, headphones on |
| Keyboard open / typing | Someone sits on the keyboard and types along |
| Shake the phone | Everyone falls off and gets dizzy |
| Tilt the phone | Hanging characters swing with real gravity, sitters slide |
| Tap / double-tap / triple-tap | Giggle / spin jump / hearts |
| Drag and fling | Physics: they bounce off walls and land on app icons |
| Late at night | Nightcaps and naps |
| 20 min of doomscrolling | A gentle "break? :3" sign |
| Nobody plays with them | They get bored, hungry, and ask to be fed |

Every move can be switched off in a pack's **Moves** gallery.

## Care

Each character has a little life of its own. The **Care** tab shows how everyone is doing; tap a friend to open their own page.

| Need | What happens | What you do |
| --- | --- | --- |
| 🍓 Food | Goes down over the day. Hungry friends ask for a snack. | Toss a snack from the tray. Each species has a favourite. |
| 🧼 Bath | They get grubby over time (faster after play and workouts). You can see the smudges, and really dirty ones get stink lines and a fly. | Rub them with your finger until they're soapy, then rinse. |
| 🧸 Play | Drops when nobody plays. | Ball, yarn or a dance. |
| 🏃 Workout | Shows up only when they're chubby. Feeding a full tummy, or too many treats, makes them visibly rounder. | Ten jumps burn it off. |

Nothing ever dies, runs away or gets sick. Low needs show up as a wish in their own words ("A little peckish"), never as a warning.

- **Memories**: polaroids of things you did together: the first bath, the great tumble when you held the phone sideways, charging buddies, a delivery… Locked ones hint how to get them.
- **XP and levels** per character, with a gentle daily cap so it stays calm. Level 5 unlocks "Best friends".
- **Streak**: any care in a day counts. A week in a row earns a streak freeze (up to two), which quietly covers a missed day. A missed day is a grey dot, not a red X.
- **Today's goals**: three kind goals a day with the reward shown up front.
- **Out on the phone**: pats on the home screen, snacks, tumbles, shakes, charging and notifications all count, and some become memories. Dirt and weight show on the overlay characters too.

### Widget

Long-press your home screen → Widgets → Thematic → **Squad**. It shows up to four friends wearing how they feel, one word each ("Hungry", "Stinky", "Thriving"), your streak and one line in their voice. Tap a friend to open their care page.

## Inside apps

Characters live on the home screen. **My squad → When you open an app** decides what happens when you open an app:

- **Hide** (default): everyone steps out of the way and fades back in when you return home.
- **Status bar only**: the battery, clock and signal buddies stay, the rest wait at home.
- **Follow me**: they peek in from the screen edges and react to what you do.

They keep their spots while they're hidden. Switching apps, taking a screenshot or locking the phone never makes them "load" again; they just fade back in where they were.

## Looks

| Look | Feel |
| --- | --- |
| Sweet | Cream, berry pink, round and soft (the original) |
| Arcade | Dark HUD, neon cyan, cut corners |
| Street | Black, acid lime, tall condensed caps |
| Paper | Off-white paper, black ink outlines, signal orange |

The characters are the same in every look. Dark looks tone the pastel pack colours down to match.

## How it works

- `character/`: procedural character rig drawn on Canvas in four art styles (sticker, line art, soft, pixel) with nine packs of four.
- `engine/`: the world simulation shared by the overlay and the in-app previews (anchors, perches, physics, moods, reactions, particles).
- `system/`: the Accessibility service (draws above the status bar with `TYPE_ACCESSIBILITY_OVERLAY` and reads where the clock, battery, signal and launcher icons are), the overlay fallback service, phone event sources (battery, network, sensors, audio, time) and per-character touch pads.
- `core/`: device profile (brand, skin, cut-out, status bar), settings store, installed apps.
- `ui/`: the Compose app (theme picker and four themes, onboarding, pack gallery, live phone preview with an event simulator, squad studio, care corner).

## Build

```bash
./gradlew :app:assembleRelease          # APK in app/build/outputs/apk/release/
./gradlew :app:testDebugUnitTest        # renders characters, scenes and every screen to app/screenshots/
```

## Credits

Fonts: [Fredoka](https://github.com/google/fonts/tree/main/ofl/fredoka), [Nunito](https://github.com/google/fonts/tree/main/ofl/nunito), [Chakra Petch](https://github.com/google/fonts/tree/main/ofl/chakrapetch), [Anton](https://github.com/google/fonts/tree/main/ofl/anton), [Barlow](https://github.com/google/fonts/tree/main/ofl/barlow) and [Space Grotesk](https://github.com/google/fonts/tree/main/ofl/spacegrotesk), all under the SIL Open Font License 1.1 (see `docs/licenses/`). All characters are drawn procedurally in code.
