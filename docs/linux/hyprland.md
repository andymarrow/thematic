# Floofs on Hyprland (Omarchy): research and design brief

The ask: someone tried Floofs on Omarchy (Arch with the Hyprland desktop). The floofs came out, but each one sat in
a dark box, they looked glitchy, and there was not much to do with them. Make Hyprland as good as the other
desktops. Research first, December 2026.

## Why it looked broken

Floofs on Linux draws each floof in a small see-through X window (Hyprland runs those through Xwayland). Omarchy's
own settings (`default/hypr/looknfeel.conf`, `windows.conf`) turn every one of those into a box:

- `decoration:blur` is on, darkened (`brightness 0.60`): anything behind a see-through window is blurred and
  dimmed. That is the dark box.
- `decoration:shadow` is on: a shadow around each window's rectangle.
- `windowrule = opacity 0.985 0.96, match:class .*`: every window is made a little see-through, floofs included.
- `animation = windows, 1, 3.79, easeOutQuint`: Hyprland slides a window to its new place instead of moving it.
  Floofs move their windows many times a second, so they trail and wobble.
- `xwayland:force_zero_scaling = true`: X programs see the screen's real pixels; anything not told the scale is
  drawn tiny or blurred.

## What was looked at

| Reference | What it showed | Principle taken | Where it's used |
| --- | --- | --- | --- |
| Omarchy's Hyprland and Waybar settings (github.com/basecamp/omarchy, `default/hypr/*.conf`, `config/waybar/config.jsonc`) | Blur, shadows, 96% opacity and slide animations for every window; a 26-point Waybar along the top (workspaces left, clock in the middle, tray, network and battery at the right end); notifications from mako at the top right | Don't be a window on Hyprland: be a layer, like the bar | `WlStage` |
| Hyprland's source, `src/desktop/view/LayerSurface.cpp` | A layer that changes size or place jumps there (no slide) except during its opening fade; layers get no blur, shadow or opacity unless a layer rule asks for them | One layer over the whole screen, opened once and never moved; the floofs are drawn inside it | `WlStage` |
| Hyprland IPC (wiki.hypr.land/IPC) | Two sockets: one for questions (monitors, clients, layers, cursor position), one that announces events. Hyprland answers questions synchronously, so a connection left open freezes it. There is no event for a floating window being dragged or resized | Ask briefly (open, ask, close, with a short timeout); listen to events; look again a few times a second only while something could be moving | `Hypr`, `HyprProbe` |
| Hyprland dispatchers (wiki.hypr.land/0.53.0/Configuring/Dispatchers) and its source (0.55-0.57: Lua configs) | `setfloating` and `movewindowpixel` target a window by `address:`; with a Lua config (all of 0.57, Omarchy 4) a dispatch must be Lua, `hl.dsp.window.float({ action = "set", window = "address:0x…" })`, and Hyprland centres the floating window itself | The Floofs window floats in the middle of the screen at its usual size, in whichever language Hyprland speaks | `HyprProbe.floatOurs` |
| Omarchy 4 ("quattro" branch): its shell's dock (`DockWindow.qml`) | A layer across the whole bottom, 200+ points tall (room for its menus), keeping no room for itself, hidden once a window is open | A dock is not something open over the floofs | `HyprProbe` |
| qs-vpets (github.com/jesperls/qs-vpets): Pokémon pets for layer-shell desktops | Pets in layer-shell surfaces, perching on window ledges found through each compositor's IPC | Same split: layer to draw, IPC to know the windows | `WlStage`, `HyprProbe` |
| wayland-bongocat (github.com/saatvik333/wayland-bongocat) | Lives on a screen edge, hides under full-screen windows, sharp at any scale | Draw at the screen's own scale (fractional scale protocol), hide for full screen | `WlStage` |
| Wayneko (leon_plickat.srht.site/wayneko.html) | A Wayland client only hears the pointer over its own surface | Pointer over a floof: from the layer itself; elsewhere: Hyprland's cursor position, a few times a second | `WlStage.pointer` |
| goob (github.com/NovusEdge/goob) | Moving native Wayland surfaces around "fought the compositor at every turn" | Never move the surface; move the floofs inside it | `WlStage` |
| Pinterest, "hyprland rice waybar desktop" | Wallpaper-first desktops, thin bars, gaps between windows, bars that float away from the edge | Find the bar wherever it is (top or bottom, touching the edge or floating); don't sit floofs in a tile's top edge right under another tile | `HyprProbe` |

## How floofs behave on Hyprland

- **Drawn in a layer**, the way Waybar is drawn: no box, no shadow, no blur, no slide, sharp at 1.25x, 1.5x, 2x.
  Clicks reach a floof only where it is drawn; everywhere else they go to the window below.
- **Picked up**: while a floof is held, the whole layer takes the pointer, until it's let go. Hyprland keeps the
  pointer on what was pressed only while some window has the keyboard (`InputManager`, "if we are holding a pointer
  button ... keep focus on last surface", which asks for a focused surface first): on an empty desktop, or with
  nothing open but Omarchy's dock, it handed the pointer to whatever was under it as soon as it left the floof, and
  let go of the button there, so the floof dropped out of the hand. (Found on real Hyprland; sway, which stood in for
  it, keeps the pointer either way.)
- **A room of their own**: on Hyprland the windows fill the whole screen as tiles, so a floof anywhere would cover
  something: a tab, a terminal's prompt, an editor's last lines. So the floofs ask Hyprland for a strip along the
  bottom of the screen, the way a bar asks for its room (a see-through layer with an "exclusive zone", nothing to see
  or click in it), and the tiles end above it. The strip is as tall as the tallest floof standing, ears and hats
  included, measured from the floofs themselves in their first seconds out (`HyprRoom`), and then kept: the windows
  move once, and again only when the squad or a size changes in the app. It goes away while they're tucked away.
  Floofs live in it and never hang from the bar, so a workspace change never sends them climbing or falling across
  windows. Sparkles, notes and the like end at the strip's top.
- **The bar**: found from the room Hyprland keeps for it (or its layer). The battery, Wi-Fi and clock floofs sit on
  the floor below where those are on the bar (Waybar's settings say which side each one is on: the person's own, or
  else Waybar's stock ones in /etc/xdg). A bar along the bottom stays at the edge and the floofs' room is just above
  it: they stand on the bar, as on a Windows taskbar. (If the bar opens again later and Hyprland puts it above the
  room, the room is made again so it goes back on top.)
- **Windows**: the ones on the workspace you're looking at. Floofs ride a floating window only when there is nothing
  but the desktop above it (above one over the tiles is someone's work), never the top edge of a tile, and only the
  part of its top that no window in front of it covers or reaches over (a floof there would be drawn over that
  window). The Floofs window too, and anywhere along its top while it's the window in use: go back to a tile and
  the floofs on it over the tiles hop down. While a floating window is dragged it is
  looked at every frame (only that window is asked about).
- **Perches**: the windows tiled right under the bar have only the bar's height above them, so a floof sitting on one
  is drawn small (about as big as on a phone's status bar), its head over the bar, and only where the bar above is
  empty: never over the workspaces, the clock or the icons (where those are is read from Waybar's settings or the
  Notch's; with neither known, no perches).
- **The floor**: the bottom of their room.
- **Omarchy 4's dock** keeps no room of its own and comes back when the pointer reaches the bottom edge. With a strip
  along the bottom it would sit above it, and that edge would no longer bring it back. So while a dock is along the
  bottom (and for a minute after it was last seen), the floofs keep no room at all: the tiles get the whole screen
  under the bar, and the floofs stand on the screen's bottom edge over them, as on a Mac, the clock and battery ones
  below the clock and the battery. They can be carried anywhere and put on any window they can sit on. The dock shows itself while no window is
  open, over the bottom edge: the floofs' layer is then on the overlay level, above it, so they can still be picked up.
  While its icons are out, no floof sits in front of them (a click there is for an app): Hyprland says only where the
  dock's layer is (the whole width, 200+ points tall), so the row of icons is worked out the way the dock lays it out
  (`OmarchyDock`, from `DockWindow.qml`): one 48-point slot per app at the stock text size (the apps button, the pinned
  apps from `~/.config/omarchy/shell.json` or Omarchy's defaults, and running apps that aren't pinned), growing with
  `shell.toml`'s `[font] base-size` and `[spacing]`, in the middle of the bottom edge, 51 points tall. It's out on an
  empty workspace ("first-app", Omarchy's choice) or always ("always"). That row and a slot past each end (its menus
  open above the icons) are kept clear (`Desk.keepOut`, `World.floorKeep`): the clock, battery and Wi-Fi floofs sit
  beside it, a visit or a home there moves to its nearer side, one dropped there walks off it, and two meeting there
  meet beside it; walking past is fine. A dock as big as its own icons (nwg-dock) is its own row. (Only a dock
  along the bottom counts: not one down a side, nor a dock's grid of apps over the whole screen.) Omarchy 4's column for notifications (see-through, always there, down the right) is not taken for
  something open over the floofs; the cards in it are drawn above them, as a window would be.
- **Stepping aside**: under a notification, a launcher or anything else that opens over the screen as a layer, the
  part of a floof there isn't drawn or clicked.
- **Full screen**: floofs hide while a window fills the screen.
- **Not on screen** (locked, the screen asleep): nothing is painted; the desktop says when it shows a picture, and
  stops saying it then.
- **Hyprland slow to answer**: the windows stay where they were; the cursor is asked for on a thread of its own.
- **The connection to the desktop ends**: the layer opens again (and if it can't, the floofs go back to windows).
- **The Floofs window** opens floating in the middle of the screen at its usual size, clear of the floofs' room and
  with room above it for a floof to sit on it (as much as a floof needs, as long as the window can stay 500 points
  tall; never into the room nor off the screen, its smallest size never more than its place): a window rule for this
  session of Hyprland floats it from the start (in Hyprland's own words, or in Lua from 0.55 on), and the window asks
  for the same size and place Floofs gives it. In its first few seconds it is put right if it ends up elsewhere;
  once it has been right, it's the person's to move and size.
- **Scale changes**: drawn at the scale the desktop asks for as soon as it asks; nothing is shown at the old size.

## Plugins: Omarchy's Notch

The Notch plugin (github.com/mikaelendale/omarchy-notch, Omarchy 4) replaces the bar with a notch in the middle and a
pill in each top corner, and restyles the dock and notifications. Read from its source (`HyprNotch`):

- Its bar is one layer ("mike-notch") on the overlay level, the width of the screen, as tall as the open notch while
  it's open. It keeps the closed notch's height at the top (34 points, 8 more when it floats), or nothing in its
  "full screen" mode. Floofs take that height as the bar's, whatever the layer's own height is just then.
- The time, Wi-Fi and battery floofs sit right under those items: where each one is (left corner, notch, right
  corner, and in which order) comes from the plugin's own settings (`~/.local/state/mike-notch/prefs.json`), and the
  item sizes, spacing and padding from its QML: Claude's mark (18, always there) before the time, the time at its own
  width (Adwaita Sans 13 DemiBold, measured when the font is there), Wi-Fi 15, Bluetooth 8.68, the battery 25 (34.5
  with its bolt while charging or full on the charger, and nothing at all on a computer with no battery), workspace
  dots 16 + 12 for each other one. Attached, floating (8 in from each side) and unified (22 further in) are each
  laid out as the plugin does; in its "full screen" mode the corners go and every item is in the notch, left to
  right; with the corners on one chosen screen, the other screens have them in the notch too. Checked against a
  pretend notch drawn as the QML lays it out: each floof within a point of its item.
- While the notch is open or showing a toast (it writes how far down it reaches to `notch.json`), the floofs under
  it step aside, as under a notification. So do the ones under a corner while it's open: on the pointer (Hyprland
  says where it is), and by itself for six seconds as the battery crosses 15% or 5% unplugged.
- Not known from outside: an agent waiting on you ("needs you" by the mark moves the time right a little while it
  waits), music playing and the privacy dots (they come and go in their row).
- With its dock along the bottom, the floofs keep no room (as with Omarchy 4's dock): nothing is added under the notch.
- Its blur rules name its own layers only; nothing of the floofs' is blurred.

## niri

A person on niri saw the floofs only inside the Floofs window, and Floofs ended after a while. niri runs X programs
through xwayland-satellite, which turns each small floof window into a pop-up of the Floofs window, and niri keeps a
pop-up inside its window's column. When satellite stumbles (it can, with many small windows moving all the time),
every X program goes with it, Floofs too. So on niri the floofs live as on Hyprland: in a layer of their own, with a room
of their own along the bottom. niri's real answers, recorded for the tests, are in
`desktop/src/test/resources/niri/`.

- **Asking niri**: its socket (`$NIRI_SOCKET`) takes one line of JSON and answers with one line, on a connection
  kept open; a second connection hears what happens (windows opened, moved, closed; the workspace changed; the
  overview opened). `Niri` puts niri's answers in Hyprland's shape, so the floofs' map of the screen is the same
  code as on Hyprland (`HyprProbe`).
- **The bars**: niri doesn't say where they are. A see-through layer on the background level that keeps no room is
  given the size of what the bars leave free; two tiny pop-ups of a see-through dot in the corner, asked for far off
  up-left and down-right, are slid by niri into that free part and say where it is; one more says where the floofs'
  room is. From that the bar along the top (or the bottom, or a side) is known, and named after one of niri's
  layers (Waybar, a dock). niri makes room for layers in the order they opened, whatever their level: a bar opened
  after the floofs' room ends up inside it, and the room is made again.
- **Windows**: as on Hyprland. niri says where the floating ones are. Where the tiles are it says only from its
  release after 26.04; before that, tiles side by side that all fit on the screen are worked out from their sizes and
  niri's gaps (read from its settings file, the main ones, not a screen's or a workspace's own; 16 if not set), and
  tiles that don't all fit are taken to fill the screen, so no floating window over them is taken for a seat. Windows
  of other workspaces, and tiles scrolled off the screen, aren't there; nor is a full-screen column scrolled half
  away (it hides nothing).
- **The Floofs window** floats in the middle at its usual size, room above it for a floof to sit, as on Hyprland.
  niri takes no rules from outside, but opens a window that can't change its size floating: the Floofs window opens
  so (never as a tile first, the other columns never move), and once niri has it floating it can change its size
  again (said to X directly: Java would take it off the screen and put it back, a new window to niri). It is the X
  window called Floofs: satellite gives every X window its own number, not Floofs'.
- **niri slow to answer** (busy, or stopped for a moment): nothing is made up from part of an answer; the screen and
  its windows stay as they were.
- **The overview** hides the floofs, as a window filling the screen does (their layer would stay full size above
  the shrunken workspaces).
- **The pointer**: niri doesn't say where it is, so the floofs know it only while it's over one of them.
- **Notifications and launchers** aren't stepped aside from: niri doesn't say where they are.

Checked on a real niri (26.04 from Arch, and its main branch, with its animations), nested in a headless sway in a
container: the floofs roam the whole width in their room, above every window, no X windows; the Floofs window opens
floating in the middle (no column, the others don't move) and can be resized; a floof dropped above it lands on it; a
floating window behind it is no seat; it fits at 1152 x 720 and 960 x 600 points; full screen and the overview hide
them; niri stopped for 4 seconds changes nothing; ten minutes without a crash. The build checks the same on every
change (`desktop/installer/linux/ci-niri.sh`, Arch in a container).

## Other tiling desktops

sway, river, niri, labwc and the X tiling window managers (bspwm, dwm, xmonad, qtile) put no frame around an X
window either. Floofs asks the window manager its name before Java's window toolkit starts (`XConn.wmName`,
`noFrames`) and tells Java so, as on Hyprland: the Floofs window's content fills it and follows a resize. On these
(but niri) the floofs live as on any other Linux, in windows of their own; Hyprland and niri give them a room of
their own.

Arch (Omarchy's base, also Manjaro and EndeavourOS) has its own package, `Floofs.pkg.tar.zst` (`sudo pacman -U`),
and takes the AppImage too: the Linux CI installs the one and opens both on a fresh Arch (the AppImage was opened
through FUSE, fuse3, which Omarchy has through gvfs, as a person would).

## Real Hyprland on every build

Sway with a pretend Hyprland (`ci-fakehypr.py`) answers the way we think Hyprland does; it can't show where we're
wrong about it. So every Linux build also runs real Hyprland (`.github/workflows/hyprland-real.yml`,
`.github/hypr/real.sh`): GitHub's Ubuntu machine loads `vkms` (a virtual screen, on the "faux" bus in newer kernels),
an Arch container gets it and runs Hyprland 0.57 with a Lua config, drawing in software (Mesa's llvmpipe), with
Omarchy's Waybar modules, two tiles and a pretend Omarchy 4 dock (`dock.py`: a 200-point layer along the bottom,
taking clicks only on its pill). Floofs is installed from Arch's package and opened by Hyprland. A pretend mouse
(wlr virtual pointer) drags a floof with no window open, with the tiles, with the dock, and at 1.5x; a click beside
the floofs after a drag must reach the tile there; a floof must perch on a tile's top under the bar. Pictures,
Floofs' log and `hyprctl layers/clients/monitors` are kept as the run's "Floofs-hyprland-real".

## Known limit

Hyprland doesn't tell other programs where an app's own menus and tooltips are. A menu that opens right on top of a
floof can be drawn under it. Floofs keep to their own room, and Hyprland keeps an app's own menus out of the room
it keeps for layers (a menu near the bottom opens above the strip), so this is left to menus of X programs.
