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
- **The bar**: found from the room Hyprland keeps for it (or its layer). A bar along the bottom is the floor, as on a
  Windows taskbar. A bar along the top is something to hang from (the battery, Wi-Fi and clock floofs under where
  those usually are: Waybar's own settings say which side each one is on), but only while nothing is right under it:
  on Hyprland the windows are tiles pressed under the bar, and a floof hanging there would cover their tabs and
  buttons. With windows there, the floofs live along the bottom; on an empty workspace they climb up and hang.
- **Windows**: the ones on the workspace you're looking at. Floofs ride floating windows and windows with free
  room above them, never the top edge of a tile pressed right under another tile (they'd cover its last lines).
- **The floor**: the bottom bar if there is one, otherwise the screen's bottom edge.
- **Stepping aside**: under a notification, a launcher or anything else that opens over the screen as a layer, the
  part of a floof there isn't drawn or clicked.
- **Full screen**: floofs hide while a window fills the screen.
- **Not on screen** (locked, the screen asleep): nothing is painted; the desktop says when it shows a picture, and
  stops saying it then.
- **Hyprland slow to answer**: the windows stay where they were; the cursor is asked for on a thread of its own.
- **The connection to the desktop ends**: the layer opens again (and if it can't, the floofs go back to windows).
- **The Floofs window** floats in the middle of the screen at its usual size.

## Known limit

Hyprland doesn't tell other programs where an app's own menus and tooltips are. A menu that opens right on top of a
floof can be drawn under it. Floofs keep to the bar, the floor and floating windows, where menus open less.
