package app.thematic.core

import android.content.Context
import android.content.SharedPreferences
import app.thematic.character.Member
import app.thematic.character.Packs
import app.thematic.character.Spot
import app.thematic.engine.Act
import app.thematic.engine.Engine
import app.thematic.engine.InApps
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** One character in the user's squad and the spot it lives in. */
data class SquadSlot(val memberId: String, val spot: Spot) {
    val member: Member? get() = Packs.member(memberId)
}

data class Settings(
    val packId: String? = null,
    val squad: List<SquadSlot> = emptyList(),
    val live: Boolean = false,
    val scale: Float = 1f,
    val inApps: InApps = InApps.HIDE,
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
) {
    fun engineConfig() = Engine.Config(
        scale = scale, inApps = inApps,
        disabled = disabled, favorites = favorites,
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
    /** A main tab to show (0 packs, 1 squad, 2 care). */
    val openTab = MutableStateFlow<Int?>(null)

    fun init(ctx: Context) {
        Care.init(ctx)
        if (::sp.isInitialized) return
        sp = ctx.applicationContext.getSharedPreferences("thematic", Context.MODE_PRIVATE)
        _settings.value = load()
        _stats.value = Stats(
            pets = sp.getInt("st.pets", 0), feeds = sp.getInt("st.feeds", 0),
            notifications = sp.getInt("st.notifs", 0), charges = sp.getInt("st.charges", 0),
            shakes = sp.getInt("st.shakes", 0), since = sp.getLong("st.since", System.currentTimeMillis()),
        )
        if (!sp.contains("st.since")) sp.edit().putLong("st.since", _stats.value.since).apply()
    }

    private fun load(): Settings = Settings(
        packId = sp.getString("pack", null),
        squad = sp.getString("squad", "")!!.split('|').mapNotNull { s ->
            val i = s.indexOf('@'); if (i <= 0) return@mapNotNull null
            val spot = runCatching { Spot.valueOf(s.substring(i + 1)) }.getOrNull() ?: return@mapNotNull null
            SquadSlot(s.substring(0, i), spot).takeIf { it.member != null }
        },
        live = sp.getBoolean("live", false),
        scale = sp.getFloat("scale2", 1f),
        inApps = runCatching { InApps.valueOf(sp.getString("inApps", null)!!) }.getOrDefault(InApps.HIDE),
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
    )

    fun update(f: (Settings) -> Settings) {
        val n = f(_settings.value)
        _settings.value = n
        sp.edit()
            .putString("pack", n.packId)
            .putString("squad", n.squad.joinToString("|") { "${it.memberId}@${it.spot.name}" })
            .putBoolean("live", n.live)
            .putFloat("scale2", n.scale)
            .putString("inApps", n.inApps.name)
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
            .apply()
    }

    fun wearPack(packId: String) {
        val pack = Packs.byId(packId) ?: return
        update { it.copy(packId = packId, squad = pack.members.map { m -> SquadSlot(m.id, m.spot) }, live = true) }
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
