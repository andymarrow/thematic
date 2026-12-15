package app.thematic

/** The phone's resource ids that the shared screens use, and where each one lives in the Mac app. */
@Suppress("ClassName")
object R {
    object font {
        const val anton_regular = 1
        const val barlow_bold = 2
        const val barlow_medium = 3
        const val barlow_semibold = 4
        const val chakra_bold = 5
        const val chakra_medium = 6
        const val chakra_semibold = 7
        const val fredoka_medium = 8
        const val fredoka_semibold = 9
        const val nunito_bold = 10
        const val nunito_extrabold = 11
        const val nunito_semibold = 12
        const val spacegrotesk_bold = 13
        const val spacegrotesk_medium = 14
    }

    object string {
        const val app_name = 101
        const val a11y_description = 102
    }

    private val fonts = mapOf(
        1 to "anton_regular.ttf", 2 to "barlow_bold.ttf", 3 to "barlow_medium.ttf", 4 to "barlow_semibold.ttf",
        5 to "chakra_bold.ttf", 6 to "chakra_medium.ttf", 7 to "chakra_semibold.ttf", 8 to "fredoka_medium.ttf",
        9 to "fredoka_semibold.ttf", 10 to "nunito_bold.ttf", 11 to "nunito_extrabold.ttf", 12 to "nunito_semibold.ttf",
        13 to "spacegrotesk_bold.ttf", 14 to "spacegrotesk_medium.ttf",
    )

    fun fontFile(id: Int): String? = fonts[id]

    fun text(id: Int): String = when (id) {
        string.app_name -> "Floofs"
        string.a11y_description -> "Floofs uses this to find your Dock, menu bar and windows, so your floofs can live on them. It never reads what's on your screen or what you type."
        else -> ""
    }
}
