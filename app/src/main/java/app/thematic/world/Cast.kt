package app.thematic.world

import app.thematic.engine.Together

/**
 * Pocketville: the little town where every character lives when they're not on your phone.
 * Places are listed left to right, the order you meet them walking through town.
 */
enum class Place(val label: String, val emoji: String) {
    POND("Lily Pond", "🪷"),
    WOODS("Fox Woods", "🌲"),
    CABIN("Bear Cabin", "🛖"),
    COZY_STREET("Cozy Street", "🏡"),
    BAKERY("Bunny Bakery", "🥐"),
    CAFE("Boba Café", "🧋"),
    SQUARE("Clock Square", "🕰️"),
    BUNA_HOUSE("Buna House", "☕"),
    LIBRARY("Little Library", "📚"),
    PITCH("Kickabout Pitch", "⚽"),
    COURT("Hoops Court", "🏀"),
    GARAGE("Tiny Garage", "🔧"),
    BUILD_YARD("Build Yard", "🧱"),
    DAYCARE("Dino Daycare", "🦕"),
    ARCADE("Pixel Arcade", "👾"),
    STUDIO("Star Studio", "🎤"),
    HQ("Hero HQ", "⭐"),
    CASTLE("Frost Castle", "🏰"),
    ICE_RINK("Ice Rink", "⛸️"),
    HOLLOW("Spooky Hollow", "🕯️"),
    OBSERVATORY("Hill Observatory", "🔭"),
}

/** Who someone is in Pocketville, written like a character sheet for a novel. */
data class Bio(
    /** The member id, e.g. "habesha.selam". */
    val id: String,
    /** One line: who they are in town. */
    val role: String,
    /** Three to five sentences: where they come from and what shaped them. */
    val story: String,
    /** What they want most, in one sentence. */
    val wants: String,
    /** What they're afraid of or get wrong, in one sentence. */
    val fear: String,
    /** A small, specific habit people notice. */
    val quirk: String,
    val home: Place,
    val work: Place,
    val hangout: Place,
    /** Hour they get up and hour they go to bed (0..23, local time). */
    val wake: Int,
    val sleep: Int,
    /** Four to six short things they say (speech bubbles), in their own voice. */
    val lines: List<String>,
)

/** How two people are with each other. */
enum class Tie(val label: String, val good: Boolean) {
    FAMILY("Family", true),
    BEST_FRIENDS("Best friends", true),
    FRIENDS("Friends", true),
    MENTOR("Looks up to", true),
    RIVALS("Rivals", false),
    BEEF("Beef", false),
}

/** What happens when these two run into each other: which animation plays and the line for the town news. */
data class Scene(val kind: Together, val text: String)

/** A relationship with its reason. [a] and [b] are member ids; for MENTOR, [a] looks up to [b]. */
data class Bond(
    val a: String,
    val b: String,
    val tie: Tie,
    /** Why they are like this, a specific story reason in one or two sentences. */
    val why: String,
    /** Two or three things that happen when they meet (text uses their first names). */
    val scenes: List<Scene>,
)
