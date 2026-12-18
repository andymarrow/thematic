package app.thematic.ui

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.thematic.R

// ---------------------------------------------------------------------------------------------
// Fonts (static instances: the variable originals default to thin weights on Android)
// ---------------------------------------------------------------------------------------------

val Fredoka = FontFamily(
    Font(R.font.fredoka_medium, FontWeight.Normal),
    Font(R.font.fredoka_medium, FontWeight.Medium),
    Font(R.font.fredoka_semibold, FontWeight.SemiBold),
    Font(R.font.fredoka_semibold, FontWeight.Bold),
)
val Nunito = FontFamily(
    Font(R.font.nunito_semibold, FontWeight.Normal),
    Font(R.font.nunito_semibold, FontWeight.Medium),
    Font(R.font.nunito_semibold, FontWeight.SemiBold),
    Font(R.font.nunito_bold, FontWeight.Bold),
    Font(R.font.nunito_extrabold, FontWeight.ExtraBold),
)
val Chakra = FontFamily(
    Font(R.font.chakra_medium, FontWeight.Normal),
    Font(R.font.chakra_medium, FontWeight.Medium),
    Font(R.font.chakra_semibold, FontWeight.SemiBold),
    Font(R.font.chakra_bold, FontWeight.Bold),
    Font(R.font.chakra_bold, FontWeight.ExtraBold),
)
val Anton = FontFamily(Font(R.font.anton_regular, FontWeight.Normal))
val Barlow = FontFamily(
    Font(R.font.barlow_medium, FontWeight.Normal),
    Font(R.font.barlow_medium, FontWeight.Medium),
    Font(R.font.barlow_semibold, FontWeight.SemiBold),
    Font(R.font.barlow_bold, FontWeight.Bold),
    Font(R.font.barlow_bold, FontWeight.ExtraBold),
)
val SpaceGrotesk = FontFamily(
    Font(R.font.spacegrotesk_medium, FontWeight.Normal),
    Font(R.font.spacegrotesk_medium, FontWeight.Medium),
    Font(R.font.spacegrotesk_bold, FontWeight.SemiBold),
    Font(R.font.spacegrotesk_bold, FontWeight.Bold),
    Font(R.font.spacegrotesk_bold, FontWeight.ExtraBold),
)

// ---------------------------------------------------------------------------------------------
// Themes
// ---------------------------------------------------------------------------------------------

enum class Corners { ROUND, CUT }

/** One complete look for the app: colours, type and shape language. */
class Palette(
    val id: String,
    val name: String,
    val tagline: String,
    val dark: Boolean,
    // surfaces
    val bg: Color, val paper: Color, val card: Color, val line: Color,
    // text
    val ink: Color, val soft: Color, val faint: Color,
    // emphasis surface (tab bar, live card) and the text on it
    val strong: Color, val onStrong: Color,
    // the main call-to-action colour and the text on it
    val accent: Color, val accentDeep: Color, val onAccent: Color,
    // the "selected" highlight (tab pill, active chips) and the text on it
    val highlight: Color, val onHighlight: Color,
    // supporting hues for cards, meters and cushions
    val mint: Color, val sky: Color, val lilac: Color, val peach: Color, val night: Color,
    // type
    val display: FontFamily, val displayWeight: FontWeight, val text: FontFamily, val displayScale: Float, val tracking: Float,
    val caps: Boolean,
    // shape
    val corners: Corners, val radius: Float, val pillRound: Boolean,
    /** Hard black outlines + offset shadows (neo-brutal). */
    val hard: Boolean = false,
    /** Characters' own art colours are pastel; dark themes tone pack colours down. */
    val packTone: Float = 0f,
)

object Themes {
    val SWEET = Palette(
        id = "sweet", name = "Sweet", tagline = "Soft, round and cosy", dark = false,
        bg = Color(0xFFFFF6EA), paper = Color(0xFFFFFCF7), card = Color(0xFFFFFFFF), line = Color(0xFFF0E6DA),
        ink = Color(0xFF2B2235), soft = Color(0xFF6E6478), faint = Color(0xFFB8AFC0),
        strong = Color(0xFF2B2235), onStrong = Color.White,
        accent = Color(0xFFF2467D), accentDeep = Color(0xFFD02F63), onAccent = Color.White,
        highlight = Color(0xFFFFD24D), onHighlight = Color(0xFF2B2235),
        mint = Color(0xFF7ED3A8), sky = Color(0xFF8EC5FF), lilac = Color(0xFFB9A4FF), peach = Color(0xFFFFB38A), night = Color(0xFF231B33),
        display = Fredoka, displayWeight = FontWeight.SemiBold, text = Nunito, displayScale = 1f, tracking = -0.3f, caps = false,
        corners = Corners.ROUND, radius = 1f, pillRound = true,
    )

    /** Dark HUD: near-black navy, electric cyan, cut corners. Gaming / tech apps. */
    val ARCADE = Palette(
        id = "arcade", name = "Arcade", tagline = "Dark, neon cyan, like a game", dark = true,
        bg = Color(0xFF090D16), paper = Color(0xFF0E1420), card = Color(0xFF131B2A), line = Color(0xFF223049),
        ink = Color(0xFFE8F1FF), soft = Color(0xFF8C9AB3), faint = Color(0xFF4B5870),
        strong = Color(0xFF18233A), onStrong = Color(0xFFE8F1FF),
        accent = Color(0xFF29E3FF), accentDeep = Color(0xFF0FA9C7), onAccent = Color(0xFF031016),
        highlight = Color(0xFF29E3FF), onHighlight = Color(0xFF031016),
        mint = Color(0xFF39F5A0), sky = Color(0xFF4C8DFF), lilac = Color(0xFF6E7CFF), peach = Color(0xFFFFB020), night = Color(0xFF05080F),
        display = Chakra, displayWeight = FontWeight.Bold, text = Chakra, displayScale = 0.96f, tracking = 0f, caps = false,
        corners = Corners.CUT, radius = 0.5f, pillRound = false, packTone = 0.72f,
    )

    /** Streetwear drop: black, acid lime, tall condensed type, sharp corners. */
    val STREET = Palette(
        id = "street", name = "Street", tagline = "Black, acid lime, loud type", dark = true,
        bg = Color(0xFF0B0B0B), paper = Color(0xFF121212), card = Color(0xFF1A1A1A), line = Color(0xFF2B2B2B),
        ink = Color(0xFFF3F3EE), soft = Color(0xFFA2A29A), faint = Color(0xFF5B5B56),
        strong = Color(0xFFF3F3EE), onStrong = Color(0xFF0B0B0B),
        accent = Color(0xFFC6FF1A), accentDeep = Color(0xFF94C400), onAccent = Color(0xFF0B0B0B),
        highlight = Color(0xFFC6FF1A), onHighlight = Color(0xFF0B0B0B),
        mint = Color(0xFF2EE58C), sky = Color(0xFF3B7BFF), lilac = Color(0xFF8A8A84), peach = Color(0xFFFF5A1F), night = Color(0xFF050505),
        display = Anton, displayWeight = FontWeight.Normal, text = Barlow, displayScale = 1.12f, tracking = 0.4f, caps = true,
        corners = Corners.ROUND, radius = 0.22f, pillRound = false, packTone = 0.8f,
    )

    /** Editorial neo-brutalism: paper, black ink outlines, signal orange. Bold but neutral. */
    val PAPER = Palette(
        id = "paper", name = "Paper", tagline = "Bold ink on paper", dark = false,
        bg = Color(0xFFEEEAE1), paper = Color(0xFFF7F4EC), card = Color(0xFFFFFFFF), line = Color(0xFF151515),
        ink = Color(0xFF151515), soft = Color(0xFF56524B), faint = Color(0xFFA29D93),
        strong = Color(0xFF151515), onStrong = Color(0xFFF7F4EC),
        accent = Color(0xFFFF4F1F), accentDeep = Color(0xFF151515), onAccent = Color(0xFF151515),
        highlight = Color(0xFFFFD43B), onHighlight = Color(0xFF151515),
        mint = Color(0xFF34D399), sky = Color(0xFF5B8CFF), lilac = Color(0xFFC9C1B3), peach = Color(0xFFFF8A5B), night = Color(0xFF151515),
        display = SpaceGrotesk, displayWeight = FontWeight.Bold, text = SpaceGrotesk, displayScale = 0.95f, tracking = -1f, caps = false,
        corners = Corners.ROUND, radius = 0.5f, pillRound = true, hard = true,
    )

    val all = listOf(SWEET, ARCADE, STREET, PAPER)
    fun of(id: String?) = all.firstOrNull { it.id == id } ?: SWEET

    /** The live theme. Everything in [Ink], [Type] and [Shapes] reads it, so switching restyles the app at once. */
    var current by mutableStateOf(SWEET)
}

private val P get() = Themes.current

/** Theme colours. Names kept from the first (Sweet) design; each theme maps them to its own palette. */
object Ink {
    val cream get() = P.bg
    val paper get() = P.paper
    val card get() = P.card
    val ink get() = P.ink
    val soft get() = P.soft
    val faint get() = P.faint
    val line get() = P.line
    val strong get() = P.strong
    val onStrong get() = P.onStrong
    val accent get() = P.accent
    val berry get() = P.accent
    val berryDeep get() = P.accentDeep
    val onAccent get() = P.onAccent
    /** The accent as words and links: deepened just enough to read on the page and on cards. */
    val accentText: Color get() = readable(readable(P.accent, P.bg), P.card)
    val sun get() = P.highlight
    val onSun get() = P.onHighlight
    val mint get() = P.mint
    val sky get() = P.sky
    val lilac get() = P.lilac
    val peach get() = P.peach
    val night get() = P.night
    val onInk get() = P.bg
    val dark get() = P.dark
    val hard get() = P.hard

    /** A small highlight colour that reads on [strong] surfaces. */
    val onStrongAccent: Color get() = when {
        P.strong.luminance() > 0.5f -> P.onStrong.copy(alpha = 0.6f)
        P.id == "sweet" -> P.highlight
        else -> P.accent
    }

    /** Pack colours are pastel; dark themes sink them into the card colour so the app stays moody. */
    fun pack(c: Color): Color = if (P.packTone > 0f) androidx.compose.ui.graphics.lerp(c, P.card, P.packTone) else c

    /**
     * A coloured word on [bg] that stays easy to read: the same hue, pushed darker on light
     * surfaces (lighter on dark ones) until it clears [min]:1 contrast. Readable colours pass through.
     */
    fun readable(c: Color, bg: Color, min: Float = 4.5f): Color {
        val on = c.compositeOver(bg)
        if (contrast(on, bg) >= min) return on
        val to = if (bg.luminance() > 0.4f) Color.Black else Color.White
        var t = 0.1f
        while (t < 1f) {
            val k = androidx.compose.ui.graphics.lerp(on, to, t)
            if (contrast(k, bg) >= min) return k
            t += 0.05f
        }
        return to
    }

    fun contrast(a: Color, b: Color): Float {
        val la = a.luminance(); val lb = b.luminance()
        return (maxOf(la, lb) + 0.05f) / (minOf(la, lb) + 0.05f)
    }

    /** Text that sits on a (possibly toned) pack colour. */
    val onPack get() = if (P.packTone > 0f) P.ink else Color(0xFF2B2235)
}

/** Shape language per theme: round & soft, cut HUD corners, or sharp. */
object Shapes {
    fun r(dp: Int): CornerBasedShape = when (P.corners) {
        Corners.ROUND -> RoundedCornerShape((dp * P.radius).dp)
        Corners.CUT -> CutCornerShape((dp * P.radius).dp)
    }
    val pill: CornerBasedShape get() = when {
        P.corners == Corners.CUT -> CutCornerShape(9.dp)
        P.pillRound -> RoundedCornerShape(50)
        else -> RoundedCornerShape(4.dp)
    }
    val card get() = r(24)
    fun bottom(dp: Int): CornerBasedShape = when (P.corners) {
        Corners.ROUND -> RoundedCornerShape(bottomStart = (dp * P.radius).dp, bottomEnd = (dp * P.radius).dp)
        Corners.CUT -> CutCornerShape(bottomStart = (dp * P.radius).dp, bottomEnd = (dp * P.radius).dp)
    }
}

/** Headline text: Street shouts in caps. */
fun hd(s: String) = if (P.caps) s.uppercase() else s

object Type {
    private fun d(size: Float, line: Float, track: Float = 0f) = TextStyle(
        fontFamily = P.display, fontWeight = P.displayWeight,
        fontSize = (size * P.displayScale).sp, lineHeight = (line * P.displayScale).sp,
        letterSpacing = (track + P.tracking * size / 40f).sp,
    )
    val hero get() = d(40f, 42f, -0.2f)
    val h1 get() = d(30f, 33f, -0.1f)
    val h2 get() = d(22f, 26f)
    val h3 get() = TextStyle(
        fontFamily = if (P.caps) P.text else P.display, fontWeight = if (P.caps) FontWeight.Bold else FontWeight.Medium,
        fontSize = 18.sp, lineHeight = 22.sp,
    )
    val body get() = TextStyle(fontFamily = P.text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 21.sp)
    val small get() = TextStyle(fontFamily = P.text, fontWeight = FontWeight.Bold, fontSize = 13.sp, lineHeight = 17.sp)
    val tiny get() = TextStyle(fontFamily = P.text, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, lineHeight = 13.sp, letterSpacing = 0.6.sp)
    val button get() = TextStyle(
        fontFamily = if (P.caps) P.text else P.display, fontWeight = if (P.caps) FontWeight.ExtraBold else FontWeight.SemiBold,
        fontSize = 18.sp, lineHeight = 20.sp, letterSpacing = if (P.caps) 1.sp else 0.sp,
    )
}

@Composable
fun ThematicTheme(content: @Composable () -> Unit) {
    // follow the saved choice (the picker writes it to the store)
    val id = app.thematic.core.Store.settings.collectAsState().value.theme
    SideEffect { if (Themes.current.id != id) Themes.current = Themes.of(id) }
    val p = Themes.current
    val scheme = if (p.dark) darkColorScheme(
        primary = p.accent, onPrimary = p.onAccent, secondary = p.highlight, onSecondary = p.onHighlight,
        background = p.bg, onBackground = p.ink, surface = p.card, onSurface = p.ink,
        surfaceVariant = p.paper, onSurfaceVariant = p.soft, outline = p.line,
        surfaceContainerLow = p.card, surfaceContainer = p.card, surfaceContainerHigh = p.paper,
    ) else lightColorScheme(
        primary = p.accent, onPrimary = p.onAccent, secondary = p.highlight, onSecondary = p.onHighlight,
        background = p.bg, onBackground = p.ink, surface = p.card, onSurface = p.ink,
        surfaceVariant = p.paper, onSurfaceVariant = p.soft, outline = p.line,
        surfaceContainerLow = p.card, surfaceContainer = p.card, surfaceContainerHigh = p.paper,
    )
    MaterialTheme(
        colorScheme = scheme,
        typography = Typography(
            displayLarge = Type.hero, headlineLarge = Type.h1, headlineMedium = Type.h2, titleLarge = Type.h2,
            titleMedium = Type.h3, bodyLarge = Type.body, bodyMedium = Type.body, labelLarge = Type.small,
            labelMedium = Type.small, labelSmall = Type.tiny,
        ),
        content = content,
    )
}
