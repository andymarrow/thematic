package app.thematic.ui

import app.thematic.character.Prop
import app.thematic.engine.Act

/** A reaction in the "Moves" gallery: what it looks like and what sets it off. */
data class Move(
    val act: Act,
    val emoji: String,
    val title: String,
    val trigger: String,
    val prop: Prop = Prop.NONE,
    val text: String? = null,
    val tint: Int = 0,
    val canDisable: Boolean = true,
)

val MOVES = listOf(
    Move(Act.DELIVER, "💌", "Mail carrier", "A new notification lands", Prop.LETTER),
    Move(Act.CELEBRATE, "🔌", "Power party", "You plug in the charger", Prop.PLUG),
    Move(Act.POSE, "📸", "Paparazzi", "You open Instagram or the camera", Prop.CAMERA, tint = 0xFFE1306C.toInt()),
    Move(Act.THINK, "✨", "Big thinker", "You open Claude or ChatGPT", Prop.SPARKLE, tint = 0xFFD97757.toInt()),
    Move(Act.EAT, "🍿", "Movie night", "YouTube, Netflix or TikTok opens", Prop.POPCORN),
    Move(Act.DANCE, "🎵", "Groove", "Music starts playing"),
    Move(Act.TIRED, "😩", "Running on fumes", "Battery drops under 20%", Prop.BATTERY, tint = 0xFFFF5A6E.toInt()),
    Move(Act.SEARCH, "🔭", "Search party", "Wi-Fi or signal drops", Prop.BINOCULARS),
    Move(Act.DIZZY, "💫", "Dizzy spell", onMac("You shake the phone or fling them", "You fling them")),
    Move(Act.HUNGRY, "🍪", "Feed me!", "They get peckish", Prop.SIGN, text = "feed me!"),
    Move(Act.TYPE, "⌨️", "Typing buddy", "The keyboard pops up"),
    Move(Act.SIGN, "⏳", "Break buddy", "20 min of doomscrolling", Prop.SIGN, text = "break? :3"),
    Move(Act.SLEEP, "😴", "Nap time", "Late at night, or when it's quiet"),
    Move(Act.LOVE, "💗", "Smitten", "Triple-tap a character", canDisable = false),
    Move(Act.GIGGLE, "🤭", "Giggles", "Tap a character", canDisable = false),
    Move(Act.WAVE, "👋", "Hiya!", onMac("You unlock your phone", "You come back to your Mac", "You come back to your PC"), Prop.SIGN, text = "hi!"),
    Move(Act.STRETCH, "🌅", "Morning stretch", "First unlock of the day"),
    Move(Act.BORED, "😑", "So bored", "Nobody's played with them in a while"),
    Move(Act.PLAY, "🧶", "Yarn time", "Keeping themselves busy", Prop.YARN, tint = 0xFFFF8FB1.toInt()),
    Move(Act.READ, "📖", "Bookworm", "Chilling on the clock", Prop.BOOK),
    Move(Act.SIP, "☕", "Coffee break", "Chilling on the clock", Prop.COFFEE),
    Move(Act.SWAT, "🐾", "Camera swat", "Living by the camera hole"),
    Move(Act.PEEK, "👀", "Peekaboo", onMac("Hanging off the status bar", "Hanging off the menu bar", "Sitting on the taskbar")),
    Move(Act.YAWN, "😪", "Big yawn", "Just because"),
)
