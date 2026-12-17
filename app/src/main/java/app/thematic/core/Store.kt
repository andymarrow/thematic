package app.thematic.core

import android.content.Context
import android.content.SharedPreferences
import app.thematic.character.Member
import app.thematic.character.Outfits
import app.thematic.character.Packs
import app.thematic.character.Spot
import app.thematic.engine.Act
import app.thematic.engine.AtHome
import app.thematic.engine.Engine
import app.thematic.engine.InApps
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** One character in the user's squad and the spot it lives in. */
data class SquadSlot(val memberId: String, val spot: Spot, val app: String? = null, val size: Float = 1f) {
    val member: Member? get() = Packs.member(memberId)
}

data class Settings(
    val packId: String? = null,
    val squad: List<SquadSlot> = emptyList(),
    val live: Boolean = false,
    val scale: Float = 1f,
    val inApps: InApps = InApps.HIDE,
    val atHome: AtHome = AtHome.SPOTS,
    val hideInShade: Boolean = true,
    val onAppIcons: Boolean = true,
    val reactNotifications: Boolean = true,
    val shakeToScatter: Boolean = true,
    val tiltPhysics: Boolean = true,
    val nightMode: Boolean = true,
    val batterySaver: Boolean = false,
    val hideInFullscreen: Boolean = true,
    val hideOnLockScreen: Boolean = false,
    val doomscrollNudge: Boolean = true,
    val disabled: Set<Act> = emptySet(),
    val favorites: List<String> = Engine.DEFAULT_FAVORITES,
    val calStatusX: Float = 0f,   // dp nudges for the status bar anchors
    val calStatusY: Float = 0f,
    val calIconY: Float = 0f,     // dp nudge for app icon tops
    val onboarded: Boolean = false,
    val deviceScanned: Boolean = false,
    val theme: String = "sweet",
    val themePicked: Boolean = false,
    /** memberId -> outfit id (or Outfits.NONE for "plain, even during events"). */
    val outfits: Map<String, String> = emptyMap(),
    /** During Christmas, Halloween… everyone without a pick wears something seasonal. */
    val seasonal: Boolean = true,
    /** Accessibility was on at least once: if it's off now, the phone switched it off (show how to fix). */
    val a11yWanted: Boolean = false,
    /** Keep Thematic out of Recents so swiping it away can't switch Accessibility off. null = automatic. */
    val hideFromRecents: Boolean? = null,
    /** Things chosen before there was a pass ("pack:midnight", "outfit:royal", "look:street"): theirs to keep. */
    val kept: Set<String> = emptySet(),
) {
    fun engineConfig() = Engine.Config(
        scale = scale, inApps = inApps, atHome = atHome,
        disabled = disabled, favorites = favorites,
        homeApps = squad.mapNotNull { sl -> sl.app?.takeIf { sl.spot == Spot.APPS }?.let { sl.memberId to it } }.toMap(),
    )
}

data class Stats(
    val pets: Int = 0,
    val feeds: Int = 0,
    val notifications: Int = 0,
    val charges: Int = 0,
    val shakes: Int = 0,
    val since: Long = System.currentTimeMillis(),
)

/** Tiny persisted store shared by the app UI and the overlay service (same process). */
object Store {
    private lateinit var sp: SharedPreferences
    private val _settings = MutableStateFlow(Settings())
    val settings: StateFlow<Settings> = _settings.asStateFlow()
    private val _stats = MutableStateFlow(Stats())
    val stats: StateFlow<Stats> = _stats.asStateFlow()

    /** Live service status for the UI. */
    val serviceRunning = MutableStateFlow(false)
    /** The Thematic app itself is on screen (from the activity lifecycle). */
    val appInFront = MutableStateFlow(false)
    val overlayMode = MutableStateFlow<String?>(null) // "accessibility" | "overlay" | null
    /** A screen to open next (from the home-screen widget), e.g. "care/mochi". */
    val openRoute = MutableStateFlow<String?>(null)
    /** A main tab to show, by name: "packs", "squad", "collect", "world", "care" or "settings". */
    val openTab = MutableStateFlow<String?>(null)

    fun init(ctx: Context) {
        Care.init(ctx)
        if (::sp.isInitialized) return
        sp = ctx.applicationContext.getSharedPreferences("thematic", Context.MODE_PRIVATE)
        _settings.value = load()
        // the first run of a version with a pass: whatever is on now stays open for good
        if (!sp.contains("kept")) update { it.copy(kept = app.thematic.net.Pass.keepsOf(it)) }
        // the wardrobe: every engine in this process dresses its characters through here
        Engine.dress = { m -> Outfits.dress(m.look, outfitOf(m)) }
        // the Mall's clothes on top, and the moves they've learned (the Mac keeps its own, as before)
        app.thematic.mall.Closet.load(if (app.thematic.ui.IS_DESKTOP) ctx.applicationContext.getSharedPreferences("floofs_mac", Context.MODE_PRIVATE) else sp)
        Engine.dressVersion++
        _stats.value = Stats(
            pets = sp.getInt("st.pets", 0), feeds = sp.getInt("st.feeds", 0),
            notifications = sp.getInt("st.notifs", 0), charges = sp.getInt("st.charges", 0),
            shakes = sp.getInt("st.shakes", 0), since = sp.getLong("st.since", System.currentTimeMillis()),
        )
        if (!sp.contains("st.since")) sp.edit().putLong("st.since", _stats.value.since).apply()
    }

    private fun load(): Settings = Settings(
        packId = sp.getString("pack", null),
        squad = sp.getString("squad", "")!!.split('|').mapNotNull { slotOf(it)?.takeIf { s -> s.member != null } },
        live = sp.getBoolean("live", false),
        scale = sp.getFloat("scale2", 1f),
        inApps = runCatching { InApps.valueOf(sp.getString("inApps", null)!!) }.getOrDefault(InApps.HIDE),
        atHome = runCatching { AtHome.valueOf(sp.getString("atHome", null)!!) }.getOrDefault(AtHome.SPOTS),
        hideInShade = sp.getBoolean("hideShade", true),
        onAppIcons = sp.getBoolean("onAppIcons", true),
        reactNotifications = sp.getBoolean("reactNotifs", true),
        shakeToScatter = sp.getBoolean("shake", true),
        tiltPhysics = sp.getBoolean("tilt", true),
        nightMode = sp.getBoolean("night", true),
        batterySaver = sp.getBoolean("saver", false),
        hideInFullscreen = sp.getBoolean("hideFull", true),
        hideOnLockScreen = sp.getBoolean("hideLock", false),
        doomscrollNudge = sp.getBoolean("doom", true),
        disabled = sp.getStringSet("disabled", emptySet())!!.mapNotNull { runCatching { Act.valueOf(it) }.getOrNull() }.toSet(),
        favorites = sp.getString("favorites", null)?.split(',')?.filter { it.isNotBlank() } ?: Engine.DEFAULT_FAVORITES,
        calStatusX = sp.getFloat("calSX", 0f),
        calStatusY = sp.getFloat("calSY", 0f),
        calIconY = sp.getFloat("calIY", 0f),
        onboarded = sp.getBoolean("onboarded", false),
        deviceScanned = sp.getBoolean("scanned", false),
        theme = sp.getString("theme", "sweet") ?: "sweet",
        themePicked = sp.getBoolean("themePicked", false),
        outfits = sp.getString("outfits", "")!!.split('|').mapNotNull { e ->
            val i = e.indexOf('='); if (i <= 0) null else e.substring(0, i) to e.substring(i + 1)
        }.toMap(),
        seasonal = sp.getBoolean("seasonal", true),
        a11yWanted = sp.getBoolean("a11yWanted", false),
        hideFromRecents = if (sp.contains("hideRecents")) sp.getBoolean("hideRecents", true) else null,
        kept = sp.getStringSet("kept", emptySet())!!.toSet(),
    )

    fun update(f: (Settings) -> Settings) {
        val was = _settings.value
        val n = f(was)
        _settings.value = n
        if (n.outfits != was.outfits || n.seasonal != was.seasonal) Engine.dressVersion++
        sp.edit()
            .putString("pack", n.packId)
            .putString("squad", n.squad.joinToString("|") { slotText(it) })
            .putBoolean("live", n.live)
            .putFloat("scale2", n.scale)
            .putString("inApps", n.inApps.name)
            .putString("atHome", n.atHome.name)
            .putBoolean("hideShade", n.hideInShade)
            .putBoolean("onAppIcons", n.onAppIcons)
            .putBoolean("reactNotifs", n.reactNotifications)
            .putBoolean("shake", n.shakeToScatter)
            .putBoolean("tilt", n.tiltPhysics)
            .putBoolean("night", n.nightMode)
            .putBoolean("saver", n.batterySaver)
            .putBoolean("hideFull", n.hideInFullscreen)
            .putBoolean("hideLock", n.hideOnLockScreen)
            .putBoolean("doom", n.doomscrollNudge)
            .putStringSet("disabled", n.disabled.map { it.name }.toSet())
            .putString("favorites", n.favorites.joinToString(","))
            .putFloat("calSX", n.calStatusX)
            .putFloat("calSY", n.calStatusY)
            .putFloat("calIY", n.calIconY)
            .putBoolean("onboarded", n.onboarded)
            .putBoolean("scanned", n.deviceScanned)
            .putString("theme", n.theme)
            .putBoolean("themePicked", n.themePicked)
            .putString("outfits", n.outfits.entries.joinToString("|") { "${it.key}=${it.value}" })
            .putBoolean("seasonal", n.seasonal)
            .putBoolean("a11yWanted", n.a11yWanted)
            .putStringSet("kept", n.kept)
            .apply { if (n.hideFromRecents == null) remove("hideRecents") else putBoolean("hideRecents", n.hideFromRecents) }
            .apply()
    }

    /** What this character is wearing right now (their pick, or the season's). */
    fun outfitOf(m: app.thematic.character.Member, s: Settings = _settings.value): app.thematic.character.Outfit? =
        Outfits.pick(m, s.outfits, if (s.seasonal) Outfits.seasonOn() else null)

    fun setOutfit(memberId: String, outfitId: String?) = update { s ->
        s.copy(outfits = if (outfitId == null) s.outfits - memberId else s.outfits + (memberId to outfitId))
    }

    /** Reads [slotText] back: "member@SPOT", "member@SPOT@app.package" or "member@SPOT@app.package@size" (the app may be empty). */
    internal fun slotOf(text: String): SquadSlot? {
        val parts = text.split('@'); if (parts.size < 2 || parts[0].isEmpty()) return null
        val spot = runCatching { Spot.valueOf(parts[1]) }.getOrNull() ?: return null
        val size = parts.getOrNull(3)?.toFloatOrNull()?.takeIf { it.isFinite() }?.coerceIn(Engine.MIN_GROW, Engine.MAX_GROW) ?: 1f
        return SquadSlot(parts[0], spot, parts.getOrNull(2)?.takeIf { it.isNotBlank() }, size)
    }

    /** How a squad slot is written down: the old short forms stay as they were, the size is only added when it isn't the usual. */
    internal fun slotText(s: SquadSlot): String = "${s.memberId}@${s.spot.name}" + when {
        s.size != 1f -> "@${s.app ?: ""}@${s.size}"
        s.app != null -> "@${s.app}"
        else -> ""
    }

    /** The most characters that can be out at once (with the pass; see [app.thematic.net.Pass.friendsMax]). */
    const val SQUAD_MAX = 8

    /** Wear a pack: everyone in it, or only the ones picked. */
    fun wearPack(packId: String, only: Set<String>? = null) {
        val pack = Packs.byId(packId) ?: return
        val who = pack.members.filter { only == null || it.id in only }.ifEmpty { pack.members }
        update { it.copy(packId = packId, squad = who.map { m -> SquadSlot(m.id, m.spot) }, live = true) }
    }

    /** Bring these along as well, next to whoever is out already (as many as there is room for). */
    fun addToSquad(ids: List<String>) = update { s ->
        val more = ids.filter { id -> s.squad.none { it.memberId == id } }.mapNotNull { Packs.member(it) }.take((app.thematic.net.Pass.friendsMax - s.squad.size).coerceAtLeast(0))
        s.copy(squad = s.squad + more.map { SquadSlot(it.id, it.spot) }, live = true)
    }

    fun setSize(memberId: String, size: Float) = update { s ->
        s.copy(squad = s.squad.map { if (it.memberId == memberId) it.copy(size = size.coerceIn(Engine.MIN_GROW, Engine.MAX_GROW)) else it })
    }

    fun bump(f: (Stats) -> Stats) {
        val n = f(_stats.value)
        _stats.value = n
        sp.edit().putInt("st.pets", n.pets).putInt("st.feeds", n.feeds).putInt("st.notifs", n.notifications)
            .putInt("st.charges", n.charges).putInt("st.shakes", n.shakes).apply()
    }

    // needs persist per member so moods survive restarts
    fun needs(memberId: String): FloatArray {
        if (!::sp.isInitialized) return floatArrayOf(85f, 85f, 75f)
        return floatArrayOf(sp.getFloat("n.$memberId.h", 85f), sp.getFloat("n.$memberId.e", 85f), sp.getFloat("n.$memberId.j", 75f))
    }

    fun saveNeeds(memberId: String, hunger: Float, energy: Float, joy: Float) {
        if (!::sp.isInitialized) return
        sp.edit().putFloat("n.$memberId.h", hunger).putFloat("n.$memberId.e", energy).putFloat("n.$memberId.j", joy).apply()
    }
}
