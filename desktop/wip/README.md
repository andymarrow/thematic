# Work in progress: niri

`niri.patch` puts the floofs on niri's own layer (as on Hyprland) instead of X windows, which niri's
X bridge traps inside one window and can crash. Apply it with `git apply desktop/wip/niri.patch`
on top of 2633b30 or later.

Where it stands (19 December 2026):
- Reviewed twice. All of the first review's findings are fixed. The second review's findings are
  fixed in this patch, but not reviewed again yet:
  - the Floofs window is a seat only when nothing but the desktop is above it, or while it's in use;
  - a seat that only got narrower doesn't move its floofs (shared with Mac and Windows);
  - the window is placed once, as soon as niri floats it;
  - small things.
- Passes: HyprProbeTest, HyprNotchTest, NoFramesTest, NiriTest, ShelfTrimTest, RoamTest, PlayTest,
  DeskSceneTest, WinSceneTest, WinReviewTest. Two runs on real niri (26.04 and main) were clean.
- Not run yet: the whole desktop test suite, the Android tests, ci-niri.sh, ci-hyprland.sh, and a
  check by hand on Hyprland.
- docs/linux/hyprland.md still says floofs sit on the Floofs window even over tiles; that is no
  longer true with this patch.
- Then: a third review, linuxVersion 1.2.0 / linuxCode 3, and a new Linux download.
