package app.thematic.character

import java.util.Calendar

/** Dress-up seasons. While one is on, the squad wears its clothes unless you picked something else. */
enum class Season(val label: String, val emoji: String, val blurb: String, val adj: String) {
    EVERYDAY("Everyday", "✨", "Wear any time", "fun"),
    CHRISTMAS("Christmas", "🎄", "Dec 1 – Jan 6", "festive"),
    HALLOWEEN("Halloween", "🎃", "Oct 1 – Nov 2", "spooky"),
    VALENTINE("Valentine's", "💘", "Feb 7 – Feb 15", "sweet"),
}

/** A set of clothes: an optional hat plus pieces worn on the body. */
data class Outfit(
    val id: String,
    val name: String,
    val emoji: String,
    val season: Season,
    val hat: Hat? = null,
    val hatColor: Int = 0,
    val wear: List<Worn> = emptyList(),
)

object Outfits {
    private const val RED = 0xFFD7263D.toInt()
    private const val DEEP_RED = 0xFF940004.toInt()
    private const val PINE = 0xFF0E6B3C.toInt()
    private const val CREAM = 0xFFF3E9DC.toInt()
    private const val GOLD = 0xFFFFC93C.toInt()
    private const val BROWN = 0xFF8A5A3B.toInt()
    private const val PURPLE = 0xFF6B4FA0.toInt()
    private const val ORANGE = 0xFFFF8A1F.toInt()
    private const val NIGHT = 0xFF2A2433.toInt()
    private const val SKY = 0xFF7FB8FF.toInt()
    private const val NAVY = 0xFF27315C.toInt()
    private const val PINK = 0xFFFF7AA8.toInt()

    /** "none" means: plain, no clothes (even during an event). */
    const val NONE = "none"

    val all: List<Outfit> = listOf(
        // Christmas
        Outfit("santa", "Santa hat", "🎅", Season.CHRISTMAS, Hat.SANTA, RED),
        Outfit("reindeer", "Reindeer", "🦌", Season.CHRISTMAS, Hat.ANTLERS, BROWN, listOf(Worn(Wear.BELL, RED, GOLD))),
        Outfit("elf", "Little elf", "🧝", Season.CHRISTMAS, Hat.ELF, PINE, listOf(Worn(Wear.SCARF, RED, CREAM))),
        Outfit("sweater", "Holiday sweater", "🧶", Season.CHRISTMAS, null, 0, listOf(Worn(Wear.SWEATER, DEEP_RED, CREAM))),
        Outfit("snowday", "Snow day", "❄️", Season.CHRISTMAS, Hat.EARMUFFS, SKY, listOf(Worn(Wear.SCARF, PINE, CREAM))),
        // Halloween
        Outfit("witch", "Little witch", "🧙", Season.HALLOWEEN, Hat.WITCH, PURPLE, listOf(Worn(Wear.CLOAK, NIGHT, GOLD))),
        Outfit("vampire", "Vampire", "🧛", Season.HALLOWEEN, null, 0, listOf(Worn(Wear.VAMPIRE, NIGHT, DEEP_RED), Worn(Wear.CAPE, NIGHT, DEEP_RED))),
        Outfit("pumpkin", "Pumpkin head", "🎃", Season.HALLOWEEN, Hat.PUMPKIN, ORANGE),
        Outfit("sheet", "Bedsheet ghost", "👻", Season.HALLOWEEN, null, 0, listOf(Worn(Wear.SHEET, 0xFFF8F6FF.toInt()))),
        // Valentine's
        Outfit("cupid", "Sweetheart", "💘", Season.VALENTINE, Hat.ROSES, PINK, listOf(Worn(Wear.BOWTIE, PINK))),
        // any time
        Outfit("hero", "Hero cape", "🦸", Season.EVERYDAY, null, 0, listOf(Worn(Wear.CAPE, RED, GOLD), Worn(Wear.MASK, NAVY))),
        Outfit("royal", "Royal", "👑", Season.EVERYDAY, Hat.CROWN, GOLD, listOf(Worn(Wear.CAPE, PURPLE, GOLD), Worn(Wear.SASH, SKY))),
        Outfit("party", "Party animal", "🥳", Season.EVERYDAY, Hat.PARTY, PINK, listOf(Worn(Wear.BOWTIE, SKY))),
        Outfit("barista", "Barista", "☕", Season.EVERYDAY, Hat.BEANIE, BROWN, listOf(Worn(Wear.APRON, 0xFF3E6B5A.toInt(), CREAM))),
        Outfit("knight", "Brave knight", "🛡️", Season.EVERYDAY, Hat.HELMET, 0xFFC9D1DB.toInt(), listOf(Worn(Wear.CLOAK, 0xFF4A6061.toInt(), 0xFF4A6061.toInt()), Worn(Wear.SWORD, 0xFFDDE3EA.toInt(), GOLD))),
    )

    fun byId(id: String?): Outfit? = all.firstOrNull { it.id == id }

    /** The season on a given day (null = no event on). */
    fun seasonOn(cal: Calendar = Calendar.getInstance()): Season? {
        val m = cal.get(Calendar.MONTH); val d = cal.get(Calendar.DAY_OF_MONTH)
        return when {
            m == Calendar.DECEMBER || (m == Calendar.JANUARY && d <= 6) -> Season.CHRISTMAS
            m == Calendar.OCTOBER || (m == Calendar.NOVEMBER && d <= 2) -> Season.HALLOWEEN
            m == Calendar.FEBRUARY && d in 7..15 -> Season.VALENTINE
            else -> null
        }
    }

    fun of(season: Season) = all.filter { it.season == season }

    /**
     * What a character wears: their own pick if they have one, else (during an event, with seasonal
     * dress-up on) one of the season's outfits, the same one everywhere for the same character.
     */
    fun pick(member: Member, picks: Map<String, String>, season: Season?): Outfit? {
        picks[member.id]?.let { return if (it == NONE) null else byId(it) }
        if (season == null) return null
        val opts = of(season)
        if (opts.isEmpty()) return null
        return opts[Math.floorMod(member.id.hashCode(), opts.size)]
    }

    /** A look with the outfit put on. The character's own hat makes way for the outfit's. */
    fun dress(look: Look, outfit: Outfit?): Look {
        if (outfit == null) return look
        // costumes that cover the head don't stack on built-in headwear (a knight keeps their helmet)
        val keepsOwn = look.hat == Hat.HELMET || look.hat == Hat.WITCH
        val hat = if (outfit.hat != null && !keepsOwn) outfit.hat else look.hat
        val hatColor = if (outfit.hat != null && !keepsOwn) outfit.hatColor else look.hatColor
        // one of each piece: the outfit's replaces the character's own
        val mine = look.wear.filter { w -> outfit.wear.none { it.wear == w.wear } }
        return look.copy(hat = hat, hatColor = hatColor, wear = mine + outfit.wear)
    }

    /** Caped characters fly home instead of climbing. */
    fun hasCape(look: Look): Boolean = look.wears(Wear.CAPE)
}
