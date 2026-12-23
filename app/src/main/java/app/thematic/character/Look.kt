package app.thematic.character

import android.graphics.Bitmap

enum class Species(val label: String) {
    CAT("Cat"), BUNNY("Bunny"), BEAR("Bear"), FROG("Frog"), GHOST("Ghost"), BLOB("Slime"),
    DINO("Dino"), PENGUIN("Penguin"), FOX("Fox"), AXOLOTL("Axolotl"), CHICK("Chick"),
    // v0.4: little people (heroes, royals, knights), bubble cars, cottages and café cups
    PERSON("Tiny human"), CAR("Car"), HOUSE("House"), CUP("Cup"),
    // v0.5: a snap-together toy: one glossy cube for head and body, noodle legs
    BLOCK("Block toy"),
    // v0.7: real animals, drawn by AnimalRenderer from a Breed (cats use CAT, bunnies BUNNY)
    DOG("Dog"), CAPYBARA("Capybara"), RED_PANDA("Red panda"), HAMSTER("Hamster"), OTTER("Otter"),
}

/** Hair for the little people: a cap over the top of the head, sometimes with more behind. */
enum class Hair { NONE, BOB, PIGTAILS, SPIKY, BUN, LONG, CURLY }

/** Clothes and costume pieces. Each is drawn on top of (or behind) any body. */
enum class Wear {
    CAPE,        // behind, flaring from the shoulders; capes can fly
    CLOAK,       // longer and heavier than a cape (knights, witches); color2 = star dots or lining
    MASK,        // band across the eyes, tails at the back
    EMBLEM_BOLT, EMBLEM_STAR, EMBLEM_HEART,  // a badge on the chest; color2 = badge, color = glyph
    SKIRT,       // bell skirt from the waist; color2 = waist bow
    SASH,        // royal sash, shoulder to hip
    SCARF,       // wrapped at the neck with a knotted tail; color2 = stripes
    SWEATER,     // knit pullover with a row of stitched diamonds; color2 = pattern
    BELL,        // collar with a jingle bell
    VAMPIRE,     // tall collar; color2 = lining
    SHEET,       // a bedsheet ghost costume
    SWORD,       // over the shoulder, behind
    BOWTIE,
    APRON,       // café / bakery
    // v0.5: sports
    KIT,         // football kit: shirt (color) + shorts and collar (color2), a star roundel on the chest
    TANK,        // basketball tank: vest (color), trim and long shorts (color2)
    GLOVES,      // big keeper gloves
    // v0.5: everyday people
    SUIT,        // jacket (color), white shirt, tie (color2)
    MEDALS,      // dress uniform (color): gold buttons, epaulettes, ribbons
    SHADES,      // sunglasses
    GLASSES,     // round specs (color = frames)
    CHAIN,       // a chunky gold chain
    // v0.5: clothes from around the world. color = cloth, color2 = border/sash, color3 = pattern
    KEMIS,       // Ethiopian habesha kemis: white dress, tibeb strip down the front and round the hem
    NETELA,      // Ethiopian netela: light white shawl over head and shoulders, tibeb edge
    SHAMMA,      // Ethiopian shamma/netela worn over the shoulders, tibeb edge
    GABI,        // Ethiopian gabi: thick, warm cream wrap
    YUKATA,      // Japanese summer robe: crossed collar, obi
    HANBOK,      // Korean: short jacket, long ribbon bow, high full skirt
    LEHENGA,     // South Asian: full skirt with a gold hem, dupatta across the chest
    AGBADA,      // West African: wide flowing robe with an embroidered chest panel
    KILT,        // Scottish: tartan kilt and a sporran
    FIESTA,      // Mexican: tiered ribbon skirt
    // v1.1 (the Mac's Mall): pieces any floof can wear, round or real animal
    HOODIE,      // soft hoodie: hood down behind the head, a front pocket; color2 = drawstrings and pocket
    PUFFER,      // quilted puffer coat; color2 = the zip
    TEE,         // a tee with a round print on the chest; color2 = the print
    RAINCOAT,    // glossy raincoat with toggles; color2 = toggles
    SNEAKERS,    // shoes with a pale sole; color2 = sole
    BOOTS,       // ankle boots with a cuff; color2 = cuff
    HEART_SHADES, STAR_SHADES,  // fun sunglasses (color = lenses)
    BANDANA,     // a kerchief tied round the neck; color2 = dots
    LEI,         // a ring of flowers round the neck; color2 = every other flower
}

data class Worn(val wear: Wear, val color: Int, val color2: Int = color, val color3: Int = color2)

enum class ArtStyle(val label: String, val blurb: String) {
    STICKER("Sticker", "Bold outline, die-cut border"),
    LINE("Line art", "Soft ink lines, pastel fill"),
    SOFT("Soft", "No outlines, plush shading"),
    PIXEL("Pixel", "Crunchy 8-bit pixels"),
}

enum class Marking { NONE, BELLY, PANDA, TABBY, SOCKS, SPOTS, MUZZLE, TUXEDO }

enum class Hat {
    NONE, BOW, NIGHTCAP, CROWN, PARTY, HEADPHONES, LEAF, FLOWER, GOGGLES, BEANIE,
    // v0.4 wardrobe
    SANTA, ELF, ANTLERS, WITCH, PUMPKIN, TIARA, ROSES, HELMET, WHIP, EARMUFFS,
    // v0.5
    HEADBAND, CHEF, CAP, HARDHAT, SPACE, KUFI, GELE, FLOWER_CROWN,
    // v1.1 (the Mac's Mall)
    BUCKET, BERET, TOP_HAT, STRAW, HALO, BUNNY_EARS,
}

enum class Eyes { OPEN, SPARKLE, HAPPY, CLOSED, WIDE, DIZZY, X, HEART, STAR, SAD, TIRED, WINK, ANGRY, DOT }

enum class Mouth { SMILE, CAT, OPEN, BIG, FLAT, FROWN, WAVY, NOM, TONGUE, YAWN, NONE }

/** Things a character can hold in its paws. */
enum class Prop {
    NONE, CAMERA, LETTER, HEART, POPCORN, PLUG, BATTERY, BINOCULARS, PHONE, CONTROLLER, BAG,
    COFFEE, BOOK, MAGNIFIER, PENCIL, FISH, CARROT, COOKIE, ONIGIRI, STRAWBERRY, ICECREAM,
    YARN, SIGN, SPARKLE, MUSIC, MAP, CALENDAR, WRENCH, COIN, PAINT, ALARM, UMBRELLA, FLAG,
    // v0.5
    BALL, HOOPBALL, MIC, BRIEFCASE,
}

/** Static appearance of one character. Colors are ARGB ints. */
data class Look(
    val species: Species,
    val body: Int,
    val accent: Int,
    val mark: Int = accent,
    val marking: Marking = Marking.NONE,
    val style: ArtStyle = ArtStyle.STICKER,
    val outline: Int = 0xFF2B2235.toInt(),
    val eye: Int = 0xFF2B2235.toInt(),
    val faceInk: Int = outline,
    val cheek: Int = 0xFFFF8FA3.toInt(),
    val hat: Hat = Hat.NONE,
    val hatColor: Int = 0xFFFF6B8B.toInt(),
    val hair: Hair = Hair.NONE,
    val hairColor: Int = 0xFF5B3A29.toInt(),
    val wear: List<Worn> = emptyList(),
    /** A real animal (cat, dog, capybara...) instead of a round chibi body. */
    val breed: Breed? = null,
    /** How grown up a collected creature is: 0 little, 1 grown (everyone else), 2 mighty. */
    val form: Int = 1,
    /** Rare-looking creatures: 1 a couple of little motes drift round it (epic), 2 twinkling stars too (secret). */
    val aura: Int = 0,
    val auraColor: Int = 0,
) {
    fun wears(w: Wear) = wear.any { it.wear == w }
    fun worn(w: Wear) = wear.firstOrNull { it.wear == w }
}

/**
 * One frame of animation. The engine mutates a Pose every frame and the renderer
 * draws it. Angles are degrees, lengths are in character units (1u = body height).
 */
class Pose {
    var squash = 0f          // >0 squash (wide), <0 stretch (tall)
    var tilt = 0f            // body rotation in degrees
    var pivotY = 0f          // rotation pivot, units above feet (positive = up)
    var lift = 0f            // raise the whole body (units)
    var lookX = 0f
    var lookY = 0f
    var eyes = Eyes.OPEN
    var mouth = Mouth.SMILE
    /** 0..1: how open the mouth is right now while it speaks out loud (talking by voice); 0 the rest of the time. */
    var talk = 0f
    var blink = 0f           // 0 open .. 1 closed
    var armL = 18f           // 0 = straight down, 90 = sideways, 180 = straight up
    var armR = 18f
    var armLenL = 0f         // extra stretchy arm length
    var armLenR = 0f
    var walk = 0f            // walk cycle phase (radians)
    var walkAmt = 0f         // 0..1
    var legsHidden = false
    var earDroop = 0f        // 0..1
    var earWiggle = 0f       // -1..1
    var tail = 0f            // -1..1 sway
    var blush = 0.7f
    var facing = 1f          // 1 right, -1 left
    var prop = Prop.NONE
    var propIcon: Bitmap? = null
    var propText: String? = null
    var propTint = 0
    var hat: Hat? = null     // overrides Look.hat when set
    var alpha = 1f
    var holding = false      // paws together in front (holding prop)
    var shiver = 0f          // small jitter amount
    var sweat = 0f           // 0..1 sweat drop
    var dirt = 0f            // 0..1 grubby smudges (care)
    var chub = 0f            // 0..1 rounder body (care)
    // paws holding on to something: local unit coords (same frame as the body, before tilt/facing)
    var gripL = false; var gLX = 0f; var gLY = 0f
    var gripR = false; var gRX = 0f; var gRY = 0f
    var gripFront = 0        // -1/1: that gripping arm stays in front of the body (the near arm on a climb)
    var dangle = 0f          // 0..1 legs hang loose (hanging, floating, falling)
    var legSwing = 0f        // sideways lag of dangling legs (units)
    var splay = 0f           // 0..1 animals: legs spread out like a little parachute (falling)
    var headLevel = 0f       // 0..1 animals: the head stays level whatever the body does (walking up a wall)
    var fly = 0f             // 0..1 winged animals: in the air, legs tucked, wings out
    var flap = 0f            // wing beat phase (radians)
    var flapAmt = 0f         // 0 glide (wings held out) .. 1 full beats
    var gift = 0f            // 0..1 a creature's gift showing (thunder, blink, frost...)
    var ghost = 0f           // 0..1 see-through: the fill fades, a dotted outline stays (Vanish)
    var stone = 0f           // 0..1 turned to a grey pebble statue (Stone)
    var shape = 0            // Shapeshift: 0 itself, 1 a bread loaf, 2 a teapot, 3 a cloud
    var wind = 0f            // capes & scarves trail this way (local x, -1..1)
    var windUp = 0f          // 0..1 capes lift (flying, falling)

    fun reset() {
        squash = 0f; tilt = 0f; pivotY = 0f; lift = 0f; lookX = 0f; lookY = 0f
        eyes = Eyes.OPEN; mouth = Mouth.SMILE; talk = 0f; blink = 0f
        armL = 18f; armR = 18f; armLenL = 0f; armLenR = 0f
        walk = 0f; walkAmt = 0f; legsHidden = false; earDroop = 0f; earWiggle = 0f
        tail = 0f; blush = 0.7f; facing = 1f
        prop = Prop.NONE; propIcon = null; propText = null; propTint = 0
        hat = null; alpha = 1f; holding = false; shiver = 0f; sweat = 0f; dirt = 0f; chub = 0f
        gripL = false; gripR = false; gripFront = 0; dangle = 0f; legSwing = 0f; wind = 0f; windUp = 0f
        splay = 0f; headLevel = 0f; fly = 0f; flap = 0f; flapAmt = 0f; gift = 0f; ghost = 0f; stone = 0f; shape = 0
    }

    fun copyFrom(o: Pose) {
        squash = o.squash; tilt = o.tilt; pivotY = o.pivotY; lift = o.lift; lookX = o.lookX; lookY = o.lookY
        eyes = o.eyes; mouth = o.mouth; talk = o.talk; blink = o.blink; armL = o.armL; armR = o.armR
        armLenL = o.armLenL; armLenR = o.armLenR; walk = o.walk; walkAmt = o.walkAmt
        legsHidden = o.legsHidden; earDroop = o.earDroop; earWiggle = o.earWiggle; tail = o.tail
        blush = o.blush; facing = o.facing; prop = o.prop; propIcon = o.propIcon; propText = o.propText
        propTint = o.propTint; hat = o.hat; alpha = o.alpha; holding = o.holding; shiver = o.shiver; sweat = o.sweat
        dirt = o.dirt; chub = o.chub
        gripL = o.gripL; gLX = o.gLX; gLY = o.gLY; gripR = o.gripR; gRX = o.gRX; gRY = o.gRY
        gripFront = o.gripFront; dangle = o.dangle; legSwing = o.legSwing; wind = o.wind; windUp = o.windUp
        splay = o.splay; headLevel = o.headLevel; fly = o.fly; flap = o.flap; flapAmt = o.flapAmt; gift = o.gift; ghost = o.ghost; stone = o.stone; shape = o.shape
    }
}

object Colors {
    fun a(c: Int) = (c ushr 24) and 0xFF
    fun r(c: Int) = (c shr 16) and 0xFF
    fun g(c: Int) = (c shr 8) and 0xFF
    fun b(c: Int) = c and 0xFF
    fun argb(a: Int, r: Int, g: Int, b: Int) =
        (a.coerceIn(0, 255) shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)

    fun mix(c1: Int, c2: Int, t: Float): Int {
        val u = 1f - t
        return argb(
            (a(c1) * u + a(c2) * t).toInt(), (r(c1) * u + r(c2) * t).toInt(),
            (g(c1) * u + g(c2) * t).toInt(), (b(c1) * u + b(c2) * t).toInt(),
        )
    }

    fun darken(c: Int, t: Float) = mix(c, argb(a(c), 0x2B, 0x22, 0x35), t)
    fun lighten(c: Int, t: Float) = mix(c, argb(a(c), 255, 255, 255), t)
    fun alpha(c: Int, f: Float) = argb((a(c) * f).toInt(), r(c), g(c), b(c))
    fun luminance(c: Int) = (0.299f * r(c) + 0.587f * g(c) + 0.114f * b(c)) / 255f
}
