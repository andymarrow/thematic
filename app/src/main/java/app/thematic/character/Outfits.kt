package app.thematic.character

import java.util.Calendar

/** Dress-up seasons. While one is on, the squad wears its clothes unless you picked something else. */
enum class Season(val label: String, val emoji: String, val blurb: String, val adj: String) {
    EVERYDAY("Everyday", "✨", "Wear any time", "fun"),
    CHRISTMAS("Christmas", "🎄", "Dec 1 – Jan 6", "festive"),
    HALLOWEEN("Halloween", "🎃", "Oct 1 – Nov 2", "spooky"),
    VALENTINE("Valentine's", "💘", "Feb 7 – Feb 15", "sweet"),
    // Ethiopian holidays
    GENNA("Genna", "🕯️", "Jan 7", "festive"),
    TIMKAT("Timkat", "💧", "Jan 18 – Jan 20", "joyful"),
    ENKUTATASH("Enkutatash", "🌼", "Sep 10 – Sep 13", "fresh"),
    MESKEL("Meskel", "🔥", "Sep 26 – Sep 28", "bright"),
    /** Clothes from around the world: any time. */
    WORLD("Around the world", "🌍", "Wear any time", "cultural"),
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
    private const val WHITE = 0xFFFFFFFF.toInt()
    private const val COTTON = 0xFFFBF8F1.toInt()
    private const val T_GREEN = 0xFF3F6E4D.toInt()
    private const val T_GOLD = 0xFFD1A43F.toInt()
    private const val T_RED = 0xFFA5372C.toInt()
    private const val T_PURPLE = 0xFF2C295D.toInt()
    private const val ADEY = 0xFFFEE503.toInt()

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
        Outfit("kit", "Football kit", "⚽", Season.EVERYDAY, null, 0, listOf(Worn(Wear.KIT, 0xFFE63946.toInt(), WHITE))),
        Outfit("hoops", "Basketball", "🏀", Season.EVERYDAY, Hat.HEADBAND, WHITE, listOf(Worn(Wear.TANK, 0xFFFF6B35.toInt(), NAVY))),
        Outfit("chef", "Little chef", "🍳", Season.EVERYDAY, Hat.CHEF, WHITE, listOf(Worn(Wear.SCARF, RED, RED))),
        Outfit("boss", "Big boss", "💼", Season.EVERYDAY, null, 0, listOf(Worn(Wear.SUIT, 0xFF33364A.toInt(), 0xFF14B8A6.toInt()))),
        Outfit("cool", "Too cool", "😎", Season.EVERYDAY, Hat.BEANIE, NIGHT, listOf(Worn(Wear.SHADES, 0xFF1E1A1A.toInt()), Worn(Wear.CHAIN, GOLD))),
        Outfit("astronaut", "Astronaut", "🚀", Season.EVERYDAY, Hat.SPACE, 0xFFF2F4F8.toInt(), listOf(Worn(Wear.EMBLEM_STAR, ORANGE, NAVY))),
        Outfit("builder", "Builder", "👷", Season.EVERYDAY, Hat.HARDHAT, 0xFFFFD23F.toInt()),
        // around the world: real clothes, worn with love (no flags, no costumes of costumes)
        Outfit("habesha", "Habesha kemis", "🌼", Season.WORLD, null, 0, listOf(Worn(Wear.KEMIS, COTTON, T_GREEN, T_GOLD), Worn(Wear.NETELA, WHITE, T_GREEN, T_GOLD))),
        Outfit("shamma", "Kuta & shamma", "🌼", Season.WORLD, null, 0, listOf(Worn(Wear.SHAMMA, WHITE, T_RED, T_GOLD))),
        Outfit("gabi", "Warm gabi", "🧣", Season.WORLD, null, 0, listOf(Worn(Wear.GABI, 0xFFEADAB7.toInt()))),
        Outfit("adey", "Adey Abeba", "🌼", Season.WORLD, Hat.FLOWER_CROWN, ADEY, listOf(Worn(Wear.KEMIS, COTTON, T_PURPLE, T_GOLD))),
        Outfit("yukata", "Yukata", "👘", Season.WORLD, null, 0, listOf(Worn(Wear.YUKATA, 0xFF3D4E8C.toInt(), RED, GOLD))),
        Outfit("hanbok", "Hanbok", "🎀", Season.WORLD, null, 0, listOf(Worn(Wear.HANBOK, 0xFFFFD86B.toInt(), PINK, RED))),
        Outfit("lehenga", "Lehenga", "✨", Season.WORLD, null, 0, listOf(Worn(Wear.LEHENGA, 0xFFC81D3A.toInt(), 0xFFF5A623.toInt(), GOLD))),
        Outfit("agbada", "Agbada & fila", "🧵", Season.WORLD, Hat.KUFI, 0xFF2F6FB0.toInt(), listOf(Worn(Wear.AGBADA, 0xFF2F6FB0.toInt(), GOLD, WHITE))),
        Outfit("gele", "Gele", "💛", Season.WORLD, Hat.GELE, ORANGE, listOf(Worn(Wear.SKIRT, ORANGE, GOLD))),
        Outfit("kilt", "Kilt", "🎶", Season.WORLD, null, 0, listOf(Worn(Wear.KILT, 0xFF2E6B4A.toInt(), 0xFFC81D3A.toInt(), 0xFFFFD23F.toInt()))),
        Outfit("fiesta", "Fiesta", "🌺", Season.WORLD, Hat.FLOWER_CROWN, 0xFFFF5C8A.toInt(), listOf(Worn(Wear.FIESTA, 0xFFFF5C8A.toInt(), 0xFFFFC93C.toInt(), 0xFF1FB5A6.toInt()))),
        // Ethiopian holidays
        Outfit("genna", "Genna whites", "🕯️", Season.GENNA, null, 0, listOf(Worn(Wear.KEMIS, COTTON, T_GOLD, T_RED), Worn(Wear.NETELA, WHITE, T_GOLD, T_RED))),
        Outfit("timkat", "Timkat best", "💧", Season.TIMKAT, null, 0, listOf(Worn(Wear.KEMIS, COTTON, 0xFF2F6FB0.toInt(), T_GOLD), Worn(Wear.NETELA, WHITE, 0xFF2F6FB0.toInt(), T_GOLD))),
        Outfit("enkutatash", "New Year flowers", "🌼", Season.ENKUTATASH, Hat.FLOWER_CROWN, ADEY, listOf(Worn(Wear.KEMIS, COTTON, T_GREEN, T_GOLD))),
        Outfit("meskel", "Meskel", "🔥", Season.MESKEL, Hat.FLOWER_CROWN, ADEY, listOf(Worn(Wear.SHAMMA, WHITE, T_RED, T_GOLD))),
    )

    fun byId(id: String?): Outfit? = all.firstOrNull { it.id == id }

    /** The season on a given day (null = no event on). */
    fun seasonOn(cal: Calendar = Calendar.getInstance()): Season? {
        val m = cal.get(Calendar.MONTH); val d = cal.get(Calendar.DAY_OF_MONTH)
        return when {
            m == Calendar.DECEMBER || (m == Calendar.JANUARY && d <= 6) -> Season.CHRISTMAS
            m == Calendar.JANUARY && d == 7 -> Season.GENNA
            m == Calendar.JANUARY && d in 18..20 -> Season.TIMKAT
            m == Calendar.SEPTEMBER && d in 10..13 -> Season.ENKUTATASH
            m == Calendar.SEPTEMBER && d in 26..28 -> Season.MESKEL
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
