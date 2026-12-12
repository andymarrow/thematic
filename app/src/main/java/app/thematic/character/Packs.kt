package app.thematic.character

/** Where on the phone a character likes to hang out. */
enum class Spot(val label: String, val emoji: String, val blurb: String) {
    BATTERY("Battery", "🔋", "Hangs off your battery icon"),
    CLOCK("Clock", "🕒", "Naps on top of the clock"),
    SIGNAL("Signal", "📶", "Swings from the Wi-Fi & signal bars"),
    NOTIFICATIONS("Notifications", "🔔", "Delivers every new notification"),
    CAMERA("Camera hole", "📷", "Plays with the front camera cut-out"),
    APPS("App icons", "📱", "Sits on your apps on the home screen"),
    ROAM("Free roam", "🐾", "Wanders, climbs walls, explores"),
}

enum class Personality(val label: String) {
    PLAYFUL("Playful"), SLEEPY("Sleepy"), CURIOUS("Curious"), SHY("Shy"), ENERGETIC("Hyper"), GRUMPY("Grumpy"), SWEET("Sweet"),
}

data class Member(
    val id: String,
    val name: String,
    val look: Look,
    val spot: Spot,
    val personality: Personality,
    val bio: String,
)

data class Pack(
    val id: String,
    val name: String,
    val tagline: String,
    val color: Int,       // card colour
    val ink: Int,         // text colour on the card
    val glow: Int,        // accent used for buttons / particles
    val style: ArtStyle,
    val members: List<Member>,
    val isNew: Boolean = false,
)

object Packs {
    private const val INK = 0xFF2B2235.toInt()
    private const val PINK = 0xFFFF9DB0.toInt()

    private fun m(
        pack: String, name: String, species: Species, body: Long, accent: Long, spot: Spot, p: Personality, bio: String,
        style: ArtStyle, mark: Long = accent, marking: Marking = Marking.NONE, eye: Long = INK.toLong() and 0xFFFFFFFFL,
        faceInk: Long? = null, cheek: Long = 0xFFFF8FA3, hat: Hat = Hat.NONE, hatColor: Long = 0xFFFF6B8B,
        outline: Long = INK.toLong() and 0xFFFFFFFFL,
    ) = Member(
        id = "$pack.${name.lowercase()}",
        name = name,
        look = Look(
            species = species, body = body.toInt(), accent = accent.toInt(), mark = mark.toInt(), marking = marking,
            style = style, outline = outline.toInt(), eye = eye.toInt(), faceInk = (faceInk ?: outline).toInt(),
            cheek = cheek.toInt(), hat = hat, hatColor = hatColor.toInt(),
        ),
        spot = spot, personality = p, bio = bio,
    )

    val all: List<Pack> = listOf(
        Pack(
            "midnight", "Midnight Mews", "Four cats who think your phone is a cardboard box.",
            0xFF2E2A47.toInt(), 0xFFFFF6EC.toInt(), 0xFFFFD35C.toInt(), ArtStyle.STICKER,
            listOf(
                m("midnight", "Mochi", Species.CAT, 0xFF2B2B38, 0xFFFF9DB0, Spot.BATTERY, Personality.PLAYFUL,
                    "Hangs off your battery like it's a branch. Panics at 15%.", ArtStyle.STICKER,
                    eye = 0xFFFFD35C, faceInk = 0xFFFFC2CF, cheek = 0xFFFF7A9A),
                m("midnight", "Sesame", Species.CAT, 0xFFA3A3B8, 0xFFFFB8C8, Spot.CLOCK, Personality.SLEEPY,
                    "Sleeps on the clock. Wakes up exactly on the hour.", ArtStyle.STICKER,
                    mark = 0xFF6E6E88, marking = Marking.TABBY),
                m("midnight", "Tofu", Species.CAT, 0xFFFFFBF5, 0xFFFFB8C8, Spot.NOTIFICATIONS, Personality.CURIOUS,
                    "Brings you every notification. Personally.", ArtStyle.STICKER,
                    mark = 0xFFFFFFFF, marking = Marking.NONE, hat = Hat.BOW, hatColor = 0xFFFF6B8B),
                m("midnight", "Ginger", Species.CAT, 0xFFFFA45B, 0xFFFFD3B0, Spot.APPS, Personality.ENERGETIC,
                    "Sits on top of whatever app you open next.", ArtStyle.STICKER,
                    mark = 0xFFE07B39, marking = Marking.TABBY),
            ),
        ),
        Pack(
            "bakery", "Bunny Bakery", "Soft little loaves with ears. Freshly baked daily.",
            0xFFFFD9C7.toInt(), INK, 0xFFFF7A9A.toInt(), ArtStyle.LINE,
            listOf(
                m("bakery", "Puff", Species.BUNNY, 0xFFFFFFFF, 0xFFFFC9D6, Spot.SIGNAL, Personality.SWEET,
                    "Swings on your Wi-Fi bars. Gets dizzy when signal drops.", ArtStyle.LINE, eye = 0xFF5B4636),
                m("bakery", "Momo", Species.BUNNY, 0xFFFFD6E0, 0xFFFF9DB0, Spot.CLOCK, Personality.SLEEPY,
                    "Naps on the clock. Snores in tiny z's.", ArtStyle.LINE, eye = 0xFF5B4636),
                m("bakery", "Bao", Species.BUNNY, 0xFFF7E6C8, 0xFFFFC9A8, Spot.APPS, Personality.PLAYFUL,
                    "Hops from app to app on your home screen.", ArtStyle.LINE, eye = 0xFF5B4636,
                    hat = Hat.FLOWER, hatColor = 0xFFFF9DB0),
                m("bakery", "Latte", Species.BUNNY, 0xFFD9B391, 0xFFFFD3B8, Spot.BATTERY, Personality.SHY,
                    "Hugs the battery. Gets sleepy when it does.", ArtStyle.LINE, eye = 0xFF5B4636),
            ),
            isNew = true,
        ),
        Pack(
            "pond", "Pond Party", "Ribbit. Splash. Peep. A whole pond on your status bar.",
            0xFF9BD77A.toInt(), INK, 0xFF2F8F5B.toInt(), ArtStyle.STICKER,
            listOf(
                m("pond", "Lily", Species.FROG, 0xFF7CCB5B, 0xFFDDF5C4, Spot.BATTERY, Personality.PLAYFUL,
                    "Clings to the battery with sticky frog hands.", ArtStyle.STICKER, hat = Hat.LEAF),
                m("pond", "Peachy", Species.AXOLOTL, 0xFFFFC2D4, 0xFFFF7FA6, Spot.APPS, Personality.SWEET,
                    "Smiles at every app you open. Every single one.", ArtStyle.STICKER),
                m("pond", "Sunny", Species.CHICK, 0xFFFFD84D, 0xFFFFF1A8, Spot.NOTIFICATIONS, Personality.ENERGETIC,
                    "Chirps when your notifications arrive.", ArtStyle.STICKER),
                m("pond", "Moss", Species.FROG, 0xFF5BAE6E, 0xFFCDEFC0, Spot.ROAM, Personality.CURIOUS,
                    "Hops along the bottom of your screen.", ArtStyle.STICKER),
            ),
        ),
        Pack(
            "bears", "Cozy Bears", "Warm, round and extremely huggable.",
            0xFFF0C08E.toInt(), INK, 0xFFA9744F.toInt(), ArtStyle.SOFT,
            listOf(
                m("bears", "Cocoa", Species.BEAR, 0xFFB07C55, 0xFFE8C8A6, Spot.CLOCK, Personality.SLEEPY,
                    "Hibernates on your clock from 11pm.", ArtStyle.SOFT, mark = 0xFFE8C8A6, marking = Marking.MUZZLE),
                m("bears", "Bamboo", Species.BEAR, 0xFFFAF8F3, 0xFFFFC9D6, Spot.BATTERY, Personality.PLAYFUL,
                    "A panda who treats the battery like a bamboo stalk.", ArtStyle.SOFT,
                    mark = 0xFF2E2E3A, marking = Marking.PANDA),
                m("bears", "Honey", Species.BEAR, 0xFFF2C46B, 0xFFFFE3A8, Spot.APPS, Personality.SWEET,
                    "Sits on top of your favourite apps.", ArtStyle.SOFT, mark = 0xFFFFE9BE, marking = Marking.BELLY),
                m("bears", "Snow", Species.BEAR, 0xFFF4F7FA, 0xFFD7E6F5, Spot.SIGNAL, Personality.SHY,
                    "Hangs from your signal bars. Shivers when Wi-Fi is cold.", ArtStyle.SOFT,
                    hat = Hat.BEANIE, hatColor = 0xFF7FB2FF),
            ),
        ),
        Pack(
            "spooky", "Spooky Cuties", "Ghosts and slimes who only want to be friends.",
            0xFFB7A4F2.toInt(), INK, 0xFF6C4FD9.toInt(), ArtStyle.SOFT,
            listOf(
                m("spooky", "Boo", Species.GHOST, 0xFFF8F6FF, 0xFFE3DDFF, Spot.CAMERA, Personality.CURIOUS,
                    "Floats around your camera hole like it's a full moon.", ArtStyle.SOFT),
                m("spooky", "Gloop", Species.BLOB, 0xFF9C7BF0, 0xFFC7B5FF, Spot.ROAM, Personality.PLAYFUL,
                    "A slime that oozes along the bottom of your screen.", ArtStyle.SOFT),
                m("spooky", "Minty", Species.GHOST, 0xFFC9F2E4, 0xFFA8E6CF, Spot.NOTIFICATIONS, Personality.SHY,
                    "Peeks out when you get a message.", ArtStyle.SOFT, hat = Hat.BOW, hatColor = 0xFF9C7BF0),
                m("spooky", "Jelly", Species.BLOB, 0xFF7FD6F0, 0xFFB8EBF8, Spot.APPS, Personality.SWEET,
                    "Wobbles on top of your apps.", ArtStyle.SOFT),
            ),
        ),
        Pack(
            "dino", "Dino Daycare", "Tiny dinosaurs. Big feelings. Zero extinction.",
            0xFF7FD8B5.toInt(), INK, 0xFF1F8A66.toInt(), ArtStyle.STICKER,
            listOf(
                m("dino", "Rex", Species.DINO, 0xFF7ED37F, 0xFFD9F5C4, Spot.BATTERY, Personality.ENERGETIC,
                    "Roars when you plug in your charger.", ArtStyle.STICKER),
                m("dino", "Pip", Species.DINO, 0xFF8FC9FF, 0xFFDDEEFF, Spot.SIGNAL, Personality.CURIOUS,
                    "Climbs your signal bars to find better Wi-Fi.", ArtStyle.STICKER),
                m("dino", "Rosie", Species.DINO, 0xFFFF9EC4, 0xFFFFE0EC, Spot.APPS, Personality.SWEET,
                    "Guards your home screen apps.", ArtStyle.STICKER, hat = Hat.BOW, hatColor = 0xFFFFC93C),
                m("dino", "Sol", Species.DINO, 0xFFFFC85C, 0xFFFFEDC2, Spot.ROAM, Personality.PLAYFUL,
                    "Stomps around and climbs your screen edges.", ArtStyle.STICKER),
            ),
        ),
        Pack(
            "arctic", "Arctic Crew", "Chill friends from the top of the world.",
            0xFFAED9F2.toInt(), INK, 0xFF2E6FB0.toInt(), ArtStyle.LINE,
            listOf(
                m("arctic", "Waddle", Species.PENGUIN, 0xFF4A5675, 0xFFFFFFFF, Spot.CLOCK, Personality.CURIOUS,
                    "Waddles back and forth along your clock.", ArtStyle.LINE, eye = 0xFF2B2235),
                m("arctic", "Pebble", Species.PENGUIN, 0xFF7C8AA6, 0xFFFFFFFF, Spot.BATTERY, Personality.SLEEPY,
                    "Hangs off the battery. Very chill about it.", ArtStyle.LINE, hat = Hat.BEANIE, hatColor = 0xFFFF6B8B),
                m("arctic", "Flurry", Species.FOX, 0xFFF6F9FC, 0xFFD7E6F5, Spot.APPS, Personality.SHY,
                    "An arctic fox who naps on your app icons.", ArtStyle.LINE),
                m("arctic", "Frost", Species.BEAR, 0xFFFFFFFF, 0xFFD7E6F5, Spot.NOTIFICATIONS, Personality.SWEET,
                    "Brings messages wrapped in snow.", ArtStyle.LINE),
            ),
        ),
        Pack(
            "bits", "Bit Buddies", "8-bit friends who run on pure nostalgia.",
            0xFF22203A.toInt(), 0xFFF5F1FF.toInt(), 0xFF7CFFB2.toInt(), ArtStyle.PIXEL,
            listOf(
                m("bits", "Byte", Species.CAT, 0xFFFFB25B, 0xFFFFE0C2, Spot.BATTERY, Personality.PLAYFUL,
                    "A pixel cat living off your battery percentage.", ArtStyle.PIXEL,
                    mark = 0xFFE0782F, marking = Marking.TABBY),
                m("bits", "Glitch", Species.GHOST, 0xFFE9E4FF, 0xFFC9BFFF, Spot.CLOCK, Personality.CURIOUS,
                    "Haunts your clock in glorious 8-bit.", ArtStyle.PIXEL),
                m("bits", "Hop", Species.FROG, 0xFF63D471, 0xFFC9F7C6, Spot.SIGNAL, Personality.ENERGETIC,
                    "Jumps between your signal bars.", ArtStyle.PIXEL),
                m("bits", "Gel", Species.BLOB, 0xFF5BC0FF, 0xFFBFE8FF, Spot.APPS, Personality.SWEET,
                    "Bounces from icon to icon.", ArtStyle.PIXEL),
            ),
            isNew = true,
        ),
        Pack(
            "foxden", "Fox Den", "Fluffy tails, mischievous grins.",
            0xFFFFB074.toInt(), INK, 0xFFD9541E.toInt(), ArtStyle.SOFT,
            listOf(
                m("foxden", "Maple", Species.FOX, 0xFFFF8A3D, 0xFFFFF1E6, Spot.BATTERY, Personality.PLAYFUL,
                    "Swings from your battery by her fluffy paws.", ArtStyle.SOFT, mark = 0xFFFFF4EA, marking = Marking.MUZZLE),
                m("foxden", "Ember", Species.FOX, 0xFFE8622C, 0xFFFFE6D6, Spot.NOTIFICATIONS, Personality.ENERGETIC,
                    "First to every notification. Every time.", ArtStyle.SOFT, mark = 0xFFFFF4EA, marking = Marking.TUXEDO),
                m("foxden", "Sandy", Species.FOX, 0xFFF2D3A0, 0xFFFFF4E0, Spot.CLOCK, Personality.SLEEPY,
                    "A fennec fox who curls up on the clock.", ArtStyle.SOFT),
                m("foxden", "Clover", Species.BUNNY, 0xFFE9DCCB, 0xFFFFC9D6, Spot.APPS, Personality.SHY,
                    "The fox's best friend. Hides behind app icons.", ArtStyle.SOFT, hat = Hat.FLOWER, hatColor = 0xFFFFD84D),
            ),
        ),
    )

    fun byId(id: String) = all.firstOrNull { it.id == id }
    fun member(id: String): Member? = all.firstNotNullOfOrNull { p -> p.members.firstOrNull { it.id == id } }
    val allMembers: List<Member> get() = all.flatMap { it.members }
}
