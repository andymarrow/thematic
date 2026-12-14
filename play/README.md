# Google Play kit

Everything to paste into Play Console for Floofs. Graphics are in `graphics/`.

## 1. Create app

| Field | Answer |
|---|---|
| App name | Floofs |
| Default language | English (United States) – en-US |
| App or game | App |
| Free or paid | Free |
| Declarations | Tick both |

## 2. Store listing (Grow users → Store presence → Main store listing)

**App name** (30 max)

```
Floofs
```

**Short description** (80 max)

```
Tiny pets that nap on your clock and hang off your battery.
```

**Full description** (4000 max)

```
Floofs are tiny roommates for your phone.

They nap on your clock, hang off your battery, sit on your app icons and wave when you come back.

Low battery? They feel it too.
Plug in? Party.
New message? Special delivery.
Tilt your phone? Whoops.
Bedtime? Nightcaps on.

PICK YOUR SQUAD
Cats, dogs, bunnies, axolotls, red pandas and more. Mix them and make them big or small.

LOOK AFTER THEM
Snacks, baths and playtime. Keep a streak going and watch them grow.

COLLECT
A free box every 12 hours. 48 to find, and the rare ones each have their own power.

FRIENDS
Swap with friends and have friendly 3 against 3 battles.

MAKE IT YOURS
Four looks for the app. Sticker, line art, soft and pixel styles for your floofs.

A home screen widget shows who's hungry and who needs a bath.

Your floofs see where the clock, battery and app icons are so they can sit on them. Nothing on your screen is kept or sent anywhere.
```

**Graphics**

| Slot | File |
|---|---|
| App icon (512 × 512) | `graphics/icon-512.png` |
| Feature graphic (1024 × 500) | `graphics/feature-graphic.png` |
| Phone screenshots (in this order) | `graphics/phone-1.png` … `graphics/phone-6.png` |

**Category:** Personalization. **Tags:** Virtual pets, Live wallpaper / personalization, Casual.

**Contact details:** your support email (it is shown on the store). Website: `https://floofs-world.miheretab.space`

## 3. App content (Policy → App content)

**Privacy policy**

```
https://floofs-world.miheretab.space/privacy
```

**App access:** All or some functionality is restricted. Add instructions:

```
Collecting, battles and swaps need an account. Tap Collect, then Sign in with Google. Any Google account works. Everything else works without signing in.
```

**Ads:** No, my app does not contain ads.

**Content rating:** Category "All other app types". Violence: the battles are cute and bloodless, so pick the mildest cartoon option if it asks. Sexual content, language, drugs, gambling: none. Users can interact: yes (friends, swaps and battles; there is no chat). Shares location: no. Digital purchases: yes.

**Target audience:** 13–15, 16–17, 18 and over. Don't tick anything under 13. "Could your app appeal to children?" Yes, it may unintentionally appeal; accounts are 13+ (privacy page says so).

**News app:** No. **Government app:** No. **Financial features:** My app doesn't provide any financial features. **Health:** My app doesn't have any health features.

### Data safety

- Does your app collect or share any of the required user data types? **Yes**
- Is all of the user data collected by your app encrypted in transit? **Yes**
- Which of the following methods of account creation does your app support? **OAuth** (Sign in with Google)
- Do you provide a way for users to request that their data be deleted? **Yes**
- Delete account URL: `https://floofs-world.miheretab.space/delete`

Data types. Every one: **Collected: yes, Shared: no, Processed ephemerally: no.**

| Data type | Required or optional | Why |
|---|---|---|
| Personal info → Name | Optional | App functionality, Account management |
| Personal info → Email address | Optional | App functionality, Account management |
| Personal info → User IDs | Optional | App functionality, Account management |
| Personal info → Other info (Google profile picture) | Optional | Account management |
| Financial info → Purchase history | Optional | App functionality |
| App activity → App interactions | Optional | App functionality |
| App activity → Other user-generated content (wishes and feedback) | Optional | App functionality, Developer communications |
| App info and performance → Other app performance data (app version, phone make, model, Android version) | Required | Analytics |
| Device or other IDs | Required | Analytics, Fraud prevention, security and compliance |

Accessibility and the screen: nothing is collected. It stays on the phone, so it isn't listed.

### Sensitive permissions and APIs

**Accessibility API**

- Is your app an accessibility tool? **No**
- Core functionality and why it needs the AccessibilityService API:

```
Floofs puts small animated characters on the phone's status bar, home screen and app icons. The AccessibilityService is the only way to know where the clock, battery, signal and app icons are on screen, which app is in front (so characters hide inside apps), and when a notification arrives (so a character can react). It is not an accessibility tool. Before it is turned on, the app shows a full-screen message that explains exactly this and asks the user to tap Agree. No screen content, typed text or notification text is stored or sent off the device.
```

- Video: record the phone screen (see "Videos" below), upload to YouTube as Unlisted, paste the link.

**Foreground service: Special use**

```
OverlayService keeps the animated characters drawn over other apps while the user has them switched on. It starts only when the user turns the characters on, shows an ongoing notification, and stops when they are turned off. No other foreground service type fits a persistent decorative overlay.
```

**Videos** (one recording can cover both, 30–60 seconds):

1. Open Floofs fresh, pick a squad, tap the button that turns them on.
2. The "Turn on Accessibility?" message appears. Tap Agree.
3. Android settings open. Turn on Floofs characters.
4. Go home: the characters sit on the clock and battery. Open an app: they hide. Pull down the notification shade so the "characters are out" notification shows.

## 4. App signing and the first upload

Floofs uses one key for Play and for the website, so both builds update each other.

1. Testing → Internal testing → Create new release.
2. Under App signing choose **Use a different key** → **Export and upload a key from Java keystore**.
3. Download the **encryption public key** (`encryption_public_key.pem`) and send it to Claude. Claude sends back `output.zip`.
4. Upload `output.zip` there, then upload `Floofs-0.9.0.aab`.
5. Release notes: `First release on Google Play.`
6. Add yourself as an internal tester and install from the link.

## 5. Getting to production

New personal developer accounts must run a **closed test with at least 12 testers opted in for 14 days in a row** before production opens. Testing → Closed testing → create a track, add the testers' Google emails, share the opt-in link, wait 14 days, then Apply for production.

## Things review may flag

- **The website pass link.** Play wants digital unlocks sold through Google Play Billing outside the US programs. If they reject it, the fix is a build without the link.
- **Battery optimisation permission** (`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`). Kept so the characters stay out; if flagged, it can be removed.
