package app.thematic

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Phones older than Android 10 can't draw emoji added in 2019 or later: they show an empty box.
 * Bubbles, signposts and place chips are drawn straight onto a canvas, where nothing patches that,
 * so the app only uses emoji up to Emoji 11 (Android 9).
 */
class EmojiAgeTest {

    private fun tooNew(cp: Int) = cp in 0x1FA70..0x1FAFF ||
        cp in 0x1F6D5..0x1F6D7 || cp in 0x1F6DC..0x1F6DF || cp in 0x1F6FA..0x1F6FC ||
        cp in 0x1F7E0..0x1F7EB || cp == 0x1F7F0 ||
        cp in 0x1F90C..0x1F90F || cp == 0x1F93F ||
        cp in 0x1F971..0x1F972 || cp in 0x1F977..0x1F979 || cp == 0x1F97B ||
        cp in 0x1F9A3..0x1F9AF || cp in 0x1F9BA..0x1F9BF || cp in 0x1F9C3..0x1F9CF

    @Test
    fun onlyEmojiOldPhonesCanDraw() {
        val root = listOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }
        val bad = mutableListOf<String>()
        root.walkTopDown().filter { it.extension == "kt" }.forEach { f ->
            f.readLines().forEachIndexed { i, line ->
                var k = 0
                while (k < line.length) {
                    val cp = line.codePointAt(k)
                    if (tooNew(cp)) bad += "${f.name}:${i + 1} ${String(Character.toChars(cp))} U+${Integer.toHexString(cp).uppercase()}"
                    k += Character.charCount(cp)
                }
            }
        }
        assertTrue("Emoji too new for older phones:\n" + bad.joinToString("\n"), bad.isEmpty())
    }
}
