package app.thematic.character

/**
 * The creatures you find in boxes. Every one is a real animal from the breed book; the rarer ones
 * have a gift (wings, a thunder cloud, a starry coat...) that still moves like an animal would.
 *
 * Ids are "wild.<name>" and never change: the server stores them.
 */
enum class Tier(val label: String, val color: Int, val rank: Int) {
    COMMON("Common", 0xFF9C8F82.toInt(), 0),
    RARE("Rare", 0xFF3F86D6.toInt(), 1),
    EPIC("Epic", 0xFF8A5BD6.toInt(), 2),
    SECRET("Secret", 0xFFD99A1E.toInt(), 3),
}

data class Wild(
    val id: String,
    val name: String,
    val tier: Tier,
    val breed: Breed,
    val spot: Spot,
    val personality: Personality,
    val bio: String,
)

object Wilds {
    private fun c(v: Long) = v.toInt()
    private val brownEye = c(0xFF3A261C)

    private fun w(name: String, tier: Tier, breed: Breed, spot: Spot, p: Personality, bio: String) =
        Wild("wild." + name.lowercase(), name, tier, breed, spot, p, bio)

    val all: List<Wild> = listOf(
        // ---------------------------------------------------------------- common
        w("Toffee", Tier.COMMON, BreedBook.gingerTabby.copy(
            name = "Cream tabby", base = c(0xFFF0CFA0), light = c(0xFFFFF6EA), dark = c(0xFFD49A5E), seed = 201,
        ), Spot.BATTERY, Personality.SLEEPY, "Warm, soft, and always somehow on your charger."),
        w("Smudge", Tier.COMMON, BreedBook.british.copy(
            name = "Smoke kitten", base = c(0xFF8E8C94), light = c(0xFFB3B1B8), dark = c(0xFF6B6971), iris = c(0xFFE7B54A), seed = 202,
        ), Spot.CLOCK, Personality.CURIOUS, "Leaves a little grey cloud of fluff everywhere it sits."),
        w("Pretzel", Tier.COMMON, BreedBook.dachshund.copy(
            name = "Chocolate dachshund", base = c(0xFF6E4330), light = c(0xFFB47A55), dark = c(0xFF4A2B1E), seed = 203,
        ), Spot.APPS, Personality.PLAYFUL, "Long enough to sit on two apps at once."),
        w("Inky", Tier.COMMON, BreedBook.pug.copy(
            name = "Black pug", base = c(0xFF2E2B30), light = c(0xFF46424A), dark = c(0xFF1E1C20), seed = 204,
        ), Spot.NOTIFICATIONS, Personality.GRUMPY, "Snorts at every notification. Reads them all anyway."),
        w("Hazel", Tier.COMMON, BreedBook.lopBunny.copy(
            name = "Chestnut lop", base = c(0xFFA0714D), light = c(0xFFE8D2BC), dark = c(0xFF7A5136), seed = 205,
        ), Spot.APPS, Personality.SHY, "Hides behind your apps, ears first."),
        w("Domino", Tier.COMMON, BreedBook.lopBunny.copy(
            name = "Dutch lop", fur = Fur.BICOLOR, base = c(0xFF2F2B2E), light = c(0xFFFAF8F5), dark = c(0xFF1F1C1F), seed = 206,
        ), Spot.SIGNAL, Personality.ENERGETIC, "Black and white and hopping all over."),
        w("Button", Tier.COMMON, BreedBook.hamster.copy(
            name = "White hamster", base = c(0xFFF6F1EA), light = c(0xFFFFFFFF), dark = c(0xFFE2D8CC), seed = 207,
        ), Spot.BATTERY, Personality.SWEET, "Stores snacks in its cheeks for later. Later never comes."),
        w("Otis", Tier.COMMON, BreedBook.otter.copy(name = "River otter", seed = 208),
            Spot.CAMERA, Personality.CURIOUS, "Floats on its back and stares at the camera."),
        w("Acorn", Tier.COMMON, BreedBook.capybara.copy(
            name = "Young capybara", base = c(0xFF9A6B45), light = c(0xFFBE916A), seed = 209,
        ), Spot.CLOCK, Personality.SLEEPY, "Nothing bothers it. Not even Mondays."),
        w("Clem", Tier.COMMON, BreedBook.corgi.copy(
            name = "Tricolour corgi", fur = Fur.TRICOLOR, base = c(0xFFD48A4A), light = c(0xFFFFFAF2), dark = c(0xFF2E2A2E), third = c(0xFFD48A4A), seed = 210,
        ), Spot.NOTIFICATIONS, Personality.ENERGETIC, "Short legs, big plans."),

        // ---------------------------------------------------------------- rare
        w("Glimmer", Tier.RARE, BreedBook.hamster.copy(
            name = "Honey hamster", base = c(0xFFEFC07E), gift = Gift.GLOW, seed = 211,
        ), Spot.BATTERY, Personality.SWEET, "Its cheeks light up at night, like a tiny lamp."),
        w("Wisp", Tier.RARE, BreedBook.pomeranian.copy(
            name = "Cream pom", base = c(0xFFF6E3C4), light = c(0xFFFFF8EE), dark = c(0xFFE4C9A0), gift = Gift.GLOW, seed = 212,
        ), Spot.CLOCK, Personality.SHY, "Glows softly when the room goes dark."),
        w("Splash", Tier.RARE, BreedBook.otter.copy(name = "Bubble otter", gift = Gift.BUBBLES, seed = 213),
            Spot.NOTIFICATIONS, Personality.PLAYFUL, "Blows bubbles at your notifications until they pop."),
        w("Posy", Tier.RARE, BreedBook.lopBunny.copy(
            name = "Flower lop", base = c(0xFFF2E6DA), light = c(0xFFFFFFFF), dark = c(0xFFDCC8B6), gift = Gift.BLOOM, seed = 214,
        ), Spot.APPS, Personality.SWEET, "Flowers come up wherever it hops."),
        w("Icicle", Tier.RARE, BreedBook.persian.copy(
            name = "Frost persian", base = c(0xFFF3F7FB), light = c(0xFFFFFFFF), dark = c(0xFFD3E2EE), iris = c(0xFF6FB6E8),
            gift = Gift.FROST, seed = 215,
        ), Spot.SIGNAL, Personality.GRUMPY, "Its breath makes snowflakes. It does not find this magical."),
        w("Cinder", Tier.RARE, BreedBook.redPanda.copy(
            name = "Ember panda", base = c(0xFFD6632E), third = c(0xFFF2A85A), gift = Gift.SPARKS, seed = 216,
        ), Spot.BATTERY, Personality.ENERGETIC, "The rings on its tail glow like embers when it runs."),
        w("Gale", Tier.RARE, BreedBook.shiba.copy(name = "Wind shiba", gift = Gift.BREEZE, seed = 217),
            Spot.SIGNAL, Personality.PLAYFUL, "Brings a breeze wherever it goes. Leaves included."),
        w("Drizzle", Tier.RARE, BreedBook.capybara.copy(
            name = "Rain capybara", yuzu = false, gift = Gift.RAIN, seed = 218,
        ), Spot.CLOCK, Personality.SLEEPY, "Takes its own little rain cloud everywhere. Loves it."),

        // ---------------------------------------------------------------- epic
        w("Skye", Tier.EPIC, BreedBook.gingerTabby.copy(
            name = "Winged cat", fur = Fur.SOLID, base = c(0xFFF8F6F3), light = c(0xFFFFFFFF), dark = c(0xFFE4DDD6),
            iris = c(0xFF6FB3E8), gift = Gift.FLY, wing = c(0xFFFFFFFF), wingTip = c(0xFFC4DFF2), seed = 219,
        ), Spot.ROAM, Personality.CURIOUS, "Flies from app to app. Lands like a feather."),
        w("Halo", Tier.EPIC, BreedBook.golden.copy(
            name = "Winged pup", chonk = 0.7f, head = 1.04f, gift = Gift.FLY, wing = c(0xFFFFF9EE), wingTip = c(0xFFF1DCB0), seed = 220,
        ), Spot.NOTIFICATIONS, Personality.SWEET, "Flies your messages straight to you."),
        w("Nyx", Tier.EPIC, BreedBook.blackCat.copy(
            name = "Starry cat", starry = true, iris = c(0xFFF2C744), gift = Gift.BLINK, seed = 221,
        ), Spot.CAMERA, Personality.SHY, "Blinks out in a puff of stars and turns up somewhere else."),
        w("Squall", Tier.EPIC, BreedBook.corgi.copy(
            name = "Storm corgi", gift = Gift.THUNDER, seed = 222,
        ), Spot.SIGNAL, Personality.ENERGETIC, "Its little cloud rumbles when it gets excited."),

        // ---------------------------------------------------------------- secret
        w("Nimbus", Tier.SECRET, BreedBook.samoyed.copy(
            name = "Thunder samoyed", base = c(0xFFDCE0E7), light = c(0xFFF6F7FA), dark = c(0xFFB4BCC8), iris = c(0xFF4E73A8),
            gift = Gift.THUNDER, seed = 223,
        ), Spot.SIGNAL, Personality.CURIOUS, "Calls a storm cloud with one paw. Then wants a treat."),
        w("Marigold", Tier.SECRET, BreedBook.maineCoon.copy(
            name = "Sun-winged coon", fur = Fur.SOLID, base = c(0xFFE6A852), light = c(0xFFFBE8C8), dark = c(0xFFBD7C2E),
            iris = c(0xFF6E9E58), gift = Gift.FLY, wing = c(0xFFFFF6E2), wingTip = c(0xFFEFC468), seed = 224,
        ), Spot.ROAM, Personality.PLAYFUL, "Wings like late sunshine. Glides more than it flies."),
    )

    private val byId = all.associateBy { it.id }
    fun wild(id: String): Wild? = byId[id]
    fun isWild(id: String) = id.startsWith("wild.")

    /** Which form and coat this phone's copy has (from the collection); null = not owned here. */
    @Volatile var variant: (String) -> Pair<Int, Boolean>? = { null }

    private val cache = HashMap<String, Member>()

    /** The creature as a [Member], grown and coloured like the copy you own. */
    fun member(id: String): Member? {
        val wd = byId[id] ?: return null
        val (form, gold) = variant(id) ?: (0 to false)
        val key = "$id|$form|$gold"
        synchronized(cache) {
            cache[key]?.let { return it }
            val m = build(wd, form, gold)
            cache[key] = m
            return m
        }
    }

    /** The same creature at any form and coat, for previews (the card, the reveal). */
    fun preview(id: String, form: Int, gold: Boolean): Member? {
        val wd = byId[id] ?: return null
        val key = "$id|$form|$gold"
        synchronized(cache) { return cache.getOrPut(key) { build(wd, form, gold) } }
    }

    private fun build(wd: Wild, form: Int, gold: Boolean): Member {
        var b = wd.breed
        if (gold) b = b.copy(
            base = c(0xFFE7B84C), light = c(0xFFFFF0C8), dark = c(0xFFC08A2C), third = c(0xFFE7B84C),
            wing = if (b.winged) c(0xFFFFF4D2) else 0, wingTip = if (b.winged) c(0xFFE7B84C) else 0,
        )
        // a little one: bigger head and eyes, softer and rounder; a mighty one: fuller coat
        b = when (form) {
            0 -> b.copy(head = b.head * 1.16f, eyeSize = b.eyeSize * 1.14f, chonk = b.chonk * 0.8f, legs = b.legs * 0.9f, earSize = b.earSize * 0.92f, fluff = (b.fluff + 0.1f).coerceAtMost(1f))
            2 -> b.copy(fluff = (b.fluff + 0.12f).coerceAtMost(1f))
            else -> b
        }
        val look = Look(
            species = when (b.kind) {
                Kind.CAT -> Species.CAT; Kind.DOG -> Species.DOG; Kind.CAPYBARA -> Species.CAPYBARA
                Kind.RED_PANDA -> Species.RED_PANDA; Kind.HAMSTER -> Species.HAMSTER; Kind.OTTER -> Species.OTTER
                Kind.BUNNY -> Species.BUNNY
            },
            body = b.base, accent = b.light, mark = b.dark, style = ArtStyle.STICKER, breed = b,
            outline = 0xFF3B2A26.toInt(), eye = 0xFF221C26.toInt(), faceInk = 0xFF221C26.toInt(),
            form = form,
        )
        return Member(wd.id, wd.name, look, wd.spot, wd.personality, wd.bio)
    }

    fun forms(t: Tier) = if (t == Tier.COMMON) 2 else 3
    fun formName(form: Int) = when (form) { 0 -> "Little"; 2 -> "Mighty"; else -> "Grown" }
}
