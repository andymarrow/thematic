package app.thematic

import app.thematic.net.Insights
import app.thematic.net.Pass

/**
 * The app as every test starts it (see robolectric.properties): the same as the real one, with the
 * pass on, so tests about squads, sizes and outfits aren't about locks. PassTest switches it off.
 * The phone never checks in from a test: InsightsTest turns that on against its own stand-in server.
 */
class TestApp : ThematicApp() {
    override fun onCreate() {
        super.onCreate()
        Pass.use(true)
        Insights.quiet = true
    }
}
