# Floofs for Linux: research and design brief

The ask: one Floofs for every Linux (Mint, Ubuntu, Fedora and the rest), with everything the Mac and Windows apps
have, respecting what is different on Linux. Research first, December 2026.

Full research notes (with a source after every fact) were kept with the session: the Linux landscape (who uses what,
packaging, tray, start at sign-in) and a feasibility study of floofs on X11 and Wayland, with hands-on tests.

## What was looked at

| Reference | What it showed | Principle taken | Where it's used |
| --- | --- | --- | --- |
| Pinterest, "cute linux desktop setup" (pinterest.com/search/pins/?q=cute%20linux%20desktop%20setup) | Linux desktops are personal: pastel themes, bars on top, panels at the bottom, docks on the left, tiled windows edge to edge, "desk buddy" setups | Never assume where the panel is; read every edge, and let floofs live wherever the bars really are | The Linux screen reader (panels, work area) |
| Pinterest, "linux desktop pet" (pinterest.com/search/pins/?q=linux%20desktop%20pet) | Pets on Linux are mostly old (Neko, eSheep) or fan-made; "cute desk buddy" is a real trend | A polished, original companion stands out | Website copy |
| Dribbble, "linux app gnome" and "kde plasma panel" | GNOME and KDE apps follow the system's light/dark choice; KDE's Breeze icons are flat and quiet | The Floofs window follows the system's light/dark; the tray icon is a flat monochrome Mochi | Window chrome, tray icon |
| StatCounter, Steam Hardware Survey (Nov 2026) | Linux is about 5–6% of desktops; Mint, Ubuntu, Fedora, SteamOS, Bazzite and Arch-based systems lead | Mint and Ubuntu first; SteamOS/KDE close behind | Order of work and tests |
| GNOME 49/50, Fedora 43, Ubuntu 25.10/26.04, Plasma 6.8 release notes | GNOME dropped its X11 session (GNOME 50, March 2026); Plasma 6.8 is Wayland only; Mint/Cinnamon still starts on X11 | One engine that works on X11 and, through Xwayland, on Wayland | `LinuxStage` |
| Shijima-Qt (archived April 2026), ShimeLinux, Gnomelets, OpenPets | Pets run as X11 apps under Xwayland; on KDE a KWin script reports every window; on GNOME full window riding needs a Shell extension | Same: Xwayland floofs, a bundled KWin script on KDE, an optional GNOME helper later | Screen readers per desktop |
| Flathub's rules and AI policy (2026) | Closed apps may ship by URL; a one-time unlock is fine if stated; the manifest and the submission must be done by a person, not an AI tool | Website downloads first; Flathub with the owner submitting | Packaging plan |
| JDK 22–25, Compose for Desktop, KDE bug 498824 | Java's tray only speaks the old X11 tray: no icon on GNOME, an icon that doesn't respond on KDE | Our own tray over D-Bus (StatusNotifierItem); the app works fully without a tray | `LinuxTray` |

## Tested here (December 2026)

- **Our stack on a real Xfce desktop** (Xvfb, xfwm4 with its compositor, xfce4-panel), JVM + JNA: read the window
  manager, the work area, every window bottom to top with its frame (title bar 29 px), both panels; made see-through
  32-bit floof windows outside the window manager; a floof stood exactly on the bottom panel's top edge and one on a
  window's title bar; a click on a floof stayed with it, a click beside it reached the window underneath.
- **The research agent** ran the same idea on Cinnamon 6.0, Xfce, Openbox with and without a compositor, headless
  GNOME Shell 46 (Wayland, with an X11 pet over a native Wayland window), sway and KWin script loading.
- Traps found: JNA's `XSetWindowAttributes` writes Java `true` as -1 (X refuses it), its `XErrorEvent` has two fields
  swapped, Xlib's default error handler ends the process; without a compositor see-through parts turn black (use a
  shape); windows the window manager manages may ignore click-through on xfwm4/Openbox (use windows outside it).

## What floofs can do, per desktop

| | Mint Cinnamon, Xfce, MATE (X11) | KDE Plasma (Wayland; Kubuntu, Fedora KDE, SteamOS, Bazzite) | GNOME (Wayland; Ubuntu, Fedora, Debian, Zorin) | Others (COSMIC, sway, Hyprland) |
| --- | --- | --- | --- | --- |
| Live on the screen, see-through, never in the way | yes | yes | yes | yes |
| Stand on the panel / bar | yes | yes | yes (top bar) | the screen's edges |
| Sit on the clock, menu button, launchers | yes | to check | yes (top bar, Ubuntu's dock) | no |
| Ride the top edges of windows | every window | every window (KWin script) | older apps only; every window with the optional Floofs helper | edges only |
| Hide when something goes full screen | yes | yes | on the main screen; everywhere with the helper | partly |
| React to the pointer | yes | yes | with the helper | no |
| What people do | nothing | nothing | nothing (helper optional) | nothing |

## Principles

1. **One download, every Linux.** One app built for X11; Wayland desktops run it through Xwayland, which every one
   of them ships. 64-bit PCs first, ARM later.
2. **The same app.** Every tab, floof, outfit, move and pack is the shared code; only words that name the computer
   change ("your computer", "panel", "top bar").
3. **Read the real edges.** Panels can be anywhere; floofs use what the screen says, not what's usual.
4. **Never in the way, and never over a locked screen.** Floof windows are their own size, never take focus, never
   show in the taskbar or Alt+Tab; clicks beside them go through; they hide for full screen and the screen lock.
5. **Light and sharp.** Drawn by Skia into small windows (not the GPU path that turns invisible on NVIDIA), at the
   screen's real scale so 125% and 150% stay crisp.
6. **Plain to install.** Three choices on the website, named for people: "Ubuntu and Mint (.deb)", "Any Linux
   (AppImage)", and later Flathub. Nothing to type in a terminal.
7. **Sounds stay off** until chosen in Settings.

## The plan

1. **Linux platform layer**: `LinuxStage` (floof windows via JNA, outside the window manager, click-through shape,
   bounding shape when there's no compositor), `LinuxProbe` (EWMH: windows, frames, panels, work area, full screen,
   per monitor; event-driven), session detection, `LinuxTray` (StatusNotifierItem over D-Bus), start at sign-in
   (XDG autostart), `floofs://` links (.desktop scheme handler, second launch hands the link to the first), one
   Floofs at a time, the real scale, the screen lock.
2. **KDE**: a bundled KWin script loaded over D-Bus that reports every window, panel, full screen and the pointer.
3. **GNOME**: top bar from the work area, its items and the dock via accessibility; X11 apps' windows. Later, an
   optional Floofs helper extension for every window (reviewed on extensions.gnome.org).
4. **Packaging and checks**: `linux.yml` builds and tests, makes the `.deb` (and `.rpm`) with jpackage and the
   AppImage with appimagetool, installs them, and runs Floofs on Xfce, Cinnamon and headless GNOME with screenshots,
   like the Windows tour. A "Linux download" workflow publishes `linux-<version>`.
5. **Website**: a Linux tab on the download page, with the three downloads and simple steps.
6. **Flathub**, submitted by the owner (Flathub's rules don't allow an AI tool to make the submission).
