package app.thematic.character

/**
 * Real animals, drawn the way people actually love them: proper cat and dog bodies with fur,
 * markings and breed features, instead of the round chibi shapes. A [Breed] on a [Look] switches
 * the renderer to [AnimalRenderer].
 */
enum class Kind { CAT, DOG, CAPYBARA, RED_PANDA, HAMSTER, OTTER, BUNNY }

/** Ear shapes. Cat ears stand on the head; dog ears can stand, fold or hang. */
enum class Ears {
    CAT,        // ordinary cat ears
    BIG,        // tall, wide (siamese, sphynx)
    FOLD,       // scottish fold: little caps folded forward
    TUFT,       // lynx tips (maine coon)
    SMALL,      // short and rounded (persian, british)
    PRICK,      // dog ears that stand (shiba, husky, corgi)
    BAT,        // huge round-tipped standing ears (frenchie, chihuahua)
    DROP,       // long, hanging, flat (beagle, dachshund)
    FLOP,       // soft triangles folding down at the top (golden, lab)
    FLUFFY,     // long feathered hanging ears (cavalier, cocker)
    ROSE,       // tiny folded-back (pug)
    ROUND,      // small round ears on top (capybara, hamster, otter)
    PANDA,      // big round ears with white rims (red panda)
    LOP,        // bunny ears hanging down the sides
}

enum class Tail {
    CAT,     // long, round tip
    PLUME,   // big fluffy tail (maine coon, persian, samoyed)
    CURL,    // curls over the back (shiba, pug, pom)
    STUB,    // nub (corgi, frenchie)
    WHIP,    // thin dog tail (beagle, dachshund)
    OTTER,   // thick and tapering
    RINGED,  // fat striped (red panda)
    TINY,    // almost nothing (capybara, hamster)
    COTTON,  // bunny puff
}

enum class Coat { SHORT, FLUFFY, LONG, CURLY, BALD }

/** What a collected creature can do. Every gift is something an animal could almost do anyway. */
enum class Gift(val word: String) {
    NONE(""),
    FLY("Flies"),        // feathered wings: a few beats, then a long glide
    THUNDER("Thunder"),  // a little cloud gathers overhead and drops one bolt beside it
    RAIN("Rain"),        // a small rain cloud follows it about
    BLINK("Blink"),      // fades out in a puff of stars and back again
    FROST("Frost"),      // snowflakes drift round it; frosty breath
    BLOOM("Bloom"),      // flowers pop up where it steps
    GLOW("Glow"),        // a little moon on its forehead that glows, brightest at night
    BUBBLES("Bubbles"),  // blows bubbles
    SPARKS("Sparks"),    // ember-bright tail rings, little sparks when it runs
    BREEZE("Breeze"),    // leaves swirl round it, ears blow back
    VANISH("Vanish"),    // goes see-through: only a dotted outline left, a shimmer when it moves
    TELEPORT("Teleport"),// poof: gone, and pops up somewhere else on the screen, then poofs home
    GIANT("Giant"),      // grows huge for a moment, a few heavy happy stomps, then back
    TINY("Tiny"),        // shrinks to a speck and scurries about, then pops back
    SHIELD("Shield"),    // a round bubble shield pops up round it
    ZOOM("Zoom"),        // super speed: zips off and back, a trail of copies behind
    COPIES("Copies"),    // two more of it pop out, copy what it does, then jump back in
    QUAKE("Quake"),      // one big stomp: a ripple runs along the ground, everyone hops
    HEAL("Heal"),        // a warm glow and little hearts; friends nearby perk up
    LIFT("Lift"),        // floats a ball of yarn with its mind
    ECHO("Echo"),        // one big meow (or woof) that comes out in rings
    STILL("Freeze time"),// everything else stops for a moment; a little clock spins over it
    CLOVER("Lucky"),     // a four-leaf clover pops up over its head, spins, floats away
    FIREFLIES("Fireflies"), // calls a few fireflies that circle round it, then drift off
    CHARM("Charm"),      // heart eyes, a little trail of hearts; friends nearby go soppy
    STRETCH("Stretch"),  // stretches long like warm toffee, then snaps back
    FLOAT("Moon hop"),   // one slow, floaty hop, as if the moon pulled it up
    STONE("Stone"),      // turns to a smooth pebble statue for a moment, then shakes it off
    STARFALL("Starfall"),// lifts a paw and a shower of tiny stars arcs out ahead of it
    SHAPESHIFT("Shapeshift"), // poof: a bread loaf, a teapot or a cloud (with its face), then poof back
}

/** Colour patterns. base = main coat, light = white/cream parts, dark = stripes/patches/points, third = calico orange / tan. */
enum class Fur {
    SOLID, TABBY, CALICO, TORTIE, TUXEDO, BICOLOR, POINTS, MITTED, SPOTS,
    URAJIRO,    // shiba / corgi: cream cheeks, chest, belly and legs
    HUSKY,      // dark cap and back, white face mask
    TRICOLOR,   // beagle / bernese: dark saddle, tan face, white blaze
    BLAZE,      // white stripe down the face and white chest (border collie, cavalier)
    MASK,       // dark muzzle mask (pug, frenchie fawn)
    DALMATIAN,
    PANDA_FACE, // red panda: white eyebrows, cheeks, muzzle; dark legs
}

data class Breed(
    val kind: Kind,
    val name: String,
    val coat: Coat,
    val ears: Ears,
    val tail: Tail,
    val fur: Fur,
    val base: Int,
    val light: Int,
    val dark: Int,
    val third: Int = dark,
    val iris: Int = 0xFF7BA05B.toInt(),
    val nose: Int = 0xFFE88B9A.toInt(),
    val innerEar: Int = 0xFFF4B6BE.toInt(),
    /** 0 slim .. 1 chonky */
    val chonk: Float = 0.5f,
    /** leg length, 1 = ordinary (corgi 0.55) */
    val legs: Float = 1f,
    /** body length in profile, 1 = ordinary (dachshund 1.5) */
    val long: Float = 1f,
    /** how much fur sticks out: 0 sleek .. 1 cloud */
    val fluff: Float = 0.4f,
    val head: Float = 1f,
    val earSize: Float = 1f,
    /** dog snout length: 0 flat (pug) .. 1 long */
    val muzzle: Float = 0.5f,
    /** brachycephalic: squashed face, eyes wide apart */
    val flat: Float = 0f,
    /** tan dots over the eyes (bernese, dobermann, shiba) */
    val brows: Boolean = false,
    val wrinkles: Boolean = false,
    val eyeSize: Float = 1f,
    /** a small seed so two cats of the same breed get different patches */
    val seed: Int = 1,
    /** a little yuzu balanced on the head, the way capybaras wear them in the hot springs */
    val yuzu: Boolean = false,
    val gift: Gift = Gift.NONE,
    /** feathered wings (0 = none) and the colour of their long outer feathers */
    val wing: Int = 0,
    val wingTip: Int = wing,
    /** tiny stars in the coat that twinkle */
    val starry: Boolean = false,
) {
    val winged get() = wing != 0
    val cloudy get() = gift == Gift.THUNDER || gift == Gift.RAIN
}

/** The breed book: every real animal the packs are made from. */
object BreedBook {
    private fun c(v: Long) = v.toInt()

    // ---------------------------------------------------------------- cats
    val gingerTabby = Breed(
        Kind.CAT, "Ginger tabby", Coat.SHORT, Ears.CAT, Tail.CAT, Fur.TABBY,
        base = c(0xFFF2A75E), light = c(0xFFFCEBD3), dark = c(0xFFD9772B), iris = c(0xFF9CC25B),
        chonk = 0.7f, fluff = 0.35f, seed = 3,
    )
    val tuxedo = Breed(
        Kind.CAT, "Tuxedo", Coat.SHORT, Ears.CAT, Tail.CAT, Fur.TUXEDO,
        base = c(0xFF2C2A33), light = c(0xFFFBF8F3), dark = c(0xFF1E1C24), iris = c(0xFFE8C547),
        nose = c(0xFFE7909E), innerEar = c(0xFFD98C99), chonk = 0.55f, fluff = 0.3f, seed = 7,
    )
    val calico = Breed(
        Kind.CAT, "Calico", Coat.SHORT, Ears.CAT, Tail.CAT, Fur.CALICO,
        base = c(0xFFFBF7F1), light = c(0xFFFFFFFF), dark = c(0xFF3B3434), third = c(0xFFEE9A45), iris = c(0xFFE3B04B),
        chonk = 0.6f, fluff = 0.35f, seed = 11,
    )
    val blackCat = Breed(
        Kind.CAT, "Black cat", Coat.SHORT, Ears.CAT, Tail.CAT, Fur.SOLID,
        base = c(0xFF27252E), light = c(0xFF3A3742), dark = c(0xFF1B1A20), iris = c(0xFFF2C744),
        nose = c(0xFF4A4250), innerEar = c(0xFF5A4752), chonk = 0.5f, fluff = 0.3f, seed = 5,
    )
    val british = Breed(
        Kind.CAT, "British shorthair", Coat.FLUFFY, Ears.SMALL, Tail.CAT, Fur.SOLID,
        base = c(0xFF9DA6B6), light = c(0xFFB9C0CC), dark = c(0xFF7D8698), iris = c(0xFFEE9E3C),
        nose = c(0xFF7E7F92), innerEar = c(0xFFC79EAA), chonk = 1f, fluff = 0.5f, head = 1.08f, seed = 13,
    )
    val siamese = Breed(
        Kind.CAT, "Siamese", Coat.SHORT, Ears.BIG, Tail.CAT, Fur.POINTS,
        base = c(0xFFF4E7D5), light = c(0xFFFBF3E8), dark = c(0xFF5A4136), iris = c(0xFF62B2F2),
        nose = c(0xFF4B362D), innerEar = c(0xFF8A6B5E), chonk = 0.3f, fluff = 0.2f, earSize = 1.15f, seed = 17,
    )
    val persian = Breed(
        Kind.CAT, "Persian", Coat.LONG, Ears.SMALL, Tail.PLUME, Fur.SOLID,
        base = c(0xFFF7EFE6), light = c(0xFFFFFFFF), dark = c(0xFFE4D3C1), iris = c(0xFFE48A3A),
        chonk = 0.9f, fluff = 1f, flat = 0.8f, head = 1.08f, seed = 19,
    )
    val scottishFold = Breed(
        Kind.CAT, "Scottish fold", Coat.FLUFFY, Ears.FOLD, Tail.CAT, Fur.TABBY,
        base = c(0xFFB9B4B0), light = c(0xFFEDE9E4), dark = c(0xFF7D7570), iris = c(0xFFD9A441),
        chonk = 0.8f, fluff = 0.45f, eyeSize = 1.15f, seed = 23,
    )
    val maineCoon = Breed(
        Kind.CAT, "Maine coon", Coat.LONG, Ears.TUFT, Tail.PLUME, Fur.TABBY,
        base = c(0xFF9A7458), light = c(0xFFEADCC9), dark = c(0xFF4E3829), iris = c(0xFFC9A23E),
        chonk = 0.85f, fluff = 0.9f, earSize = 1.1f, seed = 29,
    )
    val ragdoll = Breed(
        Kind.CAT, "Ragdoll", Coat.LONG, Ears.CAT, Tail.PLUME, Fur.MITTED,
        base = c(0xFFF3EAE0), light = c(0xFFFFFFFF), dark = c(0xFF8A7466), iris = c(0xFF5AA8F0),
        nose = c(0xFFD9909A), chonk = 0.75f, fluff = 0.85f, seed = 31,
    )
    val sphynx = Breed(
        Kind.CAT, "Sphynx", Coat.BALD, Ears.BIG, Tail.CAT, Fur.SOLID,
        base = c(0xFFEBC6B8), light = c(0xFFF4D9CE), dark = c(0xFFD6A898), iris = c(0xFF8BC56A),
        nose = c(0xFFD98A92), innerEar = c(0xFFE7A9AF), chonk = 0.35f, fluff = 0f, earSize = 1.25f, wrinkles = true, eyeSize = 1.1f, seed = 37,
    )
    val bengal = Breed(
        Kind.CAT, "Bengal", Coat.SHORT, Ears.CAT, Tail.CAT, Fur.SPOTS,
        base = c(0xFFE3B270), light = c(0xFFF7E6C9), dark = c(0xFF5B3B22), third = c(0xFFB5773D), iris = c(0xFF9BBF4A),
        chonk = 0.45f, fluff = 0.2f, seed = 41,
    )

    val cats = listOf(gingerTabby, tuxedo, calico, blackCat, british, siamese, persian, scottishFold, maineCoon, ragdoll, sphynx, bengal)

    // ---------------------------------------------------------------- dogs
    private val brownEye = c(0xFF3A261C)
    private val blackNose = c(0xFF2A2226)

    val shiba = Breed(
        Kind.DOG, "Shiba", Coat.FLUFFY, Ears.PRICK, Tail.CURL, Fur.URAJIRO,
        base = c(0xFFE39A55), light = c(0xFFFBF1E2), dark = c(0xFFC77A3A), iris = brownEye, nose = blackNose,
        innerEar = c(0xFFFBF1E2), chonk = 0.6f, fluff = 0.5f, muzzle = 0.5f, brows = true, earSize = 0.9f, seed = 43,
    )
    val corgi = Breed(
        Kind.DOG, "Corgi", Coat.FLUFFY, Ears.PRICK, Tail.STUB, Fur.URAJIRO,
        base = c(0xFFE9A05E), light = c(0xFFFFFAF2), dark = c(0xFFC9803F), iris = brownEye, nose = blackNose,
        innerEar = c(0xFFF6D2C2), chonk = 0.75f, legs = 0.55f, long = 1.25f, fluff = 0.45f, muzzle = 0.5f, earSize = 1.35f, seed = 47,
    )
    val golden = Breed(
        Kind.DOG, "Golden retriever", Coat.LONG, Ears.FLOP, Tail.PLUME, Fur.SOLID,
        base = c(0xFFE9B86E), light = c(0xFFF6DDB0), dark = c(0xFFC99550), iris = c(0xFF4A2E1E), nose = c(0xFF3A2A26),
        chonk = 0.6f, fluff = 0.55f, muzzle = 0.65f, seed = 53,
    )
    val pug = Breed(
        Kind.DOG, "Pug", Coat.SHORT, Ears.ROSE, Tail.CURL, Fur.MASK,
        base = c(0xFFE8CFA6), light = c(0xFFF4E4C6), dark = c(0xFF3A3236), iris = brownEye, nose = blackNose,
        chonk = 0.85f, muzzle = 0.1f, flat = 0.9f, wrinkles = true, eyeSize = 1.15f, seed = 59,
    )
    val frenchie = Breed(
        Kind.DOG, "French bulldog", Coat.SHORT, Ears.BAT, Tail.STUB, Fur.SOLID,
        base = c(0xFFEADBC6), light = c(0xFFF7EEE2), dark = c(0xFF8A7464), iris = brownEye, nose = c(0xFF3B3236),
        innerEar = c(0xFFF1BFBF), chonk = 0.7f, muzzle = 0.15f, flat = 0.8f, earSize = 1.15f, wrinkles = true, seed = 61,
    )
    val husky = Breed(
        Kind.DOG, "Husky", Coat.FLUFFY, Ears.PRICK, Tail.CURL, Fur.HUSKY,
        base = c(0xFF5B6270), light = c(0xFFF7F8FA), dark = c(0xFF3E434E), iris = c(0xFF7FC3F2), nose = c(0xFF2A2830),
        innerEar = c(0xFFF3D9DE), chonk = 0.55f, fluff = 0.5f, muzzle = 0.6f, brows = true, seed = 67,
    )
    val pomeranian = Breed(
        Kind.DOG, "Pomeranian", Coat.LONG, Ears.SMALL, Tail.CURL, Fur.SOLID,
        base = c(0xFFF0A75A), light = c(0xFFFCE2C2), dark = c(0xFFD88A3E), iris = brownEye, nose = blackNose,
        innerEar = c(0xFFF8C7A8), chonk = 0.85f, fluff = 1f, muzzle = 0.3f, head = 1.06f, earSize = 0.85f, seed = 71,
    )
    val samoyed = Breed(
        Kind.DOG, "Samoyed", Coat.LONG, Ears.PRICK, Tail.CURL, Fur.SOLID,
        base = c(0xFFFBF8F3), light = c(0xFFFFFFFF), dark = c(0xFFE7DED2), iris = brownEye, nose = blackNose,
        innerEar = c(0xFFF3C9CF), chonk = 0.7f, fluff = 1f, muzzle = 0.5f, earSize = 0.85f, seed = 73,
    )
    val dachshund = Breed(
        Kind.DOG, "Dachshund", Coat.SHORT, Ears.DROP, Tail.WHIP, Fur.SOLID,
        base = c(0xFFB4643A), light = c(0xFFD69369), dark = c(0xFF7A3F22), iris = brownEye, nose = blackNose,
        chonk = 0.55f, legs = 0.5f, long = 1.6f, muzzle = 0.8f, seed = 79,
    )
    val beagle = Breed(
        Kind.DOG, "Beagle", Coat.SHORT, Ears.DROP, Tail.WHIP, Fur.TRICOLOR,
        base = c(0xFFC98A4B), light = c(0xFFFFFBF5), dark = c(0xFF2E2A2E), third = c(0xFFC98A4B), iris = brownEye, nose = blackNose,
        chonk = 0.6f, muzzle = 0.6f, seed = 83,
    )
    val borderCollie = Breed(
        Kind.DOG, "Border collie", Coat.FLUFFY, Ears.FLOP, Tail.PLUME, Fur.BLAZE,
        base = c(0xFF2D2A30), light = c(0xFFFBF9F6), dark = c(0xFF1F1D22), iris = c(0xFF6E4A2E), nose = c(0xFF1F1D22),
        innerEar = c(0xFF4A4048), chonk = 0.45f, fluff = 0.45f, muzzle = 0.7f, earSize = 0.9f, seed = 89,
    )
    val cavalier = Breed(
        Kind.DOG, "Cavalier", Coat.LONG, Ears.FLUFFY, Tail.PLUME, Fur.BLAZE,
        base = c(0xFFB8653A), light = c(0xFFFFFAF4), dark = c(0xFF8E4A28), iris = brownEye, nose = blackNose,
        chonk = 0.55f, fluff = 0.6f, muzzle = 0.35f, eyeSize = 1.15f, seed = 97,
    )

    val dogs = listOf(shiba, corgi, golden, pug, frenchie, husky, pomeranian, samoyed, dachshund, beagle, borderCollie, cavalier)

    // ---------------------------------------------------------------- the internet's favourite animals
    val capybara = Breed(
        Kind.CAPYBARA, "Capybara", Coat.SHORT, Ears.ROUND, Tail.TINY, Fur.SOLID,
        base = c(0xFFA9754C), light = c(0xFFC79A72), dark = c(0xFF6E4A30), iris = c(0xFF2B2024), nose = c(0xFF3A2A26),
        innerEar = c(0xFF7E563A), chonk = 0.9f, legs = 0.45f, long = 1.15f, fluff = 0.2f, eyeSize = 0.8f, seed = 101, yuzu = true,
    )
    val redPanda = Breed(
        Kind.RED_PANDA, "Red panda", Coat.FLUFFY, Ears.PANDA, Tail.RINGED, Fur.PANDA_FACE,
        base = c(0xFFC8572C), light = c(0xFFFBF4EA), dark = c(0xFF7A3524), third = c(0xFFE9A86E), iris = c(0xFF2B2024),
        nose = c(0xFF2A2226), innerEar = c(0xFF6E2E1C), chonk = 0.6f, fluff = 0.55f, seed = 103,
    )
    val hamster = Breed(
        Kind.HAMSTER, "Hamster", Coat.FLUFFY, Ears.ROUND, Tail.TINY, Fur.BICOLOR,
        base = c(0xFFE9B477), light = c(0xFFFFF8EE), dark = c(0xFFC98E4E), iris = c(0xFF1E1A1E), nose = c(0xFFF09AA6),
        innerEar = c(0xFFF6B9BF), chonk = 1f, legs = 0.3f, long = 0.8f, fluff = 0.5f, eyeSize = 0.95f, seed = 107,
    )
    val otter = Breed(
        Kind.OTTER, "Otter", Coat.SHORT, Ears.ROUND, Tail.OTTER, Fur.BICOLOR,
        base = c(0xFF8A6246), light = c(0xFFE9D7C1), dark = c(0xFF5E4030), iris = c(0xFF1E1A1E), nose = c(0xFF2A2226),
        innerEar = c(0xFF6E4E3A), chonk = 0.55f, legs = 0.5f, long = 1.4f, fluff = 0.25f, seed = 109,
    )
    val lopBunny = Breed(
        Kind.BUNNY, "Lop bunny", Coat.FLUFFY, Ears.LOP, Tail.COTTON, Fur.BICOLOR,
        base = c(0xFFD9C2A8), light = c(0xFFFFFFFF), dark = c(0xFFB79C80), iris = c(0xFF2B2024), nose = c(0xFFF09AA6),
        chonk = 0.85f, legs = 0.6f, fluff = 0.5f, seed = 113,
    )

    val dwarfHamster = hamster.copy(
        name = "Dwarf hamster", base = c(0xFFB9B6BE), light = c(0xFFFFFFFF), dark = c(0xFF7E7A86), chonk = 0.9f, seed = 127,
    )
    val whiteLop = lopBunny.copy(
        name = "Lop bunny", base = c(0xFFFBF8F4), light = c(0xFFFFFFFF), dark = c(0xFFE4DCD2), seed = 131,
    )
    val seaOtter = otter.copy(
        name = "Sea otter", base = c(0xFF6B4A38), light = c(0xFFF1E6D6), dark = c(0xFF46302A), chonk = 0.75f, seed = 137,
    )
    val babyCapybara = capybara.copy(
        name = "Capybara", base = c(0xFFB98A5E), dark = c(0xFF7A5436), head = 1.1f, chonk = 0.75f, eyeSize = 0.92f, seed = 139, yuzu = false,
    )

    val critters = listOf(capybara, redPanda, hamster, otter, lopBunny)
}
