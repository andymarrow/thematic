package androidx.compose.ui.text.font

/** The phone's `Font(R.font.x, weight)`, from the font files shipped inside the Mac app. */
fun Font(resId: Int, weight: FontWeight = FontWeight.Normal, style: FontStyle = FontStyle.Normal): Font =
    androidx.compose.ui.text.platform.Font(app.thematic.R.fontFile(resId) ?: "fredoka_semibold.ttf", weight, style)
