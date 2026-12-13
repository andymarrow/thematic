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
)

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
}
