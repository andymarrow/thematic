package app.thematic.mall

import app.thematic.character.Gift
import app.thematic.character.Hat
import app.thematic.character.Look
import app.thematic.character.Tier
import app.thematic.character.Wear
import app.thematic.engine.Act

/** The Mall's clothes, shelf by shelf. One of each per floof: a new hat takes the old one's place. */
enum class Aisle(val title: String) {
    HATS("Hats"), EYES("Glasses"), NECK("Round the neck"), TOPS("Tops & coats"), FEET("Shoes"), BACK("Capes"),
}

/** One colour choice of a piece: main colour, then the details. */
class Way(val c1: Int, val c2: Int = c1, val c3: Int = c2)

/** A piece of clothing in the Mall: a hat or something worn, in a few colours. */
class Piece(
    val id: String,
    val name: String,
    val aisle: Aisle,
    val hat: Hat? = null,
    val wear: Wear? = null,
    val ways: List<Way>,
    val free: Boolean = false,
    /** Real animals (cats, dogs, capybaras...) can wear it too. */
    val animals: Boolean = true,
)

/** Where a learned move comes from: the engine's own acts, a little dance of key poses, or a rare creature's trick. */
sealed class Steps {
    class Does(val act: Act, val dur: Float) : Steps()
    class Dance(val id: String, val dur: Float) : Steps()
    class Trick(val gift: Gift) : Steps()
}

enum class Shelf(val title: String) { EVERYDAY("Everyday"), DANCE("Dance"), TRICKS("Tricks"), RARE("Rare") }

class MoveDef(
    val id: String,
    val name: String,
    val shelf: Shelf,
    val steps: Steps,
    val free: Boolean = false,
    val tier: Tier? = null,
)

object Catalog {
    private fun c(v: Long) = v.toInt()
    private fun ways(vararg p: Pair<Long, Long>) = p.map { Way(c(it.first), c(it.second)) }
    private fun solid(vararg v: Long) = v.map { Way(c(it)) }

    // colourways, picked to sit well with the floofs' own colours
    private const val PINK = 0xFFFF8FB1; private const val ROSE = 0xFFE2465F; private const val SKY = 0xFF7FB8FF
    private const val NAVY = 0xFF27315C; private const val MINT = 0xFF7ED3A8; private const val PINE = 0xFF2E6B4A
    private const val SUN = 0xFFFFD23F; private const val PEACH = 0xFFFFB38A; private const val ORANGE = 0xFFFF8A3D
    private const val LILAC = 0xFFB9A4FF; private const val GRAPE = 0xFF6B4FA0; private const val COCOA = 0xFF8A5A3B
    private const val CREAM = 0xFFF3E9DC; private const val WHITE = 0xFFFFFFFF; private const val NIGHT = 0xFF2A2433
    private const val GREY = 0xFFB8B4BE; private const val GOLD = 0xFFFFC93C; private const val DENIM = 0xFF3D5A8C

    private val soft = solid(PINK, SKY, MINT, SUN, LILAC, PEACH, CREAM, NIGHT, ROSE, PINE)
    private val bright = solid(ROSE, SKY, SUN, MINT, ORANGE, GRAPE, NAVY, WHITE)
    private val tops = ways(PINK to WHITE, SKY to NAVY, MINT to WHITE, SUN to NIGHT, LILAC to WHITE, GREY to PINK, NIGHT to SUN, ROSE to CREAM, PINE to CREAM, DENIM to WHITE)
    private val shoes = ways(WHITE to GREY, SKY to WHITE, PINK to WHITE, NIGHT to WHITE, ROSE to WHITE, MINT to WHITE, SUN to WHITE, COCOA to CREAM)
    private val lenses = solid(NIGHT, ROSE, PINK, SKY, GOLD, MINT, GRAPE)
    private val frames = solid(NIGHT, COCOA, ROSE, SKY, GOLD, MINT)

    private fun hat(id: String, name: String, h: Hat, w: List<Way>, free: Boolean = false) = Piece(id, name, Aisle.HATS, hat = h, ways = w, free = free)
    private fun wear(id: String, name: String, a: Aisle, wr: Wear, w: List<Way>, free: Boolean = false, animals: Boolean = true) =
        Piece(id, name, a, wear = wr, ways = w, free = free, animals = animals)

    val pieces: List<Piece> = listOf(
        // hats: every floof can wear every hat
        hat("beanie", "Beanie", Hat.BEANIE, soft, free = true),
        hat("bucket", "Bucket hat", Hat.BUCKET, soft, free = true),
        hat("party", "Party hat", Hat.PARTY, bright, free = true),
        hat("bow", "Big bow", Hat.BOW, bright, free = true),
        hat("flower", "Flower", Hat.FLOWER, solid(PINK, SUN, LILAC, WHITE, ROSE, SKY), free = true),
        hat("headphones", "Headphones", Hat.HEADPHONES, bright, free = true),
        hat("beret", "Beret", Hat.BERET, solid(ROSE, NIGHT, NAVY, PINE, CREAM, LILAC, COCOA)),
        hat("tophat", "Top hat", Hat.TOP_HAT, solid(NIGHT, NAVY, ROSE, COCOA, WHITE, GRAPE)),
        hat("straw", "Straw hat", Hat.STRAW, solid(ORANGE, ROSE, SKY, MINT, NIGHT, LILAC)),
        hat("cap", "Captain's cap", Hat.CAP, solid(NAVY, WHITE, NIGHT, ROSE)),
        hat("nightcap", "Nightcap", Hat.NIGHTCAP, soft),
        hat("halo", "Halo", Hat.HALO, solid(GOLD, WHITE, SKY, PINK)),
        hat("bunnyears", "Bunny ears", Hat.BUNNY_EARS, solid(WHITE, PINK, NIGHT, LILAC, CREAM)),
        hat("crown", "Crown", Hat.CROWN, solid(GOLD)),
        hat("tiara", "Tiara", Hat.TIARA, solid(LILAC, SKY, PINK)),
        hat("flowercrown", "Flower crown", Hat.FLOWER_CROWN, solid(SUN, PINK, WHITE, LILAC, ROSE)),
        hat("witch", "Witch hat", Hat.WITCH, solid(GRAPE, NIGHT, PINE, ROSE)),
        hat("chef", "Chef hat", Hat.CHEF, solid(WHITE)),
        hat("hardhat", "Hard hat", Hat.HARDHAT, solid(SUN, ORANGE, WHITE, SKY)),
        hat("earmuffs", "Earmuffs", Hat.EARMUFFS, soft),
        hat("headband", "Sweatband", Hat.HEADBAND, bright),
        hat("santa", "Santa hat", Hat.SANTA, solid(ROSE, PINE, SKY)),
        hat("elf", "Elf hat", Hat.ELF, solid(PINE, ROSE)),
        hat("antlers", "Antlers", Hat.ANTLERS, solid(COCOA)),
        hat("leaf", "Little leaf", Hat.LEAF, solid(MINT)),
        hat("goggles", "Goggles", Hat.GOGGLES, solid(SKY)),
        hat("kufi", "Kufi", Hat.KUFI, solid(DENIM, WHITE, PINE, ROSE)),
        hat("gele", "Gele", Hat.GELE, solid(ORANGE, ROSE, SKY, GOLD, GRAPE)),
        // glasses
        wear("specs", "Round specs", Aisle.EYES, Wear.GLASSES, frames, free = true),
        wear("shades", "Shades", Aisle.EYES, Wear.SHADES, lenses, free = true),
        wear("heartshades", "Heart shades", Aisle.EYES, Wear.HEART_SHADES, solid(ROSE, PINK, LILAC, SKY, NIGHT)),
        wear("starshades", "Star shades", Aisle.EYES, Wear.STAR_SHADES, solid(GOLD, PINK, SKY, MINT, NIGHT)),
        wear("mask", "Hero mask", Aisle.EYES, Wear.MASK, solid(NAVY, ROSE, NIGHT, GRAPE), animals = false),
        // round the neck
        wear("scarf", "Scarf", Aisle.NECK, Wear.SCARF, ways(ROSE to CREAM, PINE to CREAM, SKY to WHITE, SUN to ORANGE, LILAC to WHITE, NIGHT to GREY), free = true),
        wear("bowtie", "Bow tie", Aisle.NECK, Wear.BOWTIE, ways(ROSE to ROSE, SKY to SKY, NIGHT to NIGHT, SUN to SUN, PINK to PINK, MINT to MINT), free = true),
        wear("bandana", "Bandana", Aisle.NECK, Wear.BANDANA, ways(ROSE to WHITE, NAVY to WHITE, SUN to WHITE, PINE to CREAM, PINK to WHITE, NIGHT to GOLD)),
        wear("lei", "Flower lei", Aisle.NECK, Wear.LEI, ways(PINK to SUN, ROSE to WHITE, LILAC to SKY, ORANGE to SUN, WHITE to PINK)),
        wear("bell", "Bell collar", Aisle.NECK, Wear.BELL, ways(ROSE to GOLD, SKY to GOLD, MINT to GOLD, NIGHT to GOLD)),
        wear("chain", "Gold chain", Aisle.NECK, Wear.CHAIN, solid(GOLD, GREY)),
        // tops and coats
        wear("hoodie", "Hoodie", Aisle.TOPS, Wear.HOODIE, tops, free = true),
        wear("tee", "Tee", Aisle.TOPS, Wear.TEE, ways(MINT to WHITE, PINK to WHITE, SKY to SUN, WHITE to ROSE, SUN to NIGHT, NIGHT to PINK, LILAC to SUN), free = true),
        wear("sweater", "Cosy sweater", Aisle.TOPS, Wear.SWEATER, ways(ROSE to CREAM, PINE to CREAM, NAVY to WHITE, LILAC to WHITE, SUN to COCOA, GREY to PINK), free = true),
        wear("puffer", "Puffer", Aisle.TOPS, Wear.PUFFER, ways(SKY to WHITE, ROSE to WHITE, SUN to NIGHT, NIGHT to SUN, MINT to WHITE, LILAC to WHITE, ORANGE to WHITE, CREAM to COCOA)),
        wear("raincoat", "Raincoat", Aisle.TOPS, Wear.RAINCOAT, ways(SUN to NIGHT, ROSE to WHITE, SKY to WHITE, MINT to WHITE, PINK to WHITE, NAVY to SUN)),
        wear("suit", "Smart suit", Aisle.TOPS, Wear.SUIT, ways(NIGHT to ROSE, NAVY to SUN, GREY to NAVY, COCOA to MINT), animals = false),
        wear("apron", "Apron", Aisle.TOPS, Wear.APRON, ways(PINE to CREAM, ROSE to CREAM, SKY to WHITE, COCOA to CREAM), animals = false),
        wear("kit", "Football kit", Aisle.TOPS, Wear.KIT, ways(ROSE to WHITE, SKY to WHITE, SUN to NAVY, PINE to WHITE), animals = false),
        wear("tank", "Basketball vest", Aisle.TOPS, Wear.TANK, ways(ORANGE to NAVY, ROSE to WHITE, SKY to NIGHT, GRAPE to SUN), animals = false),
        // shoes
        wear("sneakers", "Sneakers", Aisle.FEET, Wear.SNEAKERS, shoes, free = true),
        wear("boots", "Boots", Aisle.FEET, Wear.BOOTS, ways(COCOA to CREAM, NIGHT to GREY, SUN to WHITE, ROSE to WHITE, SKY to WHITE, PINE to CREAM)),
        // capes (round floofs)
        wear("cape", "Cape", Aisle.BACK, Wear.CAPE, ways(ROSE to GOLD, NAVY to SKY, GRAPE to GOLD, PINE to GOLD, NIGHT to ROSE, PINK to WHITE), animals = false),
        wear("cloak", "Cloak", Aisle.BACK, Wear.CLOAK, ways(NIGHT to GOLD, PINE to PINE, GRAPE to SUN, NAVY to SKY), animals = false),
    )

    val moves: List<MoveDef> = listOf(
        // everyday: things they already know, now whenever you like
        MoveDef("wave", "Wave hello", Shelf.EVERYDAY, Steps.Does(Act.WAVE, 1.6f), free = true),
        MoveDef("stretch", "Big stretch", Shelf.EVERYDAY, Steps.Does(Act.STRETCH, 2.2f), free = true),
        MoveDef("giggle", "Giggle fit", Shelf.EVERYDAY, Steps.Does(Act.GIGGLE, 1.6f), free = true),
        MoveDef("spin", "Spin", Shelf.EVERYDAY, Steps.Does(Act.SPIN, 1f), free = true),
        MoveDef("yawn", "Big yawn", Shelf.EVERYDAY, Steps.Does(Act.YAWN, 1.8f)),
        MoveDef("read", "Bookworm", Shelf.EVERYDAY, Steps.Does(Act.READ, 4f)),
        MoveDef("sip", "Coffee break", Shelf.EVERYDAY, Steps.Does(Act.SIP, 4f)),
        MoveDef("think", "Deep thoughts", Shelf.EVERYDAY, Steps.Does(Act.THINK, 3f)),
        MoveDef("pose", "Strike a pose", Shelf.EVERYDAY, Steps.Does(Act.POSE, 2.4f)),
        MoveDef("yarn", "Yarn time", Shelf.EVERYDAY, Steps.Does(Act.PLAY, 4f)),
        MoveDef("workout", "Workout", Shelf.EVERYDAY, Steps.Does(Act.WORKOUT, 4f)),
        // dances: key poses on a beat (Choreo.kt)
        MoveDef("wiggle", "Wiggle", Shelf.DANCE, Steps.Dance("wiggle", 3.2f), free = true),
        MoveDef("sway", "Slow sway", Shelf.DANCE, Steps.Dance("sway", 4f)),
        MoveDef("robot", "Robot", Shelf.DANCE, Steps.Dance("robot", 3.6f)),
        MoveDef("disco", "Disco point", Shelf.DANCE, Steps.Dance("disco", 3.6f)),
        MoveDef("hula", "Hula", Shelf.DANCE, Steps.Dance("hula", 4f)),
        MoveDef("roof", "Raise the roof", Shelf.DANCE, Steps.Dance("roof", 3.2f)),
        MoveDef("jazz", "Jazz hands", Shelf.DANCE, Steps.Dance("jazz", 3f)),
        MoveDef("bob", "Head bob", Shelf.DANCE, Steps.Dance("bob", 3.4f)),
        MoveDef("twirl", "Twirl", Shelf.DANCE, Steps.Dance("twirl", 2.4f)),
        MoveDef("armwave", "Arm wave", Shelf.DANCE, Steps.Dance("armwave", 3.2f)),
        MoveDef("tap", "Tap dance", Shelf.DANCE, Steps.Dance("tap", 3.2f)),
        // tricks
        MoveDef("bow", "Take a bow", Shelf.TRICKS, Steps.Dance("bow", 2.4f), free = true),
        MoveDef("backflip", "Backflip", Shelf.TRICKS, Steps.Dance("backflip", 1.3f)),
        MoveDef("jacks", "Jumping jacks", Shelf.TRICKS, Steps.Dance("jacks", 3.2f)),
        MoveDef("salute", "Salute", Shelf.TRICKS, Steps.Dance("salute", 2f)),
        MoveDef("peekaboo", "Peekaboo", Shelf.TRICKS, Steps.Dance("peekaboo", 2.6f)),
        MoveDef("yoga", "Tree pose", Shelf.TRICKS, Steps.Dance("yoga", 3.6f)),
        MoveDef("boxing", "Shadow boxing", Shelf.TRICKS, Steps.Dance("boxing", 3f)),
        MoveDef("kiss", "Blow a kiss", Shelf.TRICKS, Steps.Dance("kiss", 2.2f)),
        MoveDef("sneeze", "Sneeze", Shelf.TRICKS, Steps.Dance("sneeze", 1.8f)),
        MoveDef("meditate", "Float and breathe", Shelf.TRICKS, Steps.Dance("meditate", 4.4f)),
        // rare: the box creatures' tricks, for anyone
        MoveDef("moonhop", "Moon hop", Shelf.RARE, Steps.Trick(Gift.FLOAT), free = true, tier = Tier.RARE),
        MoveDef("teleport", "Teleport", Shelf.RARE, Steps.Trick(Gift.TELEPORT), tier = Tier.EPIC),
        MoveDef("blink", "Blink", Shelf.RARE, Steps.Trick(Gift.BLINK), tier = Tier.RARE),
        MoveDef("giant", "Grow giant", Shelf.RARE, Steps.Trick(Gift.GIANT), tier = Tier.EPIC),
        MoveDef("tiny", "Teeny tiny", Shelf.RARE, Steps.Trick(Gift.TINY), tier = Tier.RARE),
        MoveDef("zoom", "Super speed", Shelf.RARE, Steps.Trick(Gift.ZOOM), tier = Tier.EPIC),
        MoveDef("copies", "Three of me", Shelf.RARE, Steps.Trick(Gift.COPIES), tier = Tier.SECRET),
        MoveDef("starfall", "Starfall", Shelf.RARE, Steps.Trick(Gift.STARFALL), tier = Tier.EPIC),
        MoveDef("fireflies", "Fireflies", Shelf.RARE, Steps.Trick(Gift.FIREFLIES), tier = Tier.RARE),
        MoveDef("clover", "Lucky clover", Shelf.RARE, Steps.Trick(Gift.CLOVER), tier = Tier.RARE),
        MoveDef("charm", "Heart eyes", Shelf.RARE, Steps.Trick(Gift.CHARM), tier = Tier.RARE),
        MoveDef("heal", "Warm glow", Shelf.RARE, Steps.Trick(Gift.HEAL), tier = Tier.RARE),
        MoveDef("echo", "Big call", Shelf.RARE, Steps.Trick(Gift.ECHO), tier = Tier.RARE),
        MoveDef("still", "Freeze time", Shelf.RARE, Steps.Trick(Gift.STILL), tier = Tier.SECRET),
    )

    private val byPiece = pieces.associateBy { it.id }
    private val byMove = moves.associateBy { it.id }
    fun piece(id: String) = byPiece[id]
    fun move(id: String) = byMove[id]

    /** Which shelf a worn thing belongs to (the floofs' own clothes too), so a new piece replaces it. */
    fun aisleOf(w: Wear): Aisle? = when (w) {
        Wear.GLASSES, Wear.SHADES, Wear.HEART_SHADES, Wear.STAR_SHADES, Wear.MASK -> Aisle.EYES
        Wear.SCARF, Wear.BOWTIE, Wear.BANDANA, Wear.LEI, Wear.BELL, Wear.CHAIN -> Aisle.NECK
        Wear.HOODIE, Wear.TEE, Wear.SWEATER, Wear.PUFFER, Wear.RAINCOAT, Wear.SUIT, Wear.APRON, Wear.KIT, Wear.TANK, Wear.MEDALS -> Aisle.TOPS
        Wear.SNEAKERS, Wear.BOOTS -> Aisle.FEET
        Wear.CAPE, Wear.CLOAK -> Aisle.BACK
        else -> null
    }

    /** Can this floof wear it? Real animals skip what's drawn for round bodies only; cars and houses keep to hats. */
    fun fits(p: Piece, l: Look): Boolean = when {
        l.breed != null -> p.animals
        l.species == app.thematic.character.Species.CAR || l.species == app.thematic.character.Species.HOUSE ||
            l.species == app.thematic.character.Species.CUP -> p.aisle == Aisle.HATS
        else -> true
    }
}
