package app.thematic

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.core.content.res.ResourcesCompat
import androidx.test.core.app.ApplicationProvider
import app.thematic.character.Packs
import app.thematic.core.Care
import app.thematic.engine.Together
import app.thematic.share.CardFonts
import app.thematic.share.CardPainter
import app.thematic.share.CardSize
import app.thematic.share.ShareCard
import app.thematic.share.Win
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/** Every kind of share card, in both sizes, laid out side by side to be judged by eye. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ShareCardTest {
    private val dir = File(System.getProperty("shots.dir") ?: "build/shots").also { it.mkdirs() }
    private val time = 1765625400000L // a Saturday in December

    private fun fonts(): CardFonts {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        return CardFonts(
            ResourcesCompat.getFont(ctx, R.font.fredoka_semibold)!!,
            ResourcesCompat.getFont(ctx, R.font.fredoka_medium)!!,
            ResourcesCompat.getFont(ctx, R.font.nunito_semibold)!!,
            ResourcesCompat.getFont(ctx, R.font.nunito_extrabold)!!,
        )
    }

    private fun m(id: String) = Packs.member(id)!!

    private fun sheet(name: String, cards: List<ShareCard>, size: CardSize) {
        val p = CardPainter(fonts())
        val scale = 0.5f
        val w = (size.w * scale).toInt(); val h = (size.h * scale).toInt()
        val out = Bitmap.createBitmap((w + 24) * cards.size + 24, h + 48, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(0xFF8E8A93.toInt())
        cards.forEachIndexed { i, card ->
            val b = p.paint(card, size)
            assertEquals(size.w, b.width); assertEquals(size.h, b.height)
            c.drawBitmap(Bitmap.createScaledBitmap(b, w, h, true), 24f + i * (w + 24), 24f, null)
            if (i == 0) FileOutputStream(File(dir, "$name-full.png")).use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        FileOutputStream(File(dir, "$name.png")).use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun characterCards() {
        val cards = listOf(
            ShareCard.Character(m("catcafe.biscuit"), level = 6, days = 23),
            ShareCard.Character(m("goodboys.sunny"), level = 3, days = 9, soul = true),
            ShareCard.Character(m("chillclub.momo"), level = 12, days = 61),
            ShareCard.Character(Packs.all.first { it.members.first().look.breed == null }.members.first(), level = 2, days = 1),
        )
        sheet("share-character", cards, CardSize.STORY)
        sheet("share-character-post", cards, CardSize.POST)
    }

    @Test
    fun momentCards() {
        val a = m("catcafe.biscuit"); val b = m("catcafe.socks")
        val cards = Together.entries.map { k ->
            ShareCard.Moment(a, b, k, "${a.name} and ${b.name} had a ${k.label.lowercase()}", time)
        }
        sheet("share-moments", cards.take(5), CardSize.STORY)
        sheet("share-moments-b", cards.drop(5), CardSize.STORY)
        sheet("share-moments-post", cards.take(3), CardSize.POST)
    }

    @Test
    fun achievementCards() {
        val cards = listOf(
            ShareCard.Achievement(Win.STREAK, 30, m("catcafe.biscuit"), time = time),
            ShareCard.Achievement(Win.LEVEL, 10, m("goodboys.sunny"), time = time),
            ShareCard.Achievement(Win.BEST_FRIENDS, 0, m("chillclub.momo"), m("chillclub.ember"), time = time),
            ShareCard.Keepsake(m("catcafe.patches"), Care.MEMORIES[2], time),
        )
        sheet("share-wins", cards, CardSize.STORY)
        sheet("share-wins-post", cards, CardSize.POST)
    }
}
