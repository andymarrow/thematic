package app.thematic.desktop

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import app.thematic.core.SquadSlot
import app.thematic.core.Store
import app.thematic.net.Notes
import app.thematic.net.Supa
import app.thematic.ui.App
import app.thematic.ui.LocalWishPics
import app.thematic.ui.Pic
import app.thematic.ui.ThematicTheme
import app.thematic.ui.shrinkPicture
import java.awt.BasicStroke
import java.awt.Color
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * "Tell us" with pictures, in a laptop's maximised window (1280 x 650 inside it), on Linux Mint.
 * Pictures in build/screens/tellus-*.png.
 */
@OptIn(ExperimentalTestApi::class)
class TellUsTest {
    companion object {
        init {
            System.setProperty("floofs.os", "linux")
            val home = File("build/test-home-tellus").apply { deleteRecursively(); mkdirs() }
            System.setProperty("user.home", home.absolutePath)
        }
    }

    /** A made-up photo: a flat hat on a coloured wall, [w] x [h], as PNG (or JPEG) bytes. */
    private fun photo(w: Int, h: Int, wall: Color, hat: Color, png: Boolean = true): ByteArray {
        val b = BufferedImage(w, h, if (png) BufferedImage.TYPE_INT_ARGB else BufferedImage.TYPE_INT_RGB)
        b.createGraphics().apply {
            setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            color = wall; fillRect(0, 0, w, h)
            // noise, so the JPEG has something to chew on like a real photo
            val r = java.util.Random(7)
            repeat(w * h / 40) { color = Color(r.nextInt(255), r.nextInt(255), r.nextInt(255), 60); fillRect(r.nextInt(w), r.nextInt(h), 3, 3) }
            color = hat
            fillOval(w / 5, h * 11 / 20, w * 3 / 5, h / 7)
            fillRoundRect(w * 3 / 10, h / 4, w * 2 / 5, h * 7 / 20, w / 10, w / 10)
            color = Color.WHITE; stroke = BasicStroke(w / 60f); drawLine(w * 3 / 10, h / 2, w * 7 / 10, h / 2)
            dispose()
        }
        val out = ByteArrayOutputStream()
        ImageIO.write(b, if (png) "png" else "jpg", out)
        return out.toByteArray()
    }

    private fun DesktopComposeUiTest.shot(name: String) {
        mainClock.advanceTimeBy(1200)
        val img = onRoot().captureToImage().toAwtImage()
        File("build/screens").mkdirs()
        ImageIO.write(img, "png", File("build/screens/tellus-$name.png"))
    }

    @Test
    fun picturesAreMadeSmall() {
        // a big photo comes out no longer than 1280 on its longest side and under 700 KB
        val big = shrinkPicture(photo(4000, 3000, Color(0x8FB8DE), Color(0xC0392B), png = false))
        assertNotNull(big)
        val read = ImageIO.read(big.jpeg.inputStream())
        assertEquals(1280, maxOf(read.width, read.height))
        assertEquals(960, minOf(read.width, read.height))
        assertTrue(big.jpeg.size <= Notes.PIC_MAX, "${big.jpeg.size} bytes")
        assertEquals(0xFF.toByte(), big.jpeg[0]); assertEquals(0xD8.toByte(), big.jpeg[1])
        // a small one keeps its size; see-through becomes white, not black
        val small = shrinkPicture(photo(300, 200, Color(0, 0, 0, 0), Color(0x2E86DE)))!!
        val s = ImageIO.read(small.jpeg.inputStream())
        assertEquals(300, s.width); assertEquals(200, s.height)
        assertTrue(Color(s.getRGB(2, 2)).red > 200, "white corners")
        // not a picture at all
        assertEquals(null, shrinkPicture("hello".toByteArray()))
    }

    @Test
    fun tellUsWithTwoPictures() = runDesktopComposeUiTest(1280, 650) {
        Supa.base = "https://example.supabase.co"; Supa.key = "test"
        Store.init(MacContext)
        Store.overlayMode.value = "accessibility"
        val starter = Life.starterSquad()
        Store.update { s -> s.copy(onboarded = true, themePicked = true, live = true, squad = starter.map { SquadSlot(it.id, it.spot) }) }
        val pics = mutableStateListOf<Pic>()
        pics += shrinkPicture(photo(1600, 1200, Color(0xF3D9B1), Color(0x6C5CE7)))!!
        pics += shrinkPicture(photo(900, 1400, Color(0xBEE3DB), Color(0xE17055), png = false))!!
        mainClock.autoAdvance = false
        setContent { MacHost { ThematicTheme { CompositionLocalProvider(LocalWishPics provides pics) { App() } } } }
        mainClock.advanceTimeBy(600)
        Store.openRoute.value = "wish"
        repeat(4) { mainClock.advanceTimeBy(400); Thread.sleep(200) }
        onAllNodesWithTag("wish-pic").assertCountEquals(2)
        onAllNodesWithTag("wish-pic-add").assertCountEquals(1)
        shot("two-pictures")
        // × takes one out again, and its place becomes a "+"
        onAllNodesWithTag("wish-pic-remove")[0].performClick()
        mainClock.advanceTimeBy(400)
        onAllNodesWithTag("wish-pic").assertCountEquals(1)
        onAllNodesWithTag("wish-pic-add").assertCountEquals(2)
        // a picture alone is enough to send
        onNodeWithTag("wish-send").assertExists()
        shot("one-picture")
    }
}
