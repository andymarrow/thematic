package app.thematic.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.thematic.R

object Ink {
    val cream = Color(0xFFFFF6EA)
    val paper = Color(0xFFFFFCF7)
    val card = Color(0xFFFFFFFF)
    val ink = Color(0xFF2B2235)
    val soft = Color(0xFF6E6478)
    val faint = Color(0xFFB8AFC0)
    val line = Color(0xFFF0E6DA)
    val berry = Color(0xFFFF5C8A)
    val berryDeep = Color(0xFFD93A6A)
    val sun = Color(0xFFFFD24D)
    val mint = Color(0xFF7ED3A8)
    val sky = Color(0xFF8EC5FF)
    val lilac = Color(0xFFB9A4FF)
    val peach = Color(0xFFFFB38A)
    val night = Color(0xFF231B33)
}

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

object Type {
    val hero = TextStyle(fontFamily = Fredoka, fontWeight = FontWeight.SemiBold, fontSize = 40.sp, lineHeight = 42.sp, letterSpacing = (-0.5).sp)
    val h1 = TextStyle(fontFamily = Fredoka, fontWeight = FontWeight.SemiBold, fontSize = 30.sp, lineHeight = 33.sp, letterSpacing = (-0.3).sp)
    val h2 = TextStyle(fontFamily = Fredoka, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 26.sp)
    val h3 = TextStyle(fontFamily = Fredoka, fontWeight = FontWeight.Medium, fontSize = 18.sp, lineHeight = 22.sp)
    val body = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 21.sp)
    val small = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.Bold, fontSize = 13.sp, lineHeight = 17.sp)
    val tiny = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, lineHeight = 13.sp, letterSpacing = 0.6.sp)
    val button = TextStyle(fontFamily = Fredoka, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 20.sp)
}

@Composable
fun ThematicTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Ink.berry, onPrimary = Color.White,
            secondary = Ink.sun, onSecondary = Ink.ink,
            background = Ink.cream, onBackground = Ink.ink,
            surface = Ink.card, onSurface = Ink.ink,
            surfaceVariant = Ink.paper, onSurfaceVariant = Ink.soft,
            outline = Ink.line,
        ),
        typography = Typography(
            displayLarge = Type.hero, headlineLarge = Type.h1, headlineMedium = Type.h2, titleLarge = Type.h2,
            titleMedium = Type.h3, bodyLarge = Type.body, bodyMedium = Type.body, labelLarge = Type.small,
            labelMedium = Type.small, labelSmall = Type.tiny,
        ),
        content = content,
    )
}
