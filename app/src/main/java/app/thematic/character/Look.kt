package app.thematic.character

import android.graphics.Bitmap

enum class Species(val label: String) {
    CAT("Cat"), BUNNY("Bunny"), BEAR("Bear"), FROG("Frog"), GHOST("Ghost"), BLOB("Slime"),
    DINO("Dino"), PENGUIN("Penguin"), FOX("Fox"), AXOLOTL("Axolotl"), CHICK("Chick"),
}

enum class ArtStyle(val label: String, val blurb: String) {
    STICKER("Sticker", "Bold outline, die-cut border"),
    LINE("Line art", "Soft ink lines, pastel fill"),
    SOFT("Soft", "No outlines, plush shading"),
    PIXEL("Pixel", "Crunchy 8-bit pixels"),
}

enum class Marking { NONE, BELLY, PANDA, TABBY, SOCKS, SPOTS, MUZZLE, TUXEDO }

enum class Hat { NONE, BOW, NIGHTCAP, CROWN, PARTY, HEADPHONES, LEAF, FLOWER, GOGGLES, BEANIE }

enum class Eyes { OPEN, SPARKLE, HAPPY, CLOSED, WIDE, DIZZY, X, HEART, STAR, SAD, TIRED, WINK, ANGRY, DOT }

enum class Mouth { SMILE, CAT, OPEN, BIG, FLAT, FROWN, WAVY, NOM, TONGUE, YAWN, NONE }

/** Things a character can hold in its paws. */
enum class Prop {
    NONE, CAMERA, LETTER, HEART, POPCORN, PLUG, BATTERY, BINOCULARS, PHONE, CONTROLLER, BAG,
    COFFEE, BOOK, MAGNIFIER, PENCIL, FISH, CARROT, COOKIE, ONIGIRI, STRAWBERRY, ICECREAM,
    YARN, SIGN, SPARKLE, MUSIC, MAP, CALENDAR, WRENCH, COIN, PAINT, ALARM, UMBRELLA, FLAG,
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
)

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

    fun reset() {
        squash = 0f; tilt = 0f; pivotY = 0f; lift = 0f; lookX = 0f; lookY = 0f
        eyes = Eyes.OPEN; mouth = Mouth.SMILE; blink = 0f
        armL = 18f; armR = 18f; armLenL = 0f; armLenR = 0f
        walk = 0f; walkAmt = 0f; legsHidden = false; earDroop = 0f; earWiggle = 0f
        tail = 0f; blush = 0.7f; facing = 1f
        prop = Prop.NONE; propIcon = null; propText = null; propTint = 0
        hat = null; alpha = 1f; holding = false; shiver = 0f; sweat = 0f; dirt = 0f; chub = 0f
    }

    fun copyFrom(o: Pose) {
        squash = o.squash; tilt = o.tilt; pivotY = o.pivotY; lift = o.lift; lookX = o.lookX; lookY = o.lookY
        eyes = o.eyes; mouth = o.mouth; blink = o.blink; armL = o.armL; armR = o.armR
        armLenL = o.armLenL; armLenR = o.armLenR; walk = o.walk; walkAmt = o.walkAmt
        legsHidden = o.legsHidden; earDroop = o.earDroop; earWiggle = o.earWiggle; tail = o.tail
        blush = o.blush; facing = o.facing; prop = o.prop; propIcon = o.propIcon; propText = o.propText
        propTint = o.propTint; hat = o.hat; alpha = o.alpha; holding = o.holding; shiver = o.shiver; sweat = o.sweat
        dirt = o.dirt; chub = o.chub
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
