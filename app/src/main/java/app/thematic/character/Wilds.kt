package app.thematic.character

/**
 * The creatures you find in boxes. Every one is a real animal from the breed book.
 *  - Common: an ordinary animal. In a battle it does what that animal does (a pounce, a thump...).
 *  - Rare: one gift from nature: rain, frost, flowers, fireflies...
 *  - Epic: a power out of the films: flying, vanishing, going giant, stretching...
 *  - Secret: the grandest powers, and a coat you won't see on anything else.
 *
 * Ids are "wild.<name>" and never change: the server stores them. The server keeps its own copy of
 * each creature's tier, element and battle numbers (supabase/collect.sql); WildsSqlTest checks the two agree.
 */
enum class Tier(val label: String, val color: Int, val rank: Int) {
    COMMON("Common", 0xFF9C8F82.toInt(), 0),
    RARE("Rare", 0xFF3F86D6.toInt(), 1),
    EPIC("Epic", 0xFF8A5BD6.toInt(), 2),
    SECRET("Secret", 0xFFD99A1E.toInt(), 3),
}

/**
 * Seven elements. Six go round in a ring, each one beating the next: water puts out embers, warmth melts
 * frost, frost nips flowers, hedges break the wind, wind blows storms away, sparks crackle through water.
 * Star sits outside the ring: never ahead, never behind.
 */
enum class Element(val label: String, val emoji: String, val color: Int) {
    SPLASH("Splash", "💧", 0xFF3FA2CF.toInt()),
    EMBER("Ember", "🔥", 0xFFEC8A45.toInt()),
    FROST("Frost", "❄️", 0xFF79B4EA.toInt()),
    BLOOM("Bloom", "🌸", 0xFF5FB46C.toInt()),
    BREEZE("Breeze", "🍃", 0xFF4FBF9E.toInt()),
    ZAP("Zap", "⚡", 0xFFE3B72E.toInt()),
    STAR("Star", "⭐", 0xFF7477DE.toInt());

    /** The one this beats (Star beats nothing). */
    val beats: Element? get() = if (this == STAR) null else RING[(RING.indexOf(this) + 1) % RING.size]
    /** The one that beats this. */
    val beatenBy: Element? get() = if (this == STAR) null else RING[(RING.indexOf(this) + RING.size - 1) % RING.size]

    companion object { val RING = listOf(SPLASH, EMBER, FROST, BLOOM, BREEZE, ZAP) }
}

data class Wild(
    val id: String,
    val name: String,
    val tier: Tier,
    val breed: Breed,
    val spot: Spot,
    val personality: Personality,
    val bio: String,
    val element: Element,
) {
    val gift get() = breed.gift
    /** Battle numbers before tier, growth and coat: Pep (how long it lasts), Power ×10 and Pace. */
    val pep get() = Wilds.kindStats(breed.kind)[0]
    val pow10 get() = Wilds.kindStats(breed.kind)[1]
    val pace get() = Wilds.kindStats(breed.kind)[2] + (breed.seed % 5) - 2
}

/** What you get from a box, and the sure things. The server rolls the boxes; these are its numbers. */
object Odds {
    const val COMMON = 60
    const val RARE = 28
    const val EPIC = 10
    const val SECRET = 2
    /** an epic or better at least once in this many boxes */
    const val EPIC_WITHIN = 12
    /** a secret at least once in this many boxes */
    const val SECRET_WITHIN = 50
    /** one in this many comes in a golden coat */
    const val GOLD_ONE_IN = 40
    fun of(t: Tier) = when (t) { Tier.COMMON -> COMMON; Tier.RARE -> RARE; Tier.EPIC -> EPIC; Tier.SECRET -> SECRET }
}

object Wilds {
    private fun c(v: Long) = v.toInt()

    private fun w(name: String, tier: Tier, el: Element, breed: Breed, spot: Spot, p: Personality, bio: String) =
        Wild("wild." + name.lowercase(), name, tier, breed, spot, p, bio, el)

    /** Pep, Power ×10 and Pace for each kind of animal: sturdy capybaras, quick hamsters, cats that hit hard. */
    fun kindStats(k: Kind): IntArray = when (k) {
        Kind.CAT -> intArrayOf(96, 258, 53)
        Kind.DOG -> intArrayOf(104, 252, 51)
        Kind.CAPYBARA -> intArrayOf(112, 236, 46)
        Kind.RED_PANDA -> intArrayOf(98, 255, 52)
        Kind.HAMSTER -> intArrayOf(92, 250, 56)
        Kind.OTTER -> intArrayOf(100, 252, 53)
        Kind.BUNNY -> intArrayOf(95, 252, 55)
    }

    val all: List<Wild> = listOf(
        // ---------------------------------------------------------------- common: real animals, real moves
        w("Toffee", Tier.COMMON, Element.EMBER, BreedBook.gingerTabby.copy(
            name = "Cream tabby", base = c(0xFFF0CFA0), light = c(0xFFFFF6EA), dark = c(0xFFD49A5E), seed = 201,
        ), Spot.BATTERY, Personality.SLEEPY, "Warm, soft, and always somehow on your charger."),
        w("Smudge", Tier.COMMON, Element.BREEZE, BreedBook.british.copy(
            name = "Smoke kitten", base = c(0xFF8E8C94), light = c(0xFFB3B1B8), dark = c(0xFF6B6971), iris = c(0xFFE7B54A), seed = 202,
        ), Spot.CLOCK, Personality.CURIOUS, "Leaves a little grey cloud of fluff everywhere it sits."),
        w("Pretzel", Tier.COMMON, Element.ZAP, BreedBook.dachshund.copy(
            name = "Chocolate dachshund", base = c(0xFF6E4330), light = c(0xFFB47A55), dark = c(0xFF4A2B1E), seed = 203,
        ), Spot.APPS, Personality.PLAYFUL, "Long enough to sit on two apps at once."),
        w("Inky", Tier.COMMON, Element.STAR, BreedBook.pug.copy(
            name = "Black pug", base = c(0xFF2E2B30), light = c(0xFF46424A), dark = c(0xFF1E1C20), seed = 204,
        ), Spot.NOTIFICATIONS, Personality.GRUMPY, "Snorts at every notification. Reads them all anyway."),
        w("Hazel", Tier.COMMON, Element.BLOOM, BreedBook.lopBunny.copy(
            name = "Chestnut lop", base = c(0xFFA0714D), light = c(0xFFE8D2BC), dark = c(0xFF7A5136), seed = 205,
        ), Spot.APPS, Personality.SHY, "Hides behind your apps, ears first."),
        w("Domino", Tier.COMMON, Element.ZAP, BreedBook.lopBunny.copy(
            name = "Dutch lop", fur = Fur.BICOLOR, base = c(0xFF2F2B2E), light = c(0xFFFAF8F5), dark = c(0xFF1F1C1F), seed = 206,
        ), Spot.SIGNAL, Personality.ENERGETIC, "Black and white and hopping all over."),
        w("Button", Tier.COMMON, Element.FROST, BreedBook.hamster.copy(
            name = "White hamster", base = c(0xFFF6F1EA), light = c(0xFFFFFFFF), dark = c(0xFFE2D8CC), seed = 207,
        ), Spot.BATTERY, Personality.SWEET, "Stores snacks in its cheeks for later. Later never comes."),
        w("Otis", Tier.COMMON, Element.SPLASH, BreedBook.otter.copy(name = "River otter", seed = 208),
            Spot.CAMERA, Personality.CURIOUS, "Floats on its back and stares at the camera."),
        w("Acorn", Tier.COMMON, Element.SPLASH, BreedBook.capybara.copy(
            name = "Young capybara", base = c(0xFF9A6B45), light = c(0xFFBE916A), seed = 209,
        ), Spot.CLOCK, Personality.SLEEPY, "Nothing bothers it. Not even Mondays."),
        w("Clem", Tier.COMMON, Element.BREEZE, BreedBook.corgi.copy(
            name = "Tricolour corgi", fur = Fur.TRICOLOR, base = c(0xFFD48A4A), light = c(0xFFFFFAF2), dark = c(0xFF2E2A2E), third = c(0xFFD48A4A), seed = 210,
        ), Spot.NOTIFICATIONS, Personality.ENERGETIC, "Short legs, big plans."),
        w("Kip", Tier.COMMON, Element.EMBER, BreedBook.shiba.copy(
            name = "Sesame shiba", base = c(0xFFC28A55), light = c(0xFFFFF3E2), dark = c(0xFF5A4232), seed = 225,
        ), Spot.APPS, Personality.PLAYFUL, "Bounces off every app it lands on."),
        w("Maple", Tier.COMMON, Element.BLOOM, BreedBook.redPanda.copy(name = "Red panda", seed = 226),
            Spot.SIGNAL, Personality.CURIOUS, "Stands up on its back legs to look bigger. It isn't."),
        w("Flurry", Tier.COMMON, Element.FROST, BreedBook.whiteLop.copy(name = "Snow lop", seed = 227),
            Spot.CLOCK, Personality.SHY, "White as fresh snow and just as quiet."),
        w("Pebble", Tier.COMMON, Element.STAR, BreedBook.tuxedo.copy(name = "Tuxedo cat", seed = 228),
            Spot.NOTIFICATIONS, Personality.GRUMPY, "Sits on your notifications like it's guarding them."),

        // ---------------------------------------------------------------- rare: a gift from nature
        w("Glimmer", Tier.RARE, Element.STAR, BreedBook.hamster.copy(
            name = "Moon hamster", base = c(0xFFBDB6C6), light = c(0xFFF7F4FA), dark = c(0xFF8F87A0), gift = Gift.GLOW, seed = 211,
        ), Spot.BATTERY, Personality.SWEET, "A little moon on its forehead lights up at night."),
        w("Wisp", Tier.RARE, Element.STAR, BreedBook.pomeranian.copy(
            name = "Cream pom", base = c(0xFFF6E3C4), light = c(0xFFFFF8EE), dark = c(0xFFE4C9A0), gift = Gift.GLOW, seed = 212,
        ), Spot.CLOCK, Personality.SHY, "Its forehead moon glows softly when the room goes dark."),
        w("Splash", Tier.RARE, Element.SPLASH, BreedBook.otter.copy(name = "Bubble otter", gift = Gift.BUBBLES, seed = 213),
            Spot.NOTIFICATIONS, Personality.PLAYFUL, "Blows bubbles at your notifications until they pop."),
        w("Posy", Tier.RARE, Element.BLOOM, BreedBook.lopBunny.copy(
            name = "Flower lop", base = c(0xFFF2E6DA), light = c(0xFFFFFFFF), dark = c(0xFFDCC8B6), gift = Gift.BLOOM, seed = 214,
        ), Spot.APPS, Personality.SWEET, "Flowers come up wherever it hops."),
        w("Icicle", Tier.RARE, Element.FROST, BreedBook.persian.copy(
            name = "Frost persian", base = c(0xFFF3F7FB), light = c(0xFFFFFFFF), dark = c(0xFFD3E2EE), iris = c(0xFF6FB6E8),
            gift = Gift.FROST, seed = 215,
        ), Spot.SIGNAL, Personality.GRUMPY, "Its breath makes snowflakes. It does not find this magical."),
        w("Cinder", Tier.RARE, Element.EMBER, BreedBook.redPanda.copy(
            name = "Ember panda", base = c(0xFFD6632E), third = c(0xFFF2A85A), gift = Gift.SPARKS, seed = 216,
        ), Spot.BATTERY, Personality.ENERGETIC, "The rings on its tail glow like embers when it runs."),
        w("Gale", Tier.RARE, Element.BREEZE, BreedBook.shiba.copy(name = "Wind shiba", gift = Gift.BREEZE, seed = 217),
            Spot.SIGNAL, Personality.PLAYFUL, "Brings a breeze wherever it goes. Leaves included."),
        w("Drizzle", Tier.RARE, Element.SPLASH, BreedBook.capybara.copy(
            name = "Rain capybara", yuzu = false, gift = Gift.RAIN, seed = 218,
        ), Spot.CLOCK, Personality.SLEEPY, "Takes its own little rain cloud everywhere. Loves it."),
        w("Mochi", Tier.RARE, Element.EMBER, BreedBook.capybara.copy(
            name = "Hot spring capybara", base = c(0xFFB0835A), light = c(0xFFD2A97E), yuzu = true, gift = Gift.HEAL, seed = 229,
        ), Spot.CLOCK, Personality.SLEEPY, "Brings its own hot spring. Everyone nearby relaxes."),
        w("Nutmeg", Tier.RARE, Element.BREEZE, BreedBook.beagle.copy(name = "Howling beagle", gift = Gift.ECHO, seed = 230),
            Spot.NOTIFICATIONS, Personality.ENERGETIC, "One big howl and every app looks up."),
        w("Waffle", Tier.RARE, Element.ZAP, BreedBook.golden.copy(name = "Golden retriever", gift = Gift.LIFT, seed = 231),
            Spot.APPS, Personality.PLAYFUL, "Floats a ball of yarn with its mind. Still wants you to throw it."),
        w("Clover", Tier.RARE, Element.BLOOM, BreedBook.cavalier.copy(name = "Lucky cavalier", gift = Gift.CLOVER, seed = 232),
            Spot.BATTERY, Personality.SWEET, "Finds a four-leaf clover everywhere it sits."),
        w("Flicker", Tier.RARE, Element.EMBER, BreedBook.gingerTabby.copy(
            name = "Brown tabby", base = c(0xFF9C7656), light = c(0xFFE9D7C2), dark = c(0xFF5C4332), iris = c(0xFFD9B341), gift = Gift.FIREFLIES, seed = 233,
        ), Spot.CAMERA, Personality.CURIOUS, "Fireflies follow it home every night."),
        w("Moss", Tier.RARE, Element.BLOOM, BreedBook.lopBunny.copy(
            name = "Agouti lop", base = c(0xFF8E8172), light = c(0xFFE6DDD2), dark = c(0xFF5E5348), gift = Gift.QUAKE, seed = 234,
        ), Spot.APPS, Personality.ENERGETIC, "One thump and the whole row of apps hops."),
        w("Parsnip", Tier.RARE, Element.FROST, BreedBook.siamese.copy(name = "Blue-eyed siamese", gift = Gift.CHARM, seed = 235),
            Spot.CLOCK, Personality.SWEET, "One look from those blue eyes and you'll do anything."),
        w("Dumpling", Tier.RARE, Element.ZAP, BreedBook.pomeranian.copy(name = "Orange pom", gift = Gift.SHIELD, seed = 236),
            Spot.SIGNAL, Personality.GRUMPY, "Puffs up a bubble round itself when anything comes near."),

        // ---------------------------------------------------------------- epic: powers out of the films
        w("Skye", Tier.EPIC, Element.BREEZE, BreedBook.gingerTabby.copy(
            name = "Winged cat", fur = Fur.SOLID, base = c(0xFFF8F6F3), light = c(0xFFFFFFFF), dark = c(0xFFE4DDD6),
            iris = c(0xFF6FB3E8), gift = Gift.FLY, wing = c(0xFFFFFFFF), wingTip = c(0xFFC4DFF2), seed = 219,
        ), Spot.ROAM, Personality.CURIOUS, "Flies from app to app. Lands like a feather."),
        w("Halo", Tier.EPIC, Element.EMBER, BreedBook.golden.copy(
            name = "Winged pup", chonk = 0.7f, head = 1.04f, gift = Gift.FLY, wing = c(0xFFFFF9EE), wingTip = c(0xFFF1DCB0), seed = 220,
        ), Spot.NOTIFICATIONS, Personality.SWEET, "Flies your messages straight to you."),
        w("Nyx", Tier.EPIC, Element.STAR, BreedBook.blackCat.copy(
            name = "Starry cat", starry = true, iris = c(0xFFF2C744), gift = Gift.BLINK, seed = 221,
        ), Spot.CAMERA, Personality.SHY, "Blinks out in a puff of stars and back again."),
        w("Squall", Tier.EPIC, Element.ZAP, BreedBook.corgi.copy(
            name = "Storm corgi", gift = Gift.THUNDER, seed = 222,
        ), Spot.SIGNAL, Personality.ENERGETIC, "Its little cloud rumbles when it gets excited."),
        w("Velvet", Tier.EPIC, Element.STAR, BreedBook.blackCat.copy(
            name = "Lilac cat", base = c(0xFF9D92AA), light = c(0xFFC9C0D2), dark = c(0xFF776C85), iris = c(0xFFE7C35A), gift = Gift.VANISH, seed = 237,
        ), Spot.CAMERA, Personality.SHY, "Fades away until only its outline is left."),
        w("Wren", Tier.EPIC, Element.BLOOM, BreedBook.lopBunny.copy(
            name = "Cream lop", base = c(0xFFF3E4CC), light = c(0xFFFFFAF0), dark = c(0xFFC9AE88), gift = Gift.TELEPORT, seed = 238,
        ), Spot.APPS, Personality.PLAYFUL, "Poof, gone. Poof, back on the other side of your screen."),
        w("Truffle", Tier.EPIC, Element.EMBER, BreedBook.pug.copy(name = "Fawn pug", gift = Gift.GIANT, seed = 239),
            Spot.BATTERY, Personality.GRUMPY, "Gets very big, very fast. Mostly to reach the top shelf."),
        w("Tumble", Tier.EPIC, Element.BLOOM, BreedBook.dwarfHamster.copy(gift = Gift.TINY, seed = 240),
            Spot.APPS, Personality.SHY, "Shrinks to the size of a crumb and scurries off."),
        w("Biscuit", Tier.EPIC, Element.BREEZE, BreedBook.corgi.copy(name = "Red corgi", gift = Gift.ZOOM, seed = 241),
            Spot.SIGNAL, Personality.ENERGETIC, "Runs so fast it leaves copies of itself behind."),
        w("Marble", Tier.EPIC, Element.SPLASH, BreedBook.calico.copy(name = "Calico", gift = Gift.COPIES, seed = 242),
            Spot.NOTIFICATIONS, Personality.PLAYFUL, "Two more of it pop out. Nobody knows which one is real."),
        w("Noodle", Tier.EPIC, Element.ZAP, BreedBook.dachshund.copy(name = "Red dachshund", gift = Gift.STRETCH, seed = 243),
            Spot.APPS, Personality.CURIOUS, "Stretches across three apps to reach a snack."),
        w("Hopscotch", Tier.EPIC, Element.FROST, BreedBook.frenchie.copy(name = "Cream frenchie", gift = Gift.FLOAT, seed = 244),
            Spot.CLOCK, Personality.PLAYFUL, "Jumps like there's no gravity. Lands like there is."),
        w("Cobble", Tier.EPIC, Element.BLOOM, BreedBook.british.copy(name = "British blue", gift = Gift.STONE, seed = 245),
            Spot.BATTERY, Personality.SLEEPY, "Turns to stone when it wants to be left alone. Often."),

        // ---------------------------------------------------------------- secret: the grandest powers, coats like nothing else
        w("Nimbus", Tier.SECRET, Element.ZAP, BreedBook.samoyed.copy(
            name = "Thunder samoyed", base = c(0xFFDCE0E7), light = c(0xFFF6F7FA), dark = c(0xFFB4BCC8), iris = c(0xFF4E73A8),
            gift = Gift.THUNDER, seed = 223,
        ), Spot.SIGNAL, Personality.CURIOUS, "Calls a storm cloud with one paw. Then wants a treat."),
        w("Marigold", Tier.SECRET, Element.BLOOM, BreedBook.maineCoon.copy(
            name = "Sun-winged coon", fur = Fur.SOLID, base = c(0xFFE6A852), light = c(0xFFFBE8C8), dark = c(0xFFBD7C2E),
            iris = c(0xFF6E9E58), gift = Gift.FLY, wing = c(0xFFFFF6E2), wingTip = c(0xFFEFC468), seed = 224,
        ), Spot.ROAM, Personality.PLAYFUL, "Wings like late sunshine. Glides more than it flies."),
        w("Comet", Tier.SECRET, Element.STAR, BreedBook.husky.copy(
            name = "Night husky", base = c(0xFF2F3656), light = c(0xFFF4F2FA), dark = c(0xFF1E2340), iris = c(0xFFF2D27A),
            starry = true, gift = Gift.STARFALL, seed = 246,
        ), Spot.ROAM, Personality.ENERGETIC, "Lifts a paw and the stars come down to play."),
        w("Whimsy", Tier.SECRET, Element.STAR, BreedBook.persian.copy(
            name = "Opal persian", base = c(0xFFE9DFF2), light = c(0xFFFFFFFF), dark = c(0xFFC9B7DD), iris = c(0xFF9C7AC8),
            gift = Gift.SHAPESHIFT, seed = 247,
        ), Spot.CAMERA, Personality.CURIOUS, "Turns into a loaf, a teapot or a cloud. Always comes back."),
        w("Sorrel", Tier.SECRET, Element.FROST, BreedBook.redPanda.copy(
            name = "Silver panda", base = c(0xFFA9B5C5), light = c(0xFFFFFFFF), dark = c(0xFF56606E), third = c(0xFFD3DEEA),
            iris = c(0xFF3D4C66), gift = Gift.STILL, seed = 248,
        ), Spot.CLOCK, Personality.SLEEPY, "Stops time for everyone else. Uses it to nap."),
    )

    private val byId = all.associateBy { it.id }
    fun wild(id: String): Wild? = byId[id]
    fun isWild(id: String) = id.startsWith("wild.")
    fun count(t: Tier) = all.count { it.tier == t }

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
            aura = when (wd.tier) { Tier.EPIC -> 1; Tier.SECRET -> 2; else -> 0 },
            auraColor = wd.element.color,
        )
        return Member(wd.id, wd.name, look, wd.spot, wd.personality, wd.bio)
    }

    fun forms(t: Tier) = if (t == Tier.COMMON) 2 else 3
    fun formName(form: Int) = when (form) { 0 -> "Little"; 2 -> "Mighty"; else -> "Grown" }
}
