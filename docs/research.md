# Thematic: research notes

Goal: cute, interactive characters that live on the phone itself. They hang off the
battery, clock and network icons, sit on app icons (Instagram, Facebook, Claude…),
walk around the screen and react to what the user is doing.

Researched 2026-12-12.

---

## TL;DR

1. **Android can do this. iPhone mostly can't.** On Android an app can draw
   over other apps (overlay permission), read battery, network and notification
   events, know which app is open, and replace the home screen. iOS lets no app
   draw on top of another app or on the status bar. On iPhone the most you get is the
   Dynamic Island (Live Activities), widgets, the Lock Screen and a Picture-in-Picture trick.
2. **Stack:** **native Android (Kotlin + Jetpack Compose)** for the app, with a
   small native overlay that draws the characters. Flutter and Swift are
   worse choices here. Every system hook we need (overlay, accessibility,
   notification listener, usage stats, launcher) is native Android anyway.
   Flutter overlays each spin up an extra Flutter engine, which costs memory
   and battery for something that runs all day. Swift/iOS can't do the core feature.
3. **Animation:** sprite sheets (frame-by-frame) for the always-on
   overlay, because they're cheap, look great and are easy to make into
   "packs". Rive state machines are an option for richer vector characters later.
4. **"Characters on app icons"** has three routes: (a) our own home-screen launcher
   with live animated icons (full control), (b) a static icon pack for
   existing launchers (characters baked into the icon, no motion), (c) an overlay
   that finds icon positions through the Accessibility API and sits on them in any
   launcher.

---

## 1. What already exists

| Product | Platform | What it does | Takeaway |
|---|---|---|---|
| **Pixel Pals** (Christian Selig) | iOS | Pixel pets run around the Dynamic Island and the Lock Screen through Live Activities. You can set them to run, sleep or chill. | Proves people love "useless but cute". Taps only open the app, because Apple's API allows nothing else. |
| **Pocket Pal** | iOS 18+ | A floating pet over other apps, done with **Picture-in-Picture**. | The only way on iOS to float over other apps. It's a hack: a video window, limited, at App Review risk. |
| **Mooshi, Shimejiko (iPhone)** | iOS | Pets live in the app, in widgets and in the Dynamic Island. | They confirm: *no true roaming on iOS*. |
| **Shimeji: Screen Buddies, Shijima** | Android | Characters walk, climb and nap **on top of other apps** (overlay permission). Shijima is rated 4.7. | The closest thing to our idea, and it works on Android today. |
| **Energy Ring** | Android | Draws a battery ring around the hole-punch camera, inside the status-bar area. | Proves you can draw in the status-bar strip. It uses an **Accessibility Service** for this, and to show on the Lock Screen. |
| Open-source: `yhas1984/PixelPals`, `SulemanLabs/floating-pet-overlay` | Android | A Kotlin overlay pet: a `TYPE_APPLICATION_OVERLAY` window **sized to the pet only**. | The reference build: a tiny window, so touches everywhere else still reach the apps. |
| Kawaii icon packs (Pinterest, Patreon creators) | iOS/Android | Characters merged into the Instagram/YouTube/Facebook logos. | Huge demand for "cute-ify my apps", but every one of them is static. |

Nobody combines all three: status bar, app icons, and reactions to phone events.
**That combination is the gap.**

---

## 2. What each platform allows

### Android (the main target)

| Capability | API | User grants? | Notes |
|---|---|---|---|
| Draw over other apps | `SYSTEM_ALERT_WINDOW` → `TYPE_APPLICATION_OVERLAY` | Yes, in Settings | Draws **above apps but below the status bar icons and keyboard** (Android 8+). A character can sit in the status-bar strip, but the battery and clock icons draw *on top* of it. Keep the window the size of the pet so touches pass through elsewhere (Android 12+ blocks "untrusted touches" through big overlays). |
| Draw *above* the status bar, lock screen | `AccessibilityService` → `TYPE_ACCESSIBILITY_OVERLAY` | Yes, Accessibility settings | Trusted overlay with no touch restrictions; this is what Energy Ring does. It can also report **where every on-screen element is** (e.g. the Instagram icon's bounds on any launcher) and which app is open. Google Play allows it only with a declaration and prominent disclosure, and from Jan 2026 bans autonomous "agent" use. Fine for a sideloaded test build. |
| Battery level, charging | `ACTION_BATTERY_CHANGED` broadcast | No | Free. |
| Network on/off, Wi-Fi vs cellular, signal | `ConnectivityManager.NetworkCallback`, `TelephonyManager` | No / phone-state | Free or near-free. |
| Notifications (which app, when) | `NotificationListenerService` | Yes, Notification access | "Instagram DM arrived" → the character runs in with a letter. It also gives media sessions (music playing → the character dances). |
| Which app is open | `UsageStatsManager` (poll ~1 s) or the Accessibility window events | Yes, Usage access | Open Instagram → the character reacts. |
| Screen on/off, unlock | `ACTION_SCREEN_ON/OFF`, `ACTION_USER_PRESENT` | No | Wake-up and greeting animations. |
| Shake, tilt | Accelerometer | No | The character slides or falls when the phone tilts. |
| Stay alive all day | Foreground service (`specialUse` type) | A persistent notification | Android 15/16 tightened rules for foreground services; overlay apps are exempt only while an overlay is visible. |
| Home-screen icons | Custom launcher (`HOME` intent) or an icon pack | User picks the launcher | A launcher gives fully animated icons. Icon packs are static, and Pixel Launcher doesn't support them at all. |

Status-bar icon positions are **not exposed** by any API. The character has to
use known layout (clock on the left, battery on the right, the camera
cutout from `DisplayCutout`), or the user drags it into place once to calibrate.

### iPhone

- ❌ Drawing over other apps or on the status bar is impossible.
- ❌ Changing other apps' icons is impossible. (Shortcuts-made custom icons are static and open through Shortcuts.)
- ✅ **Dynamic Island and Lock Screen** via Live Activities, with SwiftUI animations
  on data updates. Not free-running 60 fps; Pixel Pals squeezes motion out of it.
- ✅ **Widgets**: interactive since iOS 17, with limited animation.
- ⚠️ **Picture-in-Picture** floating pet (Pocket Pal): a hack with App Review risk.

**Conclusion:** build Android first. iOS could later get a "companion" version: a
Dynamic Island pet plus widgets plus an in-app world, but not the core idea.

---

## 3. Making characters react: a state machine

Each character is a **state machine**: event in, animation out. The app decides
the state and the animation layer only renders it. The Rive mascot community
uses the same pattern, with states like idle, think, happy and react.

```
            ┌──────── idle (blink, look around, walk) ◄───────┐
 battery<15%│   charging   notif   app_open   night  shake    │ timeout
            ▼        ▼        ▼        ▼          ▼      ▼     │
         tired → plugged_in → alert → curious → sleep → dizzy ─┘
```

Draft events and reactions:

| Event | Reaction idea |
|---|---|
| Battery < 20% | Slumps over the battery icon, yawns |
| Charging | Holds the cable, gets energetic, sparkles |
| Battery 100% | Flexes, celebrates |
| No network | Looks for signal with binoculars, sad |
| Notification (app X) | Runs to the bell or brings the app's "letter" |
| Open Instagram/Facebook/Claude… | Peeks out from that app's corner, per-app outfit |
| Music playing | Dances on the clock |
| Night (after 11pm) | Falls asleep on the clock, Zzz |
| Shake or tilt | Slides off, dizzy |
| Tap, drag, fling | Squish, pick up, thrown with physics |
| Not touched for hours | Gets bored, wanders off |

---

## 4. Animation tech

| Option | Pros | Cons | Use for |
|---|---|---|---|
| **Sprite sheets** (PNG frames) | Cheapest CPU and GPU; pixel-perfect; trivial to swap "packs"; works in a tiny overlay view | Bigger files at high resolution; every state is drawn by hand | **v1 overlay characters** |
| **Rive** (state machines) | One file holds all states and blends; tiny files (Rive claims 10–15× smaller than Lottie) | Needs the Rive editor; GPU memory higher in some benchmarks | v2 premium characters |
| **Lottie** | Huge free library | No native state machine; JSON parse cost | Small one-off effects |

Battery matters more than format: **drop to about 8–12 fps when idle, pause when the
screen is off, render only the pet-sized window.**

---

## 5. Visual references

Images were looked at, not copied. These are the principles taken from them.

| Reference | Principle |
|---|---|
| Black cat lying across the top edge / notch ([pin](https://i.pinimg.com/originals/a7/5e/c0/a75ec038c9aea9dd062be55ac297f08b.jpg)) | The status bar is a **ledge**: a character draped along it reads instantly. Solid silhouettes work on any wallpaper. |
| Cat on a ledge, tail hanging down ([pin](https://i.pinimg.com/originals/79/54/d3/7954d329383814cf00c3d42ed5772239.png)) | Have part of the body **hang over the edge** (tail, paws). That sells "sitting on the UI". |
| Cats merged into app logos ([pin](https://i.pinimg.com/originals/43/48/b2/4348b2fb30d5494248da38322305312d.jpg)) | Thick dark outline, the brand colour kept, the character **wrapped around** the icon shape. |
| Puppies peeking over icon corners ([pin](https://i.pinimg.com/originals/80/14/1b/80141b0aeda448df990b9e0e7da11518.png)) | The **"peek from top-right"** pose keeps the logo readable. Good for animated launcher icons. |
| Bunny asleep on a low battery ([pin](https://i.pinimg.com/originals/ea/fb/c7/eafbc7187d97000830b2849ea98c9418.jpg)) | The battery state *is* the character's mood. A simple line style with a blush accent. |
| Kawaii battery-faces sets (Pinterest "cute battery") | Mood ladder: full → happy, 50% → neutral, 15% → worried, 1% → x_x. |
| Pixel cat sprite sheet ([pin](https://i.pinimg.com/originals/25/37/f6/2537f6e10abbd0eb855a84ea7a925b73.jpg)) | One grid per character: idle, walk, sit, sleep, jump, about 10 frames each. That's the pack format. |
| Globe mascot Rive triggers panel ([Dribbble](https://cdn.dribbble.com/userupload/49394363/file/still-9b979ba9b5292cebdc88e8026595e401.png)) | Named triggers (Idle, Thinking, Happy, Greeting) are the API between app and art. |
| SHIMPO pomodoro shimeji ([pin](https://i.pinimg.com/originals/31/b8/e9/31b8e978ebf0195b452108faf7e1e07d.jpg)) | Characters clinging to the phone *frame* and the island, plus a "frames" picker as the customisation UI. |
| Pet feeding widget ([Dribbble](https://cdn.dribbble.com/userupload/49289403/file/still-a98c9f739977d9b22c08bb365402a3e2.png)) | A needs prompt ("Feed me!") gives a reason to come back, Tamagotchi style. |

---

## 6. Risks

- **Play Store:** Accessibility use needs a declaration, and overlay apps get scrutiny.
  Ship a "lite" mode that uses the overlay only.
- **Trademarks:** characters on top of Instagram, Facebook or Claude logos are fine for personal
  use but risky to *distribute* as an icon pack.
- **OEM differences:** Samsung, Xiaomi and others kill background services aggressively and move
  status icons around. Calibration and "don't optimise battery" prompts are needed.
- **Battery drain:** see section 4, low fps and pause when off.
- **Art is the bottleneck:** each character needs about 8–12 states × about 8 frames.

## 7. App looks for a wider audience (v0.2)

v0.1 had one look: cream, berry pink and rounded type. Testers read it as made for girls. v0.2 lets you pick a look on the very first screen. The characters stay the same; only the app around them changes.

What the colour research says:

- Joe Hallock's colour survey (232 people, 22 countries): blue was the favourite of 57% of men and 35% of women. Purple was a favourite for about 23% of women and almost no men. Men also leaned towards darker shades and women towards tints.
- Later studies agree that the gap is real but small. Most people of both genders like blue and green, and the strongest gender difference is around pink and purple. So the fix is not "blue for boys". It is offering a choice that does not lead with pastel pink.

References kept (principles taken, nothing copied):

| Reference | Principle | Where it shows up |
| --- | --- | --- |
| [Streetwear app UI (Pinterest)](https://i.pinimg.com/originals/02/7a/4f/027a4f84639bd9ed4983c2f09e55b123.png) | Near-black background with one acid accent; tall condensed caps headlines | **Street**: #0B0B0B, lime #C6FF1A, Anton + Barlow, all-caps headings |
| [Brutalist app UI (Pinterest)](https://i.pinimg.com/originals/b2/70/ac/b270ac296733ba0f1ee87b6e080ade9b.png), [neo-brutal cards](https://i.pinimg.com/originals/b9/42/ec/b942ecd09d3067208294d0b6a7efeb1a.png) | Off-white paper, 2px black outlines, hard offset shadows, one hot colour | **Paper**: ink borders and offset shadows on every card, signal orange, Space Grotesk |
| [Dark security dashboard (Dribbble)](https://cdn.dribbble.com/userupload/48262078/file/121ed7ead439deb2e13b44a95fdcef34.png), [dark booking concept (Dribbble)](https://cdn.dribbble.com/userupload/45595325/file/9509f7b05bd3a0bb85b9e75ff3b7937e.jpg) | Blue-black layers, a single cyan glow accent, thin outlines instead of shadows | **Arcade**: #090D16 base, cyan #29E3FF, cut HUD corners, Chakra Petch |
| [Cyberpunk app UI (Dribbble)](https://cdn.dribbble.com/userupload/49066531/file/84824b084e363dfee29b1555cfca5a6d.png) | Neon on dark works only when the accent is rare | Accent kept to the main button, the selected tab and progress bars |

Pastel pack colours are toned 70–80% towards the card colour in the dark looks, so the packs keep their identity without turning the app candy-coloured.

---

## Sources

- Pixel Pals: [TechCrunch](https://techcrunch.com/2023/09/22/pixepixel-pals-delivers-a-cute-and-clever-update-that-takes-advantage-of-new-ios-features), [Digital Trends](https://digitaltrends.com/mobile/pixel-pals-app-iphone-14-pro-dynamic-island-pet-cute)
- Apple: [Live Activities HIG](https://developer.apple.com/design/human-interface-guidelines/live-activities), [Animating widgets & Live Activities](https://developer.apple.com/documentation/widgetkit/animating-data-updates-in-widgets-and-live-activities)
- iOS pets: [Pocket Pal (PiP)](https://apps.apple.com/gb/app/pocket-pal-desktop-pet/id6776087599), [Mooshi](https://apps.apple.com/us/app/mooshi-ah-shimeji-pets/id6746576406), [Shimejiko: which app per device](https://shimejiko.app/blog/shimeji-app/)
- Android pets: [Shimeji Screen Buddies](https://shimeji.app), [Shijima](https://www.appbrain.com/app/shijima-shimeji-for-android/com.pixelomer.shijima), [PixelPals (GitHub)](https://github.com/yhas1984/PixelPals), [floating-pet-overlay (GitHub)](https://github.com/SulemanLabs/floating-pet-overlay)
- Android overlays: [Android O blocks drawing over system UI](https://www.phonearena.com/news/Android-O-breaks-apps-like-Twilight-and-Status-that-draw-over-the-system-UI_id92983), [Untrusted touch events](https://medium.com/androiddevelopers/untrusted-touch-events-2c0e0b9c374c), [Energy Ring](https://www.phonearena.com/news/free-app-makes-the-pixel-6-hole-punch-useful_id138738)
- Android events: [UsageStatsManager](https://developer.android.com/reference/android/app/usage/UsageStatsManager), [UsageStats pitfalls](https://proandroiddev.com/why-usagestatsmanager-returned-no-foreground-app-on-a-real-android-phone-d98c58f9a98e), [Foreground service changes](https://developer.android.com/develop/background-work/services/fgs/changes)
- Policy: [Play Accessibility API policy](https://support.google.com/googleplay/android-developer/answer/10964491)
- Flutter overlays (considered, not chosen): [flutter_overlay_window](https://pub.dev/packages/flutter_overlay_window), [flutter_floatwing](https://pub.dev/packages/flutter_floatwing)
- Animation: [Lottie vs Rive (Callstack)](https://callstack.com/blog/lottie-vs-rive-optimizing-mobile-app-animation), [Rive mascot state machines](https://dev.to/uianimation/engineering-interactive-mascots-with-rives-state-machine-and-runtime-architecture-4e2h)
- Colour and gender: [Joe Hallock, Colour Assignment](https://www.joehallock.com/edu/COM498/preferences.html), [peer-reviewed colour preference study (PMC)](https://pmc.ncbi.nlm.nih.gov/articles/PMC4311615), [Martech Zone summary](https://martech.zone/male-female-colors/), [Louise Myers summary](https://louisem.com/467036/color-preference-by-gender)
