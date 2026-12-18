package app.thematic.character

/** Where on the phone a character likes to hang out. */
/**
 * Where a character lives. On Windows the same places have their PC names: the tray's icons are sat on rather than
 * hung from, the app icons are the taskbar's, and with no camera on a PC's screen the camera one has the Start button.
 */
enum class Spot(
    private val phoneLabel: String, private val phoneEmoji: String, private val phoneBlurb: String,
    private val pc: Triple<String, String, String>? = null,
) {
    BATTERY("Battery", "🔋", "Hangs off your battery icon", Triple("Battery", "🔋", "Sits on your battery icon")),
    CLOCK("Clock", "🕒", "Naps on top of the clock"),
    SIGNAL("Signal", "📶", "Swings from the Wi-Fi & signal bars", Triple("Wi-Fi", "📶", "Sits on the Wi-Fi icon")),
    NOTIFICATIONS("Notifications", "🔔", "Delivers every new notification"),
    CAMERA("Camera hole", "📷", "Plays with the front camera cut-out", Triple("Start button", "🏁", "Keeps the Start button company")),
    APPS("App icons", "📱", "Sits on your apps on the home screen", Triple("Taskbar apps", "📌", "Sits on your apps on the taskbar")),
    ROAM("Free roam", "🐾", "Wanders, climbs walls, explores"),
    ;

    // a PC's words (Windows', or Linux' own way of saying them); a Linux menu button is no Start flag
    val label: String get() = if (app.thematic.ui.IS_PC && pc != null) app.thematic.ui.onMac(phoneLabel, phoneLabel, pc.first) else phoneLabel
    val emoji: String get() = if (app.thematic.ui.IS_LINUX && this == CAMERA) "🔘" else if (app.thematic.ui.IS_PC && pc != null) pc.second else phoneEmoji
    val blurb: String get() = if (app.thematic.ui.IS_PC && pc != null) app.thematic.ui.onMac(phoneBlurb, phoneBlurb, pc.third) else phoneBlurb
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
    private fun w(wear: Wear, color: Long, color2: Long = color, color3: Long = color2) = Worn(wear, color.toInt(), color2.toInt(), color3.toInt())

    // skin tones for the little people
    private const val SKIN1 = 0xFFFFDCC2
    private const val SKIN2 = 0xFFF1C08E
    private const val SKIN3 = 0xFFC88A5A
    private const val SKIN4 = 0xFF8D5A3B

    private fun m(
        pack: String, name: String, species: Species, body: Long, accent: Long, spot: Spot, p: Personality, bio: String,
        style: ArtStyle, mark: Long = accent, marking: Marking = Marking.NONE, eye: Long = INK.toLong() and 0xFFFFFFFFL,
        faceInk: Long? = null, cheek: Long = 0xFFFF8FA3, hat: Hat = Hat.NONE, hatColor: Long = 0xFFFF6B8B,
        outline: Long = INK.toLong() and 0xFFFFFFFFL,
        hair: Hair = Hair.NONE, hairColor: Long = 0xFF3B2A22, wear: List<Worn> = emptyList(),
    ) = Member(
        id = "$pack.${name.lowercase()}",
        name = name,
        look = Look(
            species = species, body = body.toInt(), accent = accent.toInt(), mark = mark.toInt(), marking = marking,
            style = style, outline = outline.toInt(), eye = eye.toInt(), faceInk = (faceInk ?: outline).toInt(),
            cheek = cheek.toInt(), hat = hat, hatColor = hatColor.toInt(),
            hair = hair, hairColor = hairColor.toInt(), wear = wear,
        ),
        spot = spot, personality = p, bio = bio,
    )


    /** A real animal from the breed book. */
    private fun a(pack: String, name: String, breed: Breed, spot: Spot, p: Personality, bio: String, style: ArtStyle) = Member(
        id = "$pack.${name.lowercase().replace(" ", "")}",
        name = name,
        look = Look(
            species = when (breed.kind) {
                Kind.CAT -> Species.CAT; Kind.DOG -> Species.DOG; Kind.CAPYBARA -> Species.CAPYBARA
                Kind.RED_PANDA -> Species.RED_PANDA; Kind.HAMSTER -> Species.HAMSTER; Kind.OTTER -> Species.OTTER
                Kind.BUNNY -> Species.BUNNY
            },
            body = breed.base, accent = breed.light, mark = breed.dark, style = style, breed = breed,
            outline = 0xFF3B2A26.toInt(), eye = 0xFF221C26.toInt(), faceInk = 0xFF221C26.toInt(),
        ),
        spot = spot, personality = p, bio = bio,
    )

    // ------------------------------------------------------------------ v0.7: real animals
    private val v07: List<Pack> = listOf(
        Pack(
            "catcafe", "Cat Café", "Four regulars who own the place.",
            0xFFF3DFC8.toInt(), INK, 0xFFD9772B.toInt(), ArtStyle.STICKER,
            listOf(
                a("catcafe", "Biscuit", BreedBook.gingerTabby, Spot.BATTERY, Personality.SLEEPY,
                    "Loafs on your battery to keep it warm.", ArtStyle.STICKER),
                a("catcafe", "Socks", BreedBook.tuxedo, Spot.CLOCK, Personality.CURIOUS,
                    "Dressed for dinner. Every dinner.", ArtStyle.STICKER),
                a("catcafe", "Patches", BreedBook.calico, Spot.NOTIFICATIONS, Personality.PLAYFUL,
                    "Knocks your notifications off the top. On purpose.", ArtStyle.STICKER),
                a("catcafe", "Pepper", BreedBook.blackCat, Spot.CAMERA, Personality.SHY,
                    "Stares into the camera hole like it owes her treats.", ArtStyle.STICKER),
            ),
            isNew = true,
        ),
        Pack(
            "goodboys", "Good Boys", "Who's a good boy? All of them.",
            0xFFF6E2B4.toInt(), INK, 0xFFC98A2E.toInt(), ArtStyle.STICKER,
            listOf(
                a("goodboys", "Sunny", BreedBook.golden, Spot.NOTIFICATIONS, Personality.SWEET,
                    "Brings you every message like it's a stick.", ArtStyle.STICKER),
                a("goodboys", "Blue", BreedBook.husky, Spot.CLOCK, Personality.ENERGETIC,
                    "Very dramatic about bedtime. Talks back.", ArtStyle.STICKER),
                a("goodboys", "Pip", BreedBook.borderCollie, Spot.APPS, Personality.CURIOUS,
                    "Herds your apps into neat little rows.", ArtStyle.STICKER),
                a("goodboys", "Marshmallow", BreedBook.samoyed, Spot.BATTERY, Personality.PLAYFUL,
                    "A cloud that smiles. Sheds on everything.", ArtStyle.STICKER),
            ),
            isNew = true,
        ),
        Pack(
            "fancycats", "Fancy Cats", "Fluffy, fussy and fabulous.",
            0xFFE9DDEA.toInt(), INK, 0xFF8E6BA8.toInt(), ArtStyle.SOFT,
            listOf(
                a("fancycats", "Pearl", BreedBook.persian, Spot.CLOCK, Personality.SLEEPY,
                    "Naps on the clock. Do not disturb before noon.", ArtStyle.SOFT),
                a("fancycats", "Miso", BreedBook.siamese, Spot.NOTIFICATIONS, Personality.ENERGETIC,
                    "Has something to say about every message.", ArtStyle.SOFT),
                a("fancycats", "Cloud", BreedBook.ragdoll, Spot.APPS, Personality.SWEET,
                    "Goes floppy the second you pick her up.", ArtStyle.SOFT),
                a("fancycats", "Bao", BreedBook.scottishFold, Spot.SIGNAL, Personality.SHY,
                    "Folds her ears and hides behind your signal bars.", ArtStyle.SOFT),
            ),
            isNew = true,
        ),
        Pack(
            "smoldogs", "Smol Dogs", "Tiny legs, enormous opinions.",
            0xFFF7D9CF.toInt(), INK, 0xFFD0674A.toInt(), ArtStyle.STICKER,
            listOf(
                a("smoldogs", "Waffles", BreedBook.pug, Spot.CLOCK, Personality.SLEEPY,
                    "Snores on the clock. Loudly.", ArtStyle.STICKER),
                a("smoldogs", "Bean", BreedBook.frenchie, Spot.SIGNAL, Personality.PLAYFUL,
                    "Those ears pick up every bar of signal.", ArtStyle.STICKER),
                a("smoldogs", "Pom Pom", BreedBook.pomeranian, Spot.NOTIFICATIONS, Personality.ENERGETIC,
                    "Yaps at every notification. Every single one.", ArtStyle.STICKER),
                a("smoldogs", "Frank", BreedBook.dachshund, Spot.ROAM, Personality.CURIOUS,
                    "The longest walk across your screen.", ArtStyle.STICKER),
            ),
            isNew = true,
        ),
        Pack(
            "chillclub", "Chill Club", "No stress. Only vibes.",
            0xFFDCE8D2.toInt(), INK, 0xFF6E9A5B.toInt(), ArtStyle.SOFT,
            listOf(
                a("chillclub", "Momo", BreedBook.capybara, Spot.BATTERY, Personality.SLEEPY,
                    "Has never been in a hurry. Never will be.", ArtStyle.SOFT),
                a("chillclub", "Ember", BreedBook.redPanda, Spot.SIGNAL, Personality.PLAYFUL,
                    "Climbs your signal bars for the view.", ArtStyle.SOFT),
                a("chillclub", "Shelly", BreedBook.otter, Spot.APPS, Personality.SWEET,
                    "Holds paws with whoever sits next to her.", ArtStyle.SOFT),
                a("chillclub", "Mochi Jr", BreedBook.babyCapybara, Spot.CLOCK, Personality.SHY,
                    "Small, round and right behind Momo.", ArtStyle.SOFT),
            ),
            isNew = true,
        ),
        Pack(
            "parkpals", "Park Pals", "Meet you at the park after school.",
            0xFFD5E4EE.toInt(), INK, 0xFF4F7FA6.toInt(), ArtStyle.STICKER,
            listOf(
                a("parkpals", "Yuzu", BreedBook.shiba, Spot.CAMERA, Personality.GRUMPY,
                    "Side-eyes your camera. Will not be photographed.", ArtStyle.STICKER),
                a("parkpals", "Toast", BreedBook.corgi, Spot.APPS, Personality.PLAYFUL,
                    "Bounces from app to app on tiny legs.", ArtStyle.STICKER),
                a("parkpals", "Scout", BreedBook.beagle, Spot.ROAM, Personality.CURIOUS,
                    "Nose down, sniffing out every corner.", ArtStyle.STICKER),
                a("parkpals", "Daisy", BreedBook.cavalier, Spot.BATTERY, Personality.SWEET,
                    "A lap dog. Your battery is her lap.", ArtStyle.STICKER),
            ),
            isNew = true,
        ),
        Pack(
            "bigfluffs", "Big Fluffs", "Big, bold and very soft. Mostly.",
            0xFFE6DCCB.toInt(), INK, 0xFF7A5A3A.toInt(), ArtStyle.LINE,
            listOf(
                a("bigfluffs", "Moose", BreedBook.maineCoon, Spot.APPS, Personality.SWEET,
                    "Huge, gentle and always in the way.", ArtStyle.LINE),
                a("bigfluffs", "Earl Grey", BreedBook.british, Spot.BATTERY, Personality.GRUMPY,
                    "Unimpressed by everything. Secretly loves you.", ArtStyle.LINE),
                a("bigfluffs", "Noodle", BreedBook.sphynx, Spot.CAMERA, Personality.CURIOUS,
                    "No fur, all feelings. Loves a warm phone.", ArtStyle.LINE),
                a("bigfluffs", "Ziggy", BreedBook.bengal, Spot.ROAM, Personality.ENERGETIC,
                    "Zooms across your apps at 3am.", ArtStyle.LINE),
            ),
            isNew = true,
        ),
        Pack(
            "pocketpets", "Pocket Pets", "Small enough to fit in your pocket.",
            0xFFF6E6D8.toInt(), INK, 0xFFC9895A.toInt(), ArtStyle.STICKER,
            listOf(
                a("pocketpets", "Peanut", BreedBook.hamster, Spot.BATTERY, Personality.ENERGETIC,
                    "Runs laps on your battery to charge it.", ArtStyle.STICKER),
                a("pocketpets", "Snowball", BreedBook.dwarfHamster, Spot.CLOCK, Personality.SLEEPY,
                    "Stuffs her cheeks, then naps it off.", ArtStyle.STICKER),
                a("pocketpets", "Clover", BreedBook.lopBunny, Spot.APPS, Personality.SHY,
                    "Hops between your apps when nobody's looking.", ArtStyle.STICKER),
                a("pocketpets", "Pudding", BreedBook.whiteLop, Spot.NOTIFICATIONS, Personality.SWEET,
                    "Wiggles her nose at every new message.", ArtStyle.STICKER),
            ),
            isNew = true,
        ),
    )

    // ------------------------------------------------------------------ v0.5
    // Original archetypes only: made-up kits and names, nobody real, no franchise looks.
    private const val BOOTS = 0xFF2B2235
    private const val WHITE_COTTON = 0xFFFBF8F1
    private const val TIBEB_GREEN = 0xFF3F6E4D
    private const val TIBEB_GOLD = 0xFFD1A43F
    private const val TIBEB_RED = 0xFFA5372C
    private const val TIBEB_PURPLE = 0xFF2C295D
    private const val ADEY_ABEBA = 0xFFFEE503

    private val v05: List<Pack> = listOf(
        Pack(
            "habesha", "Habesha Friends", "Coffee, flowers and the warmest hugs, straight from Ethiopia.",
            0xFFF4E3C3.toInt(), INK, 0xFF3F6E4D.toInt(), ArtStyle.STICKER,
            listOf(
                m("habesha", "Selam", Species.PERSON, SKIN3, WHITE_COTTON, Spot.APPS, Personality.SWEET,
                    "Makes buna for the whole squad. Her jebena is always warm.", ArtStyle.STICKER,
                    mark = 0xFF8A5A3B, hair = Hair.LONG, hairColor = 0xFF1E1A1A,
                    wear = listOf(w(Wear.KEMIS, WHITE_COTTON, TIBEB_GREEN, TIBEB_GOLD), w(Wear.NETELA, 0xFFFFFFFF, TIBEB_GREEN, TIBEB_GOLD))),
                m("habesha", "Abel", Species.PERSON, SKIN4, WHITE_COTTON, Spot.BATTERY, Personality.PLAYFUL,
                    "Dances eskista on your battery while it charges. Shoulders first.", ArtStyle.STICKER,
                    mark = 0xFF5B3A29, hair = Hair.CURLY, hairColor = 0xFF1E1A1A,
                    wear = listOf(w(Wear.SHAMMA, 0xFFFFFFFF, TIBEB_RED, TIBEB_GOLD))),
                m("habesha", "Liya", Species.PERSON, SKIN3, WHITE_COTTON, Spot.NOTIFICATIONS, Personality.CURIOUS,
                    "Brings your messages with a bunch of Adey Abeba flowers.", ArtStyle.STICKER,
                    mark = 0xFF8A5A3B, hair = Hair.PIGTAILS, hairColor = 0xFF1E1A1A, hat = Hat.FLOWER_CROWN, hatColor = ADEY_ABEBA,
                    wear = listOf(w(Wear.KEMIS, WHITE_COTTON, TIBEB_PURPLE, TIBEB_GOLD))),
                m("habesha", "Yonas", Species.PERSON, SKIN4, WHITE_COTTON, Spot.CLOCK, Personality.SLEEPY,
                    "Wrapped up in his gabi, dozing on the clock till the coffee's ready.", ArtStyle.STICKER,
                    mark = 0xFF5B3A29, hair = Hair.CURLY, hairColor = 0xFFB9B4AE,
                    wear = listOf(w(Wear.GABI, 0xFFEADAB7))),
            ),
        ),
        Pack(
            "kickabout", "Kickabout FC", "Four tiny footballers who never stop playing.",
            0xFF4CC36F.toInt(), INK, 0xFF1E7B45.toInt(), ArtStyle.STICKER,
            listOf(
                m("kickabout", "Dribbles", Species.PERSON, SKIN2, 0xFF6EC3F4, Spot.ROAM, Personality.PLAYFUL,
                    "Keeps the ball glued to his feet and dribbles round your apps.", ArtStyle.STICKER,
                    mark = BOOTS, hair = Hair.CURLY, hairColor = 0xFF3B2416,
                    wear = listOf(w(Wear.KIT, 0xFF6EC3F4, 0xFF1F2A5A))),
                m("kickabout", "Rocket", Species.PERSON, SKIN3, 0xFFE63946, Spot.BATTERY, Personality.ENERGETIC,
                    "Shoots from anywhere. Celebrates every charge like a cup final.", ArtStyle.STICKER,
                    mark = BOOTS, hair = Hair.SPIKY, hairColor = 0xFF1E1A1A,
                    wear = listOf(w(Wear.KIT, 0xFFE63946, 0xFFFFFFFF))),
                m("kickabout", "Gloves", Species.PERSON, SKIN4, 0xFFC6F432, Spot.NOTIFICATIONS, Personality.SHY,
                    "The keeper. Catches every notification before it lands.", ArtStyle.STICKER,
                    mark = BOOTS, hat = Hat.HEADBAND, hatColor = 0xFF2B2235,
                    wear = listOf(w(Wear.KIT, 0xFFC6F432, 0xFF2B2235), w(Wear.GLOVES, 0xFFFF8A3D))),
                m("kickabout", "Skipper", Species.PERSON, SKIN1, 0xFF7B4FD6, Spot.CLOCK, Personality.SWEET,
                    "The captain. Keeps time and keeps the whole team smiling.", ArtStyle.STICKER,
                    mark = BOOTS, hair = Hair.PIGTAILS, hairColor = 0xFF8A4B2A,
                    wear = listOf(w(Wear.KIT, 0xFF7B4FD6, 0xFFFFC93C))),
            ),
        ),
        Pack(
            "hoops", "Hoop Squad", "Tall dreams, tiny dunks.",
            0xFFFF9F43.toInt(), INK, 0xFFD9541E.toInt(), ArtStyle.STICKER,
            listOf(
                m("hoops", "Dunk", Species.PERSON, SKIN4, 0xFFFF6B35, Spot.SIGNAL, Personality.ENERGETIC,
                    "Hangs off your signal bars like the rim after a big dunk.", ArtStyle.STICKER,
                    mark = 0xFFFFFFFF, hat = Hat.HEADBAND, hatColor = 0xFFFFFFFF,
                    wear = listOf(w(Wear.TANK, 0xFFFF6B35, 0xFF22305C))),
                m("hoops", "Swish", Species.PERSON, SKIN2, 0xFF16B3A6, Spot.APPS, Personality.PLAYFUL,
                    "Spins a ball on one finger on top of your apps.", ArtStyle.STICKER,
                    mark = 0xFFFFFFFF, hair = Hair.BUN, hairColor = 0xFF2A1E1A,
                    wear = listOf(w(Wear.TANK, 0xFF16B3A6, 0xFFFFFFFF))),
                m("hoops", "Alley", Species.PERSON, SKIN3, 0xFFFFD23F, Spot.BATTERY, Personality.CURIOUS,
                    "Always looking for the open pass. And the charger.", ArtStyle.STICKER,
                    mark = 0xFF2B2235, hair = Hair.CURLY, hairColor = 0xFF1E1A1A, hat = Hat.HEADBAND, hatColor = 0xFF5B3FA8,
                    wear = listOf(w(Wear.TANK, 0xFFFFD23F, 0xFF5B3FA8))),
                m("hoops", "Coach", Species.PERSON, SKIN1, 0xFFD7263D, Spot.CLOCK, Personality.GRUMPY,
                    "Watches the clock and shouts \"one more lap!\" on the hour.", ArtStyle.STICKER,
                    mark = 0xFF2B2235, hair = Hair.SPIKY, hairColor = 0xFFB9B4AE,
                    wear = listOf(w(Wear.SWEATER, 0xFFD7263D, 0xFFFFFFFF), w(Wear.GLASSES, 0xFF2B2235))),
            ),
        ),
        Pack(
            "blocks", "Block Buddies", "Snap-together friends made of shiny plastic.",
            0xFF4D8BFF.toInt(), 0xFFFFFFFF.toInt(), 0xFFFFD23F.toInt(), ArtStyle.STICKER,
            listOf(
                m("blocks", "Bolt", Species.BLOCK, 0xFF2F7CF6, 0xFF2F7CF6, Spot.ROAM, Personality.ENERGETIC,
                    "A pocket-sized hero made of bricks. Flies home when he falls.", ArtStyle.STICKER,
                    mark = 0xFF1F2A5A,
                    wear = listOf(w(Wear.CAPE, 0xFFE8434F, 0xFFFFC93C), w(Wear.MASK, 0xFF1F2A5A), w(Wear.EMBLEM_BOLT, 0xFFE8434F, 0xFFFFD23F))),
                m("blocks", "Brick", Species.BLOCK, 0xFFFF8A2A, 0xFFFF8A2A, Spot.BATTERY, Personality.GRUMPY,
                    "Builds you a bigger battery. Grumbles the whole time.", ArtStyle.STICKER,
                    mark = 0xFF5B3A29, hat = Hat.HARDHAT, hatColor = 0xFFFFD23F),
                m("blocks", "Waffle", Species.BLOCK, 0xFFFF8FB8, 0xFFFF8FB8, Spot.APPS, Personality.SWEET,
                    "Flips tiny pancakes on top of your apps.", ArtStyle.STICKER,
                    mark = 0xFFC2456F, hat = Hat.CHEF, hatColor = 0xFFFFFFFF,
                    wear = listOf(w(Wear.APRON, 0xFFFFFFFF, 0xFFFF8FB8))),
                m("blocks", "Beats", Species.BLOCK, 0xFF3DD6A3, 0xFF3DD6A3, Spot.NOTIFICATIONS, Personality.PLAYFUL,
                    "Drops a beat for every notification.", ArtStyle.STICKER,
                    mark = 0xFF1F6B55, hat = Hat.HEADPHONES, hatColor = 0xFF2B2235,
                    wear = listOf(w(Wear.SHADES, 0xFF2B2235))),
            ),
        ),
        Pack(
            "pixeltown", "Pixel Town", "Everyday heroes in crunchy 8-bit.",
            0xFF2B2D42.toInt(), 0xFFF5F1FF.toInt(), 0xFF7CFFB2.toInt(), ArtStyle.PIXEL,
            listOf(
                m("pixeltown", "Boss", Species.PERSON, SKIN1, 0xFF33364A, Spot.CLOCK, Personality.GRUMPY,
                    "Runs a very serious business from your clock. Meetings every hour.", ArtStyle.PIXEL,
                    mark = 0xFF1E1A1A, hair = Hair.BOB, hairColor = 0xFF5B3A29,
                    wear = listOf(w(Wear.SUIT, 0xFF33364A, 0xFF14B8A6))),
                m("pixeltown", "Gran", Species.PERSON, SKIN2, 0xFFB69CE0, Spot.APPS, Personality.SWEET,
                    "Knits on your app icons and has a biscuit for everyone.", ArtStyle.PIXEL,
                    mark = 0xFF6B4A3A, hair = Hair.BUN, hairColor = 0xFFD5D5DD,
                    wear = listOf(w(Wear.SWEATER, 0xFFB69CE0, 0xFFFFFFFF), w(Wear.GLASSES, 0xFF6B4A3A))),
                m("pixeltown", "Sizzle", Species.PERSON, SKIN3, 0xFFF4F4F4, Spot.NOTIFICATIONS, Personality.PLAYFUL,
                    "Serves your notifications hot off the pan.", ArtStyle.PIXEL,
                    mark = 0xFF2B2235, hair = Hair.BOB, hairColor = 0xFF1E1A1A, hat = Hat.CHEF, hatColor = 0xFFFFFFFF,
                    wear = listOf(w(Wear.SCARF, 0xFFD7263D))),
                m("pixeltown", "Astro", Species.PERSON, SKIN4, 0xFFF2F4F8, Spot.CAMERA, Personality.CURIOUS,
                    "Thinks your camera hole is a black hole. Goes exploring daily.", ArtStyle.PIXEL,
                    mark = 0xFFB9C3D3, hat = Hat.SPACE, hatColor = 0xFFF2F4F8,
                    wear = listOf(w(Wear.EMBLEM_STAR, 0xFFFF8A3D, 0xFF27315C))),
            ),
        ),
        Pack(
            "pixelstars", "Pixel Stars", "The most famous faces in 8-bit town.",
            0xFF3B1E54.toInt(), 0xFFFFF0FB.toInt(), 0xFFFF6EC7.toInt(), ArtStyle.PIXEL,
            listOf(
                m("pixelstars", "Diva", Species.PERSON, SKIN2, 0xFFFF7AC6, Spot.APPS, Personality.SWEET,
                    "Sings to every app you open. Encores included.", ArtStyle.PIXEL,
                    mark = 0xFFFFD23F, hair = Hair.LONG, hairColor = 0xFFFF7AC6,
                    wear = listOf(w(Wear.SKIRT, 0xFFFFD23F, 0xFFFF7AC6))),
                m("pixelstars", "Flex", Species.PERSON, SKIN4, 0xFFE8434F, Spot.BATTERY, Personality.PLAYFUL,
                    "Drops a verse every time you plug in.", ArtStyle.PIXEL,
                    mark = 0xFFFFFFFF, hat = Hat.BEANIE, hatColor = 0xFF2B2235,
                    wear = listOf(w(Wear.SHADES, 0xFF1E1A1A), w(Wear.CHAIN, 0xFFFFC93C))),
                m("pixelstars", "Streamz", Species.PERSON, SKIN3, 0xFF22C55E, Spot.NOTIFICATIONS, Personality.ENERGETIC,
                    "Reacts to every notification. Loudly. Chat loves it.", ArtStyle.PIXEL,
                    mark = 0xFF2B2235, hair = Hair.SPIKY, hairColor = 0xFF1E1A1A, hat = Hat.HEADPHONES, hatColor = 0xFF7C3AED),
                m("pixelstars", "General", Species.PERSON, SKIN1, 0xFF4A5A3A, Spot.SIGNAL, Personality.GRUMPY,
                    "Inspects your signal bars every morning. At ease!", ArtStyle.PIXEL,
                    mark = 0xFF1E1A1A, hat = Hat.CAP, hatColor = 0xFF4A5A3A,
                    wear = listOf(w(Wear.MEDALS, 0xFF4A5A3A))),
            ),
        ),
    )

    private val classic: List<Pack> = listOf(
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
            "heroes", "Pocket Heroes", "Tiny capes, big hearts. Saving your battery one percent at a time.",
            0xFF2E3A8C.toInt(), 0xFFFFF6EC.toInt(), 0xFFFFC93C.toInt(), ArtStyle.STICKER,
            listOf(
                m("heroes", "Zap", Species.PERSON, SKIN2, 0xFFE8434F, Spot.BATTERY, Personality.ENERGETIC,
                    "Charges up on your battery. Literally. Flies home when you drop him.", ArtStyle.STICKER,
                    mark = 0xFFFFC93C, hair = Hair.SPIKY, hairColor = 0xFF2B2235,
                    wear = listOf(w(Wear.CAPE, 0xFF27315C), w(Wear.EMBLEM_BOLT, 0xFFE8434F, 0xFFFFC93C))),
                m("heroes", "Nova", Species.PERSON, SKIN4, 0xFF7A5CFF, Spot.NOTIFICATIONS, Personality.PLAYFUL,
                    "Delivers your messages at the speed of light. Mask on, always.", ArtStyle.STICKER,
                    mark = 0xFFFFC93C, hair = Hair.BUN, hairColor = 0xFF2B1D16, cheek = 0xFFE86F8A,
                    wear = listOf(w(Wear.CAPE, 0xFF2EC4B6), w(Wear.MASK, 0xFF2EC4B6), w(Wear.EMBLEM_STAR, 0xFF7A5CFF, 0xFFFFC93C))),
                m("heroes", "Biscuit", Species.BEAR, 0xFFC58B5C, 0xFFE8C8A6, Spot.CLOCK, Personality.SLEEPY,
                    "Captain Biscuit guards the clock. Mostly by napping on it.", ArtStyle.STICKER,
                    mark = 0xFFE8C8A6, marking = Marking.MUZZLE,
                    wear = listOf(w(Wear.CAPE, 0xFFE8434F), w(Wear.MASK, 0xFF27315C))),
                m("heroes", "Shadow", Species.CAT, 0xFF2B2B38, 0xFFFF9DB0, Spot.APPS, Personality.CURIOUS,
                    "Leaps between your apps like rooftops. Heart of gold.", ArtStyle.STICKER,
                    eye = 0xFFFFD35C, faceInk = 0xFFFFC2CF,
                    wear = listOf(w(Wear.CAPE, 0xFF7A5CFF), w(Wear.EMBLEM_HEART, 0xFFFF7AA8, 0xFFFFFFFF))),
            ),
            isNew = false,
        ),
        Pack(
            "court", "Frost & Fable", "Snow royals, a shy knight, and a dragon who's mostly a puppy.",
            0xFFC9D8FF.toInt(), INK, 0xFF7C8CF8.toInt(), ArtStyle.STICKER,
            listOf(
                m("court", "Lumi", Species.PERSON, SKIN1, 0xFFA6D8FF, Spot.CLOCK, Personality.SWEET,
                    "Keeps your clock frosty and perfectly on time.", ArtStyle.STICKER,
                    mark = 0xFFFFFFFF, hair = Hair.BOB, hairColor = 0xFF3B2A4A, hat = Hat.TIARA, hatColor = 0xFF8FD3FF,
                    wear = listOf(w(Wear.SKIRT, 0xFFA6D8FF, 0xFFFFFFFF))),
                m("court", "Rosa", Species.PERSON, SKIN3, 0xFFEB9AD8, Spot.APPS, Personality.PLAYFUL,
                    "Tends your home screen like a rose garden.", ArtStyle.STICKER,
                    mark = 0xFFFFD45C, hair = Hair.CURLY, hairColor = 0xFF3B2416, hat = Hat.ROSES, hatColor = 0xFFFF5C8A,
                    cheek = 0xFFE86F8A, wear = listOf(w(Wear.SKIRT, 0xFFEB9AD8, 0xFFFFD45C))),
                m("court", "Pudding", Species.PERSON, SKIN2, 0xFFC9D1DB, Spot.BATTERY, Personality.SHY,
                    "Sir Pudding. Very brave. Guards your battery from 1%.", ArtStyle.STICKER,
                    mark = 0xFF8A5A3B, hat = Hat.HELMET, hatColor = 0xFFC9D1DB,
                    wear = listOf(w(Wear.CLOAK, 0xFF4A6061), w(Wear.SWORD, 0xFFDDE3EA, 0xFFFFC93C))),
                m("court", "Sprout", Species.DINO, 0xFF8FD6C0, 0xFFDDF5EC, Spot.ROAM, Personality.ENERGETIC,
                    "A baby dragon. Breathes bubbles, not fire.", ArtStyle.STICKER,
                    hat = Hat.CROWN, hatColor = 0xFFFFC93C),
            ),
            isNew = false,
        ),
        Pack(
            "garage", "Tiny Garage", "Beep beep! Little cars that park on your status bar.",
            0xFFFFD35C.toInt(), INK, 0xFFE8434F.toInt(), ArtStyle.STICKER,
            listOf(
                m("garage", "Zoom", Species.CAR, 0xFFE8434F, 0xFFFFFFFF, Spot.BATTERY, Personality.ENERGETIC,
                    "A little racer who refuels on your battery.", ArtStyle.STICKER,
                    mark = 0xFFFFFFFF, marking = Marking.BELLY),
                m("garage", "Beep", Species.CAR, 0xFFFFC93C, 0xFFFFFFFF, Spot.NOTIFICATIONS, Personality.PLAYFUL,
                    "Delivers your notifications door to door.", ArtStyle.STICKER, marking = Marking.TABBY),
                m("garage", "Bubbles", Species.CAR, 0xFF9FE3D0, 0xFFFFFFFF, Spot.CLOCK, Personality.SLEEPY,
                    "A bubble car who naps on the clock with a flower on top.", ArtStyle.STICKER,
                    hat = Hat.FLOWER, hatColor = 0xFFFF9DB0),
                m("garage", "Rumble", Species.CAR, 0xFF5B8DEF, 0xFFFFFFFF, Spot.ROAM, Personality.CURIOUS,
                    "Off-road explorer. Climbs your screen edges, wheels and all.", ArtStyle.STICKER),
            ),
            isNew = false,
        ),
        Pack(
            "street", "Cozy Street", "Little houses with big hearts. Chimneys puff when they're happy.",
            0xFFFFE3C9.toInt(), INK, 0xFFE07B39.toInt(), ArtStyle.LINE,
            listOf(
                m("street", "Cottie", Species.HOUSE, 0xFFFFE9D6, 0xFFE8434F, Spot.BATTERY, Personality.PLAYFUL,
                    "A cottage who hangs off your battery. Don't ask how.", ArtStyle.LINE,
                    mark = 0xFF7FB8FF, eye = 0xFF5B4636),
                m("street", "Mossy", Species.HOUSE, 0xFFD9F0C9, 0xFF5BAE6E, Spot.APPS, Personality.SWEET,
                    "A garden cottage that sits on your favourite apps.", ArtStyle.LINE,
                    mark = 0xFF8A5A3B, marking = Marking.BELLY, eye = 0xFF5B4636),
                m("street", "Timber", Species.HOUSE, 0xFFD9A577, 0xFF6B4A3A, Spot.CLOCK, Personality.SLEEPY,
                    "A log cabin that dozes on your clock by the fire.", ArtStyle.LINE,
                    mark = 0xFF3E6B5A, marking = Marking.TABBY, eye = 0xFF5B4636),
                m("street", "Snowcap", Species.HOUSE, 0xFFF4F7FA, 0xFF7FB8FF, Spot.NOTIFICATIONS, Personality.SHY,
                    "Brings your messages through the snow.", ArtStyle.LINE,
                    mark = 0xFFE8434F, marking = Marking.SPOTS, eye = 0xFF5B4636),
            ),
            isNew = false,
        ),
        Pack(
            "cafe", "Boba Café", "Sip, sip, hooray. Your favourite drinks, now with feelings.",
            0xFFE9D3B0.toInt(), INK, 0xFF8A5A3B.toInt(), ArtStyle.STICKER,
            listOf(
                m("cafe", "Taro", Species.CUP, 0xFFC4A2DB, 0xFFFFFFFF, Spot.BATTERY, Personality.PLAYFUL,
                    "A taro boba hanging off your battery. The pearls jiggle.", ArtStyle.STICKER,
                    mark = 0xFFFF7AA8, marking = Marking.SPOTS),
                m("cafe", "Matcha", Species.CUP, 0xFF9CCB7A, 0xFFFFFFFF, Spot.CLOCK, Personality.SLEEPY,
                    "A calm matcha latte. Very zen about the time.", ArtStyle.STICKER, mark = 0xFF5BAE6E),
                m("cafe", "Mocha", Species.CUP, 0xFF8A5A3B, 0xFFFFFFFF, Spot.NOTIFICATIONS, Personality.ENERGETIC,
                    "Hot coffee, hot gossip. Brings every notification.", ArtStyle.STICKER,
                    mark = 0xFFE9D3B0, hat = Hat.WHIP, faceInk = 0xFF2B2235),
                m("cafe", "Fizz", Species.CUP, 0xFFFFB38A, 0xFFFFFFFF, Spot.APPS, Personality.SWEET,
                    "A peach soda that bubbles on your apps.", ArtStyle.STICKER,
                    mark = 0xFF7FD6F0, marking = Marking.TABBY),
            ),
            isNew = false,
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

    /** Packs for the people at their desks and at work: night coders, makers, jobs and growers. */
    private val jobs: List<Pack> = listOf(
        Pack(
            "nightcoders", "Night Coders", "Hoodies up, headphones on, snacks close by.",
            0xFFC9D3FF.toInt(), INK, 0xFF5B6CFF.toInt(), ArtStyle.STICKER,
            listOf(
                m("nightcoders", "Ducky", Species.CHICK, 0xFFFFE15A, 0xFFFFF4B8, Spot.CLOCK, Personality.SWEET,
                    "Listens while you explain the problem out loud. Halfway through, you've fixed it yourself.", ArtStyle.STICKER,
                    wear = listOf(w(Wear.GLASSES, 0xFF2A2433))),
                m("nightcoders", "Latte", Species.CAT, 0xFFC68A5B, 0xFFF3DCC3, Spot.BATTERY, Personality.SLEEPY,
                    "Types to slow beats all night. Purrs when it works the first time.", ArtStyle.STICKER,
                    mark = 0xFF9B6640, marking = Marking.TABBY, hat = Hat.HEADPHONES, hatColor = 0xFFFF8FB1,
                    wear = listOf(w(Wear.HOODIE, 0xFFB8B4BE, 0xFFFF8FB1))),
                m("nightcoders", "Patch", Species.BUNNY, 0xFFF4EBDD, 0xFFFFC9D6, Spot.APPS, Personality.CURIOUS,
                    "Fixes little things nobody asked about. Leaves sticky notes on everything.", ArtStyle.STICKER,
                    hat = Hat.BEANIE, hatColor = 0xFF7ED3A8, wear = listOf(w(Wear.TEE, 0xFF27315C, 0xFF7ED3A8))),
                m("nightcoders", "Nocturne", Species.PENGUIN, 0xFF2E3350, 0xFFF4F6FB, Spot.SIGNAL, Personality.GRUMPY,
                    "Wide awake at 3 a.m. Calls every surprise a feature.", ArtStyle.STICKER,
                    wear = listOf(w(Wear.SHADES, 0xFF1E1A1A), w(Wear.PUFFER, 0xFF5B6CFF, 0xFFFFD23F))),
            ),
            isNew = true,
        ),
        Pack(
            "pixelstudio", "Pixel Studio", "Paint, pixels and far too much tea.",
            0xFFFFD9C7.toInt(), INK, 0xFFFF6B4A.toInt(), ArtStyle.STICKER,
            listOf(
                m("pixelstudio", "Picasso", Species.CAT, 0xFFFAF7F2, 0xFFFFC9D6, Spot.APPS, Personality.PLAYFUL,
                    "Paints with her tail. Every masterpiece is a little bit wet.", ArtStyle.STICKER,
                    mark = 0xFF3B3346, marking = Marking.SPOTS, hat = Hat.BERET, hatColor = 0xFFE2465F,
                    wear = listOf(w(Wear.BANDANA, 0xFF7FB8FF, 0xFFFFFFFF))),
                m("pixelstudio", "Riff", Species.FROG, 0xFF7ED36B, 0xFFD9F7C9, Spot.BATTERY, Personality.ENERGETIC,
                    "Makes beats out of any little noise. Hums when he likes one.", ArtStyle.STICKER,
                    hat = Hat.HEADPHONES, hatColor = 0xFF2A2433, wear = listOf(w(Wear.HOODIE, 0xFFFFD23F, 0xFF2A2433))),
                m("pixelstudio", "Quill", Species.BEAR, 0xFFB07C55, 0xFFE8C8A6, Spot.CLOCK, Personality.SLEEPY,
                    "Writing a very long story. Has been on chapter one for a year.", ArtStyle.STICKER,
                    mark = 0xFFE8C8A6, marking = Marking.MUZZLE, wear = listOf(w(Wear.GLASSES, 0xFF8A5A3B), w(Wear.SWEATER, 0xFF2E6B4A, 0xFFF3E9DC))),
                m("pixelstudio", "Snap", Species.FOX, 0xFFFF8A3D, 0xFFFFF1E6, Spot.NOTIFICATIONS, Personality.CURIOUS,
                    "Photographs everything. Mostly her own tail.", ArtStyle.STICKER,
                    mark = 0xFFFFF4EA, marking = Marking.MUZZLE, hat = Hat.BUCKET, hatColor = 0xFFB9A4FF,
                    wear = listOf(w(Wear.SNEAKERS, 0xFFFFFFFF, 0xFFB9A4FF))),
            ),
            isNew = true,
        ),
        Pack(
            "jobsquad", "Job Squad", "Clocking in on your screen.",
            0xFFFFE7A8.toInt(), INK, 0xFFE89A12.toInt(), ArtStyle.STICKER,
            listOf(
                m("jobsquad", "Coco", Species.PERSON, SKIN3, 0xFFF3E9DC, Spot.APPS, Personality.SWEET,
                    "Head chef. Tastes everything twice, just to be sure.", ArtStyle.STICKER,
                    mark = 0xFF3B2A22, hair = Hair.BUN, hairColor = 0xFF1E1A1A, hat = Hat.CHEF, hatColor = 0xFFFFFFFF,
                    wear = listOf(w(Wear.APRON, 0xFFFFFFFF, 0xFFE2465F))),
                m("jobsquad", "Max", Species.PERSON, SKIN1, 0xFFFF8A3D, Spot.BATTERY, Personality.ENERGETIC,
                    "Builds tiny things all day. Your battery bar is his next project.", ArtStyle.STICKER,
                    mark = 0xFF3D5A8C, hair = Hair.SPIKY, hairColor = 0xFF8A5A3B, hat = Hat.HARDHAT, hatColor = 0xFFFFD23F,
                    wear = listOf(w(Wear.TEE, 0xFFFF8A3D, 0xFFFFFFFF), w(Wear.BOOTS, 0xFF8A5A3B, 0xFFF3E9DC))),
                m("jobsquad", "Nia", Species.PERSON, SKIN4, 0xFFF2F4F8, Spot.CLOCK, Personality.CURIOUS,
                    "Astronaut. Says your clock looks lovely from up there.", ArtStyle.STICKER,
                    mark = 0xFF27315C, hair = Hair.CURLY, hairColor = 0xFF1E1A1A, hat = Hat.SPACE, hatColor = 0xFFF2F4F8,
                    wear = listOf(w(Wear.EMBLEM_STAR, 0xFFFF8A3D, 0xFF27315C))),
                m("jobsquad", "Ray", Species.PERSON, SKIN2, 0xFFE2465F, Spot.NOTIFICATIONS, Personality.PLAYFUL,
                    "Firefighter. First to every notification, ladder and all.", ArtStyle.STICKER,
                    mark = 0xFF2A2433, hair = Hair.BOB, hairColor = 0xFF3B2A22, hat = Hat.HARDHAT, hatColor = 0xFFE2465F,
                    wear = listOf(w(Wear.RAINCOAT, 0xFFE2465F, 0xFFFFD23F), w(Wear.BOOTS, 0xFF2A2433, 0xFFFFD23F))),
            ),
            isNew = true,
        ),
        Pack(
            "greenthumbs", "Green Thumbs", "Muddy paws, happy plants.",
            0xFFCDEFC9.toInt(), INK, 0xFF3FA05A.toInt(), ArtStyle.SOFT,
            listOf(
                m("greenthumbs", "Barley", Species.BEAR, 0xFFD9A066, 0xFFF6E0C2, Spot.CLOCK, Personality.SLEEPY,
                    "Farmer. Up with the sun, asleep on your clock by noon.", ArtStyle.SOFT,
                    mark = 0xFFF6E0C2, marking = Marking.MUZZLE, hat = Hat.STRAW, hatColor = 0xFFE2465F,
                    wear = listOf(w(Wear.BANDANA, 0xFFE2465F, 0xFFFFFFFF))),
                m("greenthumbs", "Petal", Species.BUNNY, 0xFFFFFFFF, 0xFFFFC9D6, Spot.APPS, Personality.SWEET,
                    "Florist. Leaves a flower on every app she visits.", ArtStyle.SOFT,
                    hat = Hat.FLOWER_CROWN, hatColor = 0xFFFF8FB1, wear = listOf(w(Wear.APRON, 0xFF7ED3A8, 0xFFFFFFFF))),
                m("greenthumbs", "Sprout", Species.FROG, 0xFF63D471, 0xFFC9F7C6, Spot.BATTERY, Personality.PLAYFUL,
                    "Gardener. Waters your battery when it gets low. It doesn't help, but he tries.", ArtStyle.SOFT,
                    hat = Hat.BUCKET, hatColor = 0xFF2E6B4A, wear = listOf(w(Wear.BOOTS, 0xFFFFD23F, 0xFFFFFFFF))),
                m("greenthumbs", "Honey", Species.CHICK, 0xFFFFD84D, 0xFFFFF2B0, Spot.SIGNAL, Personality.ENERGETIC,
                    "Beekeeper. Buzzes about your signal bars, counting every bee.", ArtStyle.SOFT,
                    hat = Hat.STRAW, hatColor = 0xFF2A2433, wear = listOf(w(Wear.LEI, 0xFFFFFFFF, 0xFFFFD23F))),
            ),
            isNew = true,
        ),
    )

    /** Midnight Mews first (everyone's first pack), then what's new, then the rest. */
    val all: List<Pack> = v07 + classic.take(1) + jobs + v05 + classic.drop(1)

    fun byId(id: String) = all.firstOrNull { it.id == id }
    fun member(id: String): Member? =
        if (Wilds.isWild(id)) Wilds.member(id) else all.firstNotNullOfOrNull { p -> p.members.firstOrNull { it.id == id } }
    val allMembers: List<Member> get() = all.flatMap { it.members }

    private val owner: Map<String, Pack> by lazy { all.flatMap { p -> p.members.map { it.id to p } }.toMap() }
    private val tierPacks = HashMap<Tier, Pack>()

    /**
     * The pack a character comes from. A creature from a box isn't in one, so it gets a little one of its
     * own in its tier's colour ("Rare", "Epic"...): every screen that shows a squad can treat both alike.
     */
    fun packOf(id: String): Pack? = owner[id] ?: Wilds.wild(id)?.tier?.let { t ->
        tierPacks.getOrPut(t) {
            val c = t.color
            fun mix(ch: Int) = (ch + (255 - ch) * 0.72f).toInt().coerceIn(0, 255)
            val light = (0xFF shl 24) or (mix(c shr 16 and 255) shl 16) or (mix(c shr 8 and 255) shl 8) or mix(c and 255)
            Pack("tier.${t.name.lowercase()}", t.label, "", light, INK, c, ArtStyle.SOFT, emptyList())
        }
    }
}
