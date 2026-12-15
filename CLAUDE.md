# Floofs: working notes

Floofs (package `app.thematic`, formerly Thematic) puts small hand-drawn animals on the status bar, app icons and home
screen of an Android phone. A Mac version lives in `desktop/` (in progress). The website is a separate repo,
andymarrow/floofs-world.

## Rules from the owner
- Research first. Before designing anything, look at references on Pinterest and Dribbble, then write down the
  principles taken and where they are used.
- Flat and professional: no gradients, no glows or coloured shadows, nothing floating, no confetti, no tilted stickers.
- Little text. Don't explain buttons; a good UI is obvious by itself. No technical words anywhere people see
  (adb, API, debug, sideload, dp, Hz...). The people who use Floofs are not technical.
- Original designs only: no lookalikes of existing franchises or characters. Never use the words "evolve", "Mega",
  "Dynamax", "Gigantamax", "digivolve", "fusion" or "superhero". Emoji only from Emoji 11 or older.
- Prices stay true: free download, $4.99 once unlocks everything, boxes are never sold.
- Keep the application id `app.thematic` and the preferences name "thematic".
- Never commit keys, passwords or personal email addresses. The release key is never in this repository.
- A bigger screen means different behaviour: on the Mac the animals have room to roam, so don't just copy the phone.

## Building
- Android: `./gradlew :app:compileDebugKotlin --offline -q`; one test class with
  `./gradlew :app:testDebugUnitTest --offline -q --tests app.thematic.X`. The full suite takes about 25 minutes.
- Release builds need the release key (see RELEASING.md).
- Database: `supabase/*.sql`, tests in `supabase/test/run.sh` against a local Postgres 16.

## Code map
- `character/` drawing of every animal and outfit, `engine/` movement, poses and activities, `world/` Pocketville,
  `battle/` battles (must match `supabase/battle.sql`), `system/` the overlay and phone events, `ui/` screens,
  `net/` Supabase, pass, notes, insights.
