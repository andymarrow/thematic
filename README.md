# Thematic

Tiny animated characters that live on your Android phone. They hang off the battery icon, nap on the clock, deliver notifications, sit on your app icons and react to what you do: charging, shaking, tilting, typing, opening Instagram or Claude, late nights and more.

## Install the test build

1. Download `Thematic-0.1.0.apk` and open it on your phone. Allow "install unknown apps" for your browser or file manager if Android asks.
2. Open Thematic. The app checks your phone (brand, Android skin, status bar, camera cut-out), then walks you through two switches:
   - **Accessibility** (the full experience). On Android 13 and newer, sideloaded apps need an extra step first: **App info → ⋮ (top right) → Allow restricted settings**. Then **Settings → Accessibility → Downloaded apps → Thematic → On**.
   - **Display over other apps** (backup mode). Characters still float around, but without knowing exactly where your icons are.
3. Pick a pack, tap **Wear this pack**, and go to your home screen.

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

## How it works

- `character/`: procedural character rig drawn on Canvas in four art styles (sticker, line art, soft, pixel) with nine packs of four.
- `engine/`: the world simulation shared by the overlay and the in-app previews (anchors, perches, physics, moods, reactions, particles).
- `system/`: the Accessibility service (draws above the status bar with `TYPE_ACCESSIBILITY_OVERLAY` and reads where the clock, battery, signal and launcher icons are), the overlay fallback service, phone event sources (battery, network, sensors, audio, time) and per-character touch pads.
- `core/`: device profile (brand, skin, cut-out, status bar), settings store, installed apps.
- `ui/`: the Compose app (onboarding, pack gallery, live phone preview with an event simulator, squad studio, care corner).

## Build

```bash
./gradlew :app:assembleRelease          # APK in app/build/outputs/apk/release/
./gradlew :app:testDebugUnitTest        # renders characters, scenes and every screen to app/screenshots/
```

## Credits

Fonts: [Fredoka](https://github.com/google/fonts/tree/main/ofl/fredoka) and [Nunito](https://github.com/google/fonts/tree/main/ofl/nunito), both under the SIL Open Font License 1.1 (see `docs/licenses/`). All characters are drawn procedurally in code.
