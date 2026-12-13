# Floofs (formerly Thematic): research notes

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

## 8. Care, stories and gentle gamification (v0.3)

Goal: give people a reason to come back every day without guilt. Searched Pinterest and Dribbble for virtual pet apps, care screens, bath and feeding interactions, streak and goal screens, and pet widgets. 14 references kept out of about 90 looked at.

| Reference | Principle taken | Where it shows up |
| --- | --- | --- |
| [Pet care screen with need circles (Dribbble)](https://cdn.dribbble.com/userupload/36903492/file/original-cb0ad4954f615b496f826a80f9878ad3.jpg) | The character itself shows its state (dirt on the body); needs as filling circles; level in the header | Smudges and stink lines drawn on the character; round liquid gauges; Lv + XP bar in the care page header |
| [Pet room with item tray (Pinterest)](https://i.pinimg.com/originals/e8/30/e2/e830e22d5cc867c87e0575684cda328a.jpg) | A room for the pet, items in a tray under the thumb | The stage (wall, floor, rug) and the tray under the gauges |
| [Four big care buttons (Pinterest)](https://i.pinimg.com/originals/8f/52/fb/8f52fb1338542dccf0d0ba81d5a8f8f5.jpg) | Few, big, obvious actions | Three gauges (four when chubby), each one is also the button |
| [Big streak numeral (Pinterest)](https://i.pinimg.com/originals/60/b8/70/60b87030bd3b64c23325337937e28bde.jpg) | One big number carries the streak | Streak card with a 40sp numeral |
| [Finch: kind goals (Pinterest)](https://i.pinimg.com/originals/b3/33/42/b33342d9a7f3c7433c719a2f7826565a.jpg) | Goals framed as kindness, never chores | "Give someone a bath", "Play with 2 friends" |
| [Rub-sponge bath with progress (Pinterest)](https://i.pinimg.com/originals/b9/84/6c/b9846c250d6fee2432b4444aa59a1e91.jpg) | A gesture, not a button, for the bath; a progress pill | Rub to scrub (foam where your finger goes, smudges fade), Scrub % pill, then Rinse |
| [Tool ritual with a ghost hand (Pinterest)](https://i.pinimg.com/originals/c2/9a/45/c29a45aed8bc02d5716f52651ebba9a7.jpg) | Teach a gesture with an animated hand | 👆 "Rub to scrub" hint until the first rub |
| [Polaroid story card (Pinterest)](https://i.pinimg.com/originals/80/99/7b/80997b475daeacac66d984d7d8886931.jpg) | Memories as photos with a caption | Memories row and the "New memory" polaroid |
| [Streak sheet with week flames (Dribbble)](https://cdn.dribbble.com/userupload/48374487/file/8df121fcd254691e10a0d1fbb9e8d89d.jpg) | Week row of flames, next milestone named | Week tokens, "3 days to earn a streak freeze" |
| [Streak widget states (Dribbble)](https://cdn.dribbble.com/userupload/47764301/file/still-c6d70060442b9b21191b3e765a088c71.gif) | A missed day is neutral, not red | Missed days are a soft grey dot; frozen days show ice |
| [Two chips, goal gift up front (Dribbble)](https://cdn.dribbble.com/userupload/48650604/file/a7b5858e400c415205eaefdb2b48c7c0.png) | At most two counters; show the reward before the task | ⭐ XP and 🔥 streak chips only; "+15 XP" pill on every goal |
| [Widget whose pills are the meters (Dribbble)](https://cdn.dribbble.com/userupload/15681923/file/original-33ee069e62d876cf9389b0388d477b1f.jpg) | A widget that says one thing per pet | One status word per friend, coloured by the need |
| [Widget with first-person words (Dribbble)](https://cdn.dribbble.com/userupload/14232060/file/still-d6ced93e5ad8862e1219304c3b0f4dc7.png) | Speak as the pet | "Peachy: I smell funny. Bath?" |
| [“Feed me!” widget with mood tint (Dribbble)](https://cdn.dribbble.com/userupload/47691041/file/ac3615284f178e32d653b2cbfc726ca5.png) | The face carries the mood | Widget portraits are posed (hungry, sad, bored, stuffed, in love) and wear dirt and weight |

Left out on purpose: pets that die, get sick or run away; streak-loss pop-ups; shops and several currencies; loot boxes; walls of stats; notifications that nag.

Numbers: food drops 4.5 points an hour, cleanliness 2.6, fun 3.5, so a full friend gets peckish in about 7 hours and grubby in about 10. Weight goes up only when you feed a full tummy (+9) or give treats; ten jumps take off 16. XP per action is capped per day (feeding 16, baths 24, play 20, workouts 30, home-screen pats 10). Levels start at 15·n·(n−1) XP.

## 9. Motion, new packs and outfits (v0.4)

Goal: drops, climbs and hangs that feel like a small animal with weight; more packs people recognise as a *type* (heroes, princesses, cars, houses, drinks) without copying any franchise; clothes for the season. 24 searches on Pinterest and Dribbble, about 375 images looked at, 32 kept. The searches for superheroes and princesses returned almost only Marvel, DC and Disney fan art. None of it was kept, and the searches were redone with generic wording. Cars with eyes in the windshield were rejected for the same reason.

| Reference | Principle taken | Where it shows up |
| --- | --- | --- |
| [Desktop-pet action template (Pinterest)](https://i.pinimg.com/originals/18/93/b7/1893b7d344f887fee81562e67071b649.jpg) | The standard action list: fall → splat → crawl, held by the cursor (limp, legs swinging), wall climb in side view with alternating limbs, ceiling crawl, grab an edge | Drop physics with a splat and dust-off; the way home walks, climbs the wall side-on and shimmies along the top |
| [Cat hanging on a wire (Pinterest)](https://i.pinimg.com/originals/f9/19/76/f91976672aaea9ce1d81d4fe11d38a35.jpg) | Both arms hook over the bar just outside the cheeks; the body hangs straight and pear-shaped; the weight is all in the arms | Two-handed grip on the battery and clock, pendulum body, legs dangling a beat behind |
| [Peek over an edge (Pinterest)](https://i.pinimg.com/originals/84/28/cf/8428cf0b42a0d15f64fc37b71266332d.jpg) | Head half over the line, two paws on it | Hands land on the status bar edge before the body arrives |
| [Cat hero with a cape and a diamond emblem (Pinterest)](https://i.pinimg.com/originals/58/33/e7/5833e766ca02c061fe8ab00ed7f92b3f.png) | A hero reads from three shapes: cape, mask, emblem. Two are enough. | Pocket Heroes: capes plus masks or an emblem with a bolt, star or heart (never a letter or a logo) |
| [Flying bunny hero (Pinterest)](https://i.pinimg.com/originals/c7/64/d3/c764d3253b05b94d614687c690b34a99.jpg) | When flying, the cape streams flat behind with a wavy hem | Capes turn into a flag with the character's speed; floating home lifts them right up |
| [Cat knight (Dribbble)](https://cdn.dribbble.com/userupload/47190502/file/df887d084979216dc63ef8d7873b3f79.png) | The sword is longer than the body; muted teal cloak | Pudding the knight: helmet, cloak, sword slung over the shoulder |
| [Pastel princess sheet (Pinterest)](https://i.pinimg.com/originals/f9/7e/22/f97e22964c57a81545c83d8930d0146e.jpg) | One hue family per princess; tiara, bell skirt, bow | Frost & Fable: Lumi in ice blue, Rosa in pink |
| [Bubble car with headlights (Pinterest)](https://i.pinimg.com/originals/6b/70/4b/6b704bee6e63a7b9160d431d110a3ec9.png) | The face sits on the front panel between round yellow headlights; the windshield stays a window; warm brown tyres | Tiny Garage: dot eyes between headlight discs, bumper grin, cabin dome |
| [Side-view car stickers (Pinterest)](https://i.pinimg.com/originals/8f/b2/a5/8fb2a5215e8d152a7c2358a564184274.jpg) | A body motif is enough to tell the cars apart | Racing stripes, checker band, flower stamp |
| [House with a face in the gable (Pinterest)](https://i.pinimg.com/originals/b3/ae/52/b3ae52fd5e7139d46cd7a8f538b914a9.png) | Pentagon, thick overhanging roof band, face above the door; the door is not the mouth | Cozy Street: roof band (snow on Snowcap), face high on the wall, door below |
| [Boba cup (Pinterest)](https://i.pinimg.com/originals/4c/25/c7/4c25c71f022d7e88b42f7ea64e355823.jpg) | Trapezoid cup, lid band, leaning straw; one extra shape names the drink | Boba Café: pearls, fizz, sleeve band, whipped top |
| [Reindeer in a santa hat (Pinterest)](https://i.pinimg.com/originals/03/a6/85/03a685e56cbb48605e60ac77a7d09551.jpg) | Hat low with the tip flopping to one side; antlers from behind the fur band; chunky scarf; bell | Santa, reindeer and snow-day outfits |
| [Ugly sweater penguin (Pinterest)](https://i.pinimg.com/originals/6f/60/14/6f6014c3f0d468abb62f2d3e420cc304.jpg) | Collar and hem bands, tiny cream glyph rows on deep red or green | Christmas sweater |
| [Pumpkin in a witch hat (Pinterest)](https://i.pinimg.com/originals/8a/bf/55/8abf55e8d8c2e4fad4a344cc0a09284e.jpg) | Wide brim, crown leaning back with a bent tip, band and buckle | Witch hat and the starry cloak |
| [Ghost sheet costume (Dribbble)](https://cdn.dribbble.com/userupload/49475798/file/555e7644360ee2e2a261634aa9e00812.png) | Eye holes, wavy hem, feet showing so it reads as a costume | Ghost sheet outfit |

Numbers: climbing is a reach-then-pull cycle (reach 0.09 s, pull 0.13 s; energetic characters 0.075 s and 0.11 s), rising 0.7 of the character's size per pull, with a 0.9 s rest halfway on long climbs. Seats keep a 4 dp gap from the clock and notification icons.

## 10. More friends, a social life and toy-box cards (v0.5)

Goal: sports, toy-block and pixel people, clothes from Ethiopia and other cultures, friends who play together, and pack cards people remember. Two rounds of searches on Pinterest and Dribbble (sports chibis, block-toy figures, pixel people, festive dress, two characters interacting; then collectible cards, blind boxes, sticker packs, profile cards and playful settings). Mobbin needed a sign-in and wasn't used.

Real people and franchise characters were asked for (famous footballers, a US president, a streamer, a brick-toy superhero). None are drawn: no names, faces, numbers, team badges or minifigure shapes. Each one became a *type* people recognise (a football star, a pop diva, a boss in a suit, a toy-block person), which is safer for the Play Store and lets anyone see themselves in it. Search hits that were fan art of known characters were thrown away; only their staging was noted.

**Packs, clothes and play**

| Reference | Principle taken | Where it shows up |
| --- | --- | --- |
| [Chibi footballer sticker sheet (Pinterest)](https://i.pinimg.com/originals/f4/26/69/f42669c45f72a29af5d708b392cf3a72.jpg) | Head about half the height; the ball about a third; a kit in one strong colour with white socks reads as "footballer" | Kickabout FC kits, the football prop |
| [Goalkeeper dive (Pinterest)](https://i.pinimg.com/originals/fc/67/8a/fc678a7bca9a54b0c341a7a95a515933.jpg) | Oversized lime gloves are the whole costume | Gloves the keeper |
| [Duck with a headband and a basketball (Pinterest)](https://i.pinimg.com/originals/2a/17/b5/2a17b540e2af3682d4e17a6f258a4f53.png) | A headband plus a ball says "basketball" with no kit at all | Hoop Squad headbands, tank tops with a star roundel instead of a number |
| [Cube body with noodle limbs (Pinterest)](https://i.pinimg.com/originals/a7/22/37/a72237f3625d24f59ba5624249f93ac7.png) | The body is the head; three-tone shading (light top, mid front, dark side) makes plastic | The new Block toy body |
| [Minimal art-toy figure (Pinterest)](https://i.pinimg.com/originals/fa/96/92/fa9692f96e763b0364d2cf25a42c440f.jpg) | Dot eyes sit low on the front face; mitten hands | Block Buddies faces and hands |
| [Pixel people at 1x and 4x (Dribbble)](https://cdn.dribbble.com/userupload/19387326/file/original-8c728f71120dd40e19ddd1753b426f63.png) | At tiny sizes a person is hair mass + two eye pixels + one garment colour + one accessory | Pixel Town and Pixel Stars |
| [Pixel boss in a suit (Pinterest)](https://i.pinimg.com/originals/b0/05/92/b005923674beecb06a87e05f96a842d8.png), [pixel astronaut (Pinterest)](https://i.pinimg.com/originals/0f/42/9a/0f429abdb27354527e6756d58b929ea0.jpg), [pixel idol with a mic (Pinterest)](https://i.pinimg.com/originals/55/20/1d/55201d75c6e0b91aefd4957236098413.jpg) | A white collar V and a thin red tie; a round helmet with a navy visor and a highlight; pink and yellow plus a handheld mic reads "pop" | Boss, Astro and Diva (no agency logos, no real people) |
| [Child in a habesha kemis (Pinterest)](https://i.pinimg.com/originals/ea/c4/cb/eac4cb7c68452062b821283d7d36878a.jpg) | Cream dress, a tibeb band at the hem and down the front, a netela over both shoulders | Habesha kemis and netela |
| [Couple in kemis and shamma (Pinterest)](https://i.pinimg.com/originals/57/ea/73/57ea73d09f6f8cbc8571ad7fa5977d84.jpg), [boy in a gabi (Pinterest)](https://i.pinimg.com/originals/01/9f/79/019f79231b984a52fce1974e2098f814.jpg) | A shamma draped over one shoulder with a wide border; a thick cream gabi with green bands | Shamma and gabi |
| [Tibeb strip (Pinterest)](https://i.pinimg.com/originals/a8/16/cb/a816cb31430fb80307b69828f026e88b.png) | Alternating gold, red and green diamonds between thin gold lines | The tibeb pattern on every Ethiopian outfit |
| [Adey Abeba icon (Pinterest)](https://i.pinimg.com/originals/ef/d6/04/efd6043164629fbbd356a64368c5b607.jpg) | Eight yellow petals round a gold centre | The flower crown for Enkutatash and Meskel |
| [Yukata (Pinterest)](https://i.pinimg.com/originals/c9/7c/d5/c97cd558016e50401057fb128c528888.jpg), [hanbok (Pinterest)](https://i.pinimg.com/originals/01/f9/76/01f9768da5905c7132ff17922540a450.png), [lehenga (Pinterest)](https://i.pinimg.com/originals/ba/c7/04/bac704b56d24d59e1aef641c6ac48805.jpg) | One defining shape each: the y-collar and obi; the short jacket, bow and bell skirt; the flared skirt with gold hem bands | Yukata, hanbok and lehenga |
| [Agbada and gele (Pinterest)](https://i.pinimg.com/originals/e1/ec/6a/e1ec6a6ac744bb039e19fb842222ca87.png), [kilt (Pinterest)](https://i.pinimg.com/originals/1c/29/72/1c29729344a23affed6dfba67238e3c6.jpg), [embroidered fiesta dress (Pinterest)](https://i.pinimg.com/originals/48/27/98/482798282731ab897e79a27bbb4ebd04.jpg) | The wide rectangle robe with a chest panel and a fila cap; a tall fan-pleated headwrap; a checked knee skirt with a sporran; ribbon tiers and a ring of flowers | Agbada, gele, kilt and fiesta |
| [Football face-off (Pinterest)](https://i.pinimg.com/originals/03/61/d4/0361d43e90f87e857c3486926a496394.jpg) | Two friends lean in over one ball between them | Football together |
| [Cooking together (Pinterest)](https://i.pinimg.com/originals/53/42/f9/5342f9fce06e1d7957261b776b30e2c0.jpg) | Side by side over a pot; one stirs, one cheers | Cooking together |
| [Noodle-arm hug (Pinterest)](https://i.pinimg.com/originals/30/03/df/3003dff68045662d63e0e83f78da31b8.jpg) | Noodle limbs can stretch round a friend | Hugs |
| [Cartoon scuffle cloud (Pinterest)](https://i.pinimg.com/originals/fa/8b/10/fa8b106c46bad760b8fbadb564363921.png) | A lumpy dust cloud with limbs and stars poking out; no faces, nobody hurt | Play fights |
| [High-five (Pinterest)](https://i.pinimg.com/originals/8b/e7/a0/8be7a030a7373e1d14eb10ca03a10355.jpg) | Hands meet above the heads with a few spark ticks | High fives |

**Pack cards and pages**

| Reference | Principle taken | Where it shows up |
| --- | --- | --- |
| [Cat-ear window box (Pinterest)](https://i.pinimg.com/originals/d6/71/06/d67106b2d05745a8a4ff0211f3e5029e.jpg) | The top edge of the box is die-cut in the character's shape; a round-topped window shows the figure | Every pack card is a toy box with its own die-cut top (ears, roof, awning, crown, studs…) and an arched window |
| [Blind-box collection app (Dribbble)](https://cdn.dribbble.com/userupload/49837176/file/bb20f25d2d9113bc9d7aad95a0c2e512.png) | Numbers like #04 and tilted stickers that break the tile edge make a collection | "No.07", the NEW sticker over the box corner |
| [Discord Checkpoint card (Pinterest)](https://i.pinimg.com/originals/9a/f3/55/9af355983624ac16ef52319a3d147d72.jpg) | One hue does everything; a segmented bar and a mono serial | Arcade cartridge: "#0007" and one lit segment per friend in their colour |
| [Mystery cards pack (Dribbble)](https://cdn.dribbble.com/userupload/49905754/file/2ee8dfa49c12ebfd37e76d2d810da067.png), [foil card pack (Pinterest)](https://i.pinimg.com/originals/98/11/d1/9811d1a8815a708e4d3450918fad0bb7.jpg) | Holo foil only on the edge, a black label panel, a crimped seal and a barcode | Street drop bag: foil-sealed top, lime name band, "DROP 07 · 4 PCS", barcode |
| [Stamp collection app (Dribbble)](https://cdn.dribbble.com/userupload/46875271/file/364b47eea3a0b57b86b61c30da3c05c2.png) | Perforation and a strong name strip | Paper mailer: dashed tear line under the window, round NEW stamp |
| [Fire bear die-cut sticker (Dribbble)](https://cdn.dribbble.com/userupload/46519748/file/be7a6fa1c12c79eb55366fca0ab45974.jpg) | A white die-cut rim reads as "sticker" on any colour | The art-style label on every box |

How the cards stay fast: each box shape is built once per size and drawn as a few paths (shadow, body, window, characters, front flap, text); patterns are tiny repeating tiles; there is no blur. The characters draw in their own layer at 24 frames a second while moving and 12 while idle, and stop while the list scrolls.

Accessibility switching off: on stock Android, force-stopping an app removes it from the enabled accessibility services, and many phone brands force-stop an app when it is swiped away from recent apps (OPPO, realme, OnePlus, Xiaomi, Redmi, POCO, vivo, Huawei, Honor, Tecno, Infinix, itel). Thematic remembers that you turned it on, notices when the phone turned it off, offers one button back, and on those brands keeps itself out of the recent apps list so it isn't swiped away. Nothing in the app asks people to use a computer or developer tools.

---

## 11. Pocketville, ties and a real-looking phone (v0.6)

Research notes: town layout, depth and sky from Pinterest and Dribbble (pastel outlined shopfronts, two-tone night roofs, parallax village panoramas), phone measurements from real device fronts and home screens.

| Reference | Principle | Where it shows up |
| --- | --- | --- |
| [Outlined pastel shop row](https://i.pinimg.com/originals/2e/5b/ef/2e5befc5f140b9828f0983f0967fcee3.jpg) | One outline weight, pastel walls, a different roof per shop, shops touching | Every Pocketville place is built from wall, roof, awning and sign pieces, each with its own roof and height |
| [Two-tone night roofs](https://i.pinimg.com/originals/60/cf/e9/60cfe9af494ea692ed5524e6a30c06a2.jpg) | At night only a lit side and a shadow side; windows cream to amber, drawn after the night tint | The town's night tint is a single multiply pass; windows, lamps and fireflies are drawn after it so they glow |
| [Pixel 9 Pro front](https://i.pinimg.com/originals/14/54/7c/14547c08f9f9be5f37af810782f38d79.webp) | Body aspect 2.17, thin even bezel, very round corners, concentric screen corners | The "Wear this pack" phone: aspect 2.16, corners 17% of the width, screen radius = outer radius minus bezel |
| [Android front, transparent screen](https://i.pinimg.com/originals/50/0f/56/500f56c21ed32c746675dcc56cc81e1a.png) | Rim as outline, specular, metal, groove, then black glass; buttons on the right | Layered rim with a top-left highlight and side buttons |
| [Real Pixel home screenshot](https://i.pinimg.com/originals/ff/55/8e/ff558e94285c16b7c715c56e989e9300.jpg) | 28–30 dp status bar, 12 sp neutral clock, small notification glyphs, gesture handle 65 x 2 dp | The pretend status bar uses the phone's own font, glyph icons and a battery pill with the number inside |
| [One UI home with glass dock](https://i.pinimg.com/originals/80/4d/85/804d85ac50b2e0c58adf2233d4ffc450.jpg) | Frosted dock plate with a bright inner rim, page dots above it | Glass dock and page dots |
| [Material You tonal widgets](https://i.pinimg.com/originals/6e/49/46/6e494656837568aca7694c08caa28072.png) | Everything tinted from one wallpaper hue; scalloped "cookie" clock | Wallpaper blobs, the date line and the cookie clock all take their tones from the pack's colours |

Principles for the town: a side-scrolling panorama with seven parallax layers; one thing happening at a time in any stretch of street; the far hills softly out of focus (a model-village look); characters' days follow their stories (wake and sleep hours, home, work, hangout); ties decide what two characters do when they meet (beef never hugs).

## 12. Smooth, plain and easy to play with (v0.6.1)

What testers said: the intro cut the characters' heads off, you couldn't choose who sits where, the characters went jittery after the phone was left on for a long time, it wasn't clear how to make them play together, and there was too much text explaining every button.

| Reference | Principle | Where it shows up |
| --- | --- | --- |
| [AOSP: Frame pacing](https://source.android.com/docs/core/graphics/frame-pacing) | A frame rate that divides the screen's refresh rate is shown evenly; anything else is held back to the next refresh and stutters | The overlay measures the real refresh and draws on every 1st, 2nd or 5th one (60/90/120 Hz), never on a drifting timer |
| [Android: Frame rate](https://developer.android.com/media/optimize/performance/frame-rate) | Mismatched rates cause judder; time each frame to the display | Idle and busy rates are picked per screen (calm 30/30/24, moving 60/90/60) and checked by a test at all three refresh rates |
| [Android accessibility: touch target size](https://support.google.com/accessibility/android/answer/7101858) | At least 48 x 48 dp for anything you tap | Whole settings rows switch on and off, not only the small switch at the end |
| [Compose accessibility API defaults](https://developer.android.com/develop/ui/compose/accessibility/api-defaults) | Lift a switch's tap to its whole row, with the switch role | `togglesWith` on every switch row (live, seasons, behaviour) |
| [NN/g: Mobile instructional overlays](https://www.nngroup.com/articles/mobile-instructional-overlay/) and [Mobile tutorials](https://www.nngroup.com/articles/mobile-tutorials/) | People skip instructions; tutorials make tasks feel harder without making them faster | Tip lines and explainers under buttons removed; short labels only |
| [NN/g: Direct manipulation](https://www.nngroup.com/articles/direct-manipulation/) | Act on the thing itself, and show the result right away | Drop a character onto a friend and they come down together and play, straight away |

Testing: a crawl taps every button on every screen and checks for cut text, small targets and overlaps; a "day on the phone" test goes through page swipes, an app, the shade, the keyboard, a notification, charging, a shake, turning the phone, battery saver, bigger characters, free roam, outfits, getting together and a night locked, and fails on any jump of more than 40 dp in one frame.

## 13. Floofs: readable dark looks, characters instead of emoji (v0.6.2)

What testers said: the vibe names ran over the little previews, a lot of the app was hard to read in the dark Arcade look, the personality card used plain emoji, the previews still flickered after the app was left open for a while, and the app needed a cuter name. It's now called **Floofs**.

| Reference | Principle | Where it shows up |
| --- | --- | --- |
| [W3C: Understanding SC 1.4.3 Contrast (Minimum)](https://www.w3.org/WAI/WCAG22/Understanding/contrast-minimum.html) | Text needs 4.5:1 against what's behind it (3:1 for large text); inactive controls and pure decoration are exempt | A test walks every screen in all four looks and fails on any text under 3:1; `Ink.readable()` deepens coloured words (snack tags, trait names, links) until they reach 4.5:1; the decorative drop numbers are hidden from screen readers |
| [Material Design: Dark theme](https://m2.material.io/design/color/dark-theme) | Saturated colours and very faint greys don't read on dark surfaces; use medium-emphasis text, not near-background tones | Arcade and Street no longer use their faintest grey for any words; secondary text uses the readable "soft" tone |
| [Android: Dark theme and Force Dark](https://developer.android.com/develop/ui/views/theming/darktheme) | Apps with their own dark theme should not be darkened again by the system | `forceDarkAllowed=false` on the app theme, and the window background follows the chosen look |
| [Material Design: Text legibility](https://m2.material.io/design/color/text-legibility.html) and [NN/g: Text over images](https://www.nngroup.com/articles/text-over-images/) | Protect text on pictures with a scrim, tested against the worst background | Pocketville's title sits on a soft dark fade with a text shadow, readable on the brightest daytime sky |
| [Compose: Support user-scalable content](https://developer.android.com/develop/ui/compose/accessibility/scalable-content) | No fixed heights for text; check layouts at large font sizes so nothing overlaps | Vibe cards stack the preview above the name and let the preview shrink; the page scrolls on short screens; tested at 640–850 dp tall and 100–130 % text |
| [Duolingo: Character illustration guidelines](https://design.duolingo.com/illustration/characters) | Simple characters can be posed; eyes and poses carry personality | The personality card shows the character itself acting out its trait, and its favourite things as small pictures of it doing them, instead of emoji |
| [Khronos: EGL_KHR_partial_update](https://skia.googlesource.com/external/github.com/KhronosGroup/EGL-Registry/+/7ac3cbcf2e1c4ee83091a61098c4aca559cbb8c4/extensions/KHR/EGL_KHR_partial_update.txt) | When only part of the screen is redrawn, the rest comes from older buffers; if those are stale, old frames show through | All previews now step on one shared beat and the whole window is repainted on that beat, so no part of the screen relies on an old buffer |

Also: in the Paper look, a card's hard shadow was drawn under the whole card, so see-through card colours turned dark; the shadow is now drawn only where it sticks out. Pack cards scrolled into view no longer wait their turn to appear.

## 14. Nothing glitchy: solid screens and scrolling that always works (v0.6.3)

What testers said: sometimes a page wouldn't scroll and things jumped quickly up and down, and once the whole app turned into a faint, shifted copy of the Care page that stayed that way.

What was going on:
- **The faint screen.** Pressing back, or the widget opening a page, while another page was still sliding in could leave the slide stuck at its first frame: the page sat nearly see-through and shifted to one side. A stress test reproduces it ("back 2 frames into opening a page"). The tab switch also used a fade-and-slide of the whole screen, which can be caught the same way.
- **Can't scroll / things flying up and down.** The little characters in the previews grabbed the finger the moment it landed on them, so a swipe that started on a character picked it up and flung it around instead of scrolling the page. Pack cards also bounced back in every time they scrolled into view.

| Reference | Principle | Where it shows up |
| --- | --- | --- |
| [Kotlin Slack: back pressed during a screen transition](https://slack-chats.kotlinlang.org/t/22936242/i-am-facing-a-bug-where-if-i-press-the-back-button-when-i-m-), [system back while transitioning](https://slack-chats.kotlinlang.org/t/23109219/is-it-possible-that-using-the-system-back-while-transitionin) | Navigating again while a page transition is running can leave a screen half-way; don't start a new move until the current one has finished | One move at a time: anything asked for mid-slide (back, a tap, the widget) waits and happens the moment the slide ends; only the latest request waits |
| [Material Design: The motion system](https://material.io/design/motion/the-motion-system.html) | Bottom-bar destinations aren't related in space, so switching between them shouldn't slide as if they were | Tabs switch straight away, nothing half see-through; only the bar's highlight moves. Each tab also remembers how far down you were |
| [Android: Manage touch events in a ViewGroup](https://developer.android.com/training/gestures/viewgroup) | A finger that moves past the touch slop is a scroll and belongs to the scrolling container, not to whatever is under it | A swipe that starts on a character scrolls the page |
| [Compose: Understand gestures](https://developer.android.com/develop/ui/compose/touch-input/pointer-input/understand-gestures) | A child sees touches first and can consume them; consume only what you really handle | Where characters are there to play with (the welcome screen, the pack page's phone, the squad, care pages) touching one and moving carries it at once. Only in the long list of pack cards, where most swipes are meant to scroll, does a swipe that starts on a character scroll the list; there a character is picked up by holding it still for a quarter of a second (the same hold-to-move as app icons on a home screen). Taps poke them straight away everywhere (v0.6.4: 0.6.3 had made every scene wait for a hold, so on the welcome screen dragging seemed broken) |
| [Material Design: Navigation transitions](https://material.io/design/navigation/navigation-transitions.html) | Forward and back moves are spatial: the new page comes in from the side, back reverses it | Pages slide in solid from the right and slide back out; nothing fades, so a page caught mid-move can only be a little to one side, never a ghost |

Also: back pressed twice while a page is still sliding away no longer takes away the main screen (before, pages opened after that had nothing under them and back stopped working); the "card grows into the page" effect was removed (a known source of stuck overlays when interrupted); pack cards rise in once, for the first screenful only, and settle without a wobble; a pressed card that turns into a scroll springs straight back instead of bouncing while the page moves.

Testing: a stress test taps tabs faster than they can animate, opens and closes pages at every frame of a transition, starts back swipes and lets go, sends the app away mid-animation, opens pages from the widget while away, changes the look mid-animation, and presses back twice during one slide, and then does all of it at random; after each burst exactly one screen must be showing, in place, with its words fully drawn, and back from a page must really go back. A scroll test drags every page from fifteen points (on cards, buttons and characters), flicks it up and down and checks it never reverses or wobbles, then leaves it alone and checks nothing moves.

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
