# Floofs for Windows: research and design brief

The ask: everything the Mac app has (every tab, every floof, the Mall, packs, care, the world, the pass) on Windows,
the same app and the same look, respecting what is different on Windows. Simple, obvious and fast.

## What was looked at

| Reference | What it showed | Principle taken | Where it's used |
| --- | --- | --- | --- |
| Pinterest, "windows 11 taskbar system tray" (pinterest.com/search/pins/?q=windows%2011%20taskbar%20system%20tray) | Windows 11's taskbar: a middle group with Start first, then the app buttons; at the right, the tray (Wi-Fi, volume, battery) and the clock as time over date; the taskbar's own right-click menu is a small light rounded card, one short line per row | The taskbar is the PC's menu bar and Dock in one strip. Floofs sit on its top edge and on its buttons. The Start button is the one landmark every PC has | `WinProbe`, `WinTaskbar` (reads buttons, Start, tray, clock), `Engine.planTray`, the pretend PC in the previews (`MacPreview.kt`), the tray menu's look (`WinTray.kt`) |
| Pinterest, "shimeji desktop pet" (pinterest.com/search/pins/?q=shimeji%20desktop%20pet) | Desktop pets drawn from existing shows and games (nothing to copy), standing on the taskbar's top edge | Pets stand right on the taskbar, at the same height as the buttons' top edge; a pet's window is only the pet | The taskbar's top edge is the floofs' floor (`Desk.trayBelow`), one small window per floof (`WinStage`) |
| Dribbble, "installer setup wizard app" (dribbble.com/search/installer-setup-wizard-app) | Sign-up and set-up flows (Hyfin, Oplist, Pathline): one thing asked per page, one strong button, the rest quiet | An installer asks nothing it doesn't need. Floofs' asks nothing at all: no folder, no Start menu group, no administrator; the last page says it's ready and opens Floofs | `desktop/installer/windows/Floofs.iss` |
| Microsoft, notification area guidance (learn.microsoft.com/windows/win32/uxguide/winenv-notification) | A click on a tray icon shows what people most want; a right-click shows a menu with Open first in bold and Exit last; ticks for what's on | Click: open Floofs. Right-click: Open Floofs (bold), Call them over, Snack time, Hide for an hour, Open when I sign in (tick), Copy report, Exit | `WinTray.kt` |
| Microsoft, title bar and DWM colours (learn.microsoft.com/windows/win32/api/dwmapi/ne-dwmapi-dwmwindowattribute) | Windows 11 lets an app colour its own title bar, border and caption buttons while keeping Windows' frame | Keep Windows' frame (Snap, resizing, buttons where people expect them, on the right) and paint it the den's colour with no title, so it reads as one piece with the den, as on the Mac | `WinScreen.titleBar`, `AppWindow` in `Main.kt`, `MacDen` (`denTop`) |
| Microsoft, window features and extended styles (learn.microsoft.com/windows/win32/winmsg/window-features) | Layered windows with per-pixel alpha let clicks through their clear pixels; tool windows have no taskbar button and stay out of Alt+Tab; "no-activate" windows never take the focus | The floofs never get in the way: clicks anywhere but on a floof reach the window under it, a floof never steals the keyboard, Floofs adds nothing to Alt+Tab | `WinStage` |
| Raymond Chen, "NonRudeHWND" (devblogs.microsoft.com/oldnewthing/20250522-00/?p=111211) | A window covering the whole screen is taken for a full-screen app, and the taskbar steps aside for it | Never cover the screen: each floof has a window its own size, marked as not full-screen | `WinStage.newSlot` |
| Compose for Desktop 1.8.2 and skiko 0.9.4.2 sources (read by the research agent) | A see-through Compose window on Windows redraws the whole window every frame through Direct3D, ~130 MB at 4K, and has open bugs (blank window when Direct3D can't start, lost transparency) | The Mac's one big layer is the wrong tool on Windows; small layered windows painted by Skia on the processor cost what the floofs cost and need no graphics card | `WinStage` (the Mac keeps its layer) |

## Principles

1. **The same app.** Every tab, page, floof, outfit, move and pack is the shared code the Mac runs; only words that
   name the computer change ("your PC", "taskbar", "Start button", "Wi-Fi"). No new screens.
2. **Windows' own manners.** The window has Windows' buttons on the right; the menu by the clock follows Windows'
   order; "Exit", "sign in" and "Start" are Windows' words. Nothing to switch on: Windows lets any app see the
   taskbar, so there is no permission page.
3. **Never in the way.** A floof window is the floof's own size, never takes the focus, never shows in the taskbar
   or Alt+Tab, never covers the screen. Clicks next to a floof go to the window under it.
4. **Light.** The floofs' windows cover about 1% of the screen in the tests; drawing happens only where they are,
   at the pace they need (a few frames a second asleep, the screen's own pace when playing).
5. **Sounds stay off** until chosen in Settings, as on the Mac.
6. **Flat.** The installer's pictures are Mochi on the app's cream, no gradients, no words. The tray menu is a flat
   card with a one-pixel border, rounded by Windows itself.

## What is different on Windows (on purpose)

| Mac | Windows |
| --- | --- |
| Menu bar along the top: floofs hang from Wi-Fi, battery, clock | Taskbar along the bottom: floofs sit on Wi-Fi, battery and the clock (the clock one naps on it) |
| The camera floof plays at the notch | The camera floof keeps the Start button company |
| The Dock's icons | The taskbar's buttons |
| Accessibility has to be switched on | Nothing to switch on |
| One see-through layer over the screen | One small window per floof (or group touching) |
| Floofs.pkg into Applications | Floofs-Setup.exe for this person only, Start menu entry, no administrator |
| Open when I log in | Open when I sign in (Windows' Run entry; Task Manager's Startup switch is respected) |
| Quit Floofs | Exit |

Taskbar at the top: it's treated as a menu bar. On a side or hiding itself: the floofs walk the bottom of the screen
and the windows, clear of the strip that brings a hidden taskbar back.

## Checked by

- `WinSceneTest`: on a pretend Windows 11 laptop at 150%, the clock floof sits on the clock, the camera floof on the
  Start button, nobody hangs from the top; the floof windows, put back together, show exactly what one full-screen
  drawing shows, and never overlap.
- `WinScreensTest`: every tab drawn the Windows way (pictures in `desktop/build/screens/win-ui-*.png`).
- `.github/workflows/windows.yml`: builds and installs on a real Windows machine, opens Floofs and asks Windows where a
  click on a floof and next to one would land; keeps a screenshot, CPU and memory with the run.

## Not yet

- Signing: until Floofs is signed (or in the Microsoft Store), Windows shows "Windows protected your PC" once; the
  download page says how to get past it ("More info", then "Run anyway").
- Floofs stay on the main display, as on the Mac.
