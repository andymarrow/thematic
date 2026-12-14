package app.thematic

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import app.thematic.character.Packs
import app.thematic.character.Prop
import app.thematic.character.PropPainter
import app.thematic.core.Store
import app.thematic.engine.Act
import app.thematic.engine.Portrait
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Still pictures (faces, memories, share cards, the widget) are drawn on background threads while the
 * screen draws the same props on the main thread. When they shared one set of pens and shapes, two
 * threads changing a shape at once crashed the whole app inside Android's drawing code (seen as a test
 * run dying in native drawPath, from a memory polaroid drawing a heart). Draw from many threads at once:
 * nothing may crash and every picture must come out.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DrawThreadsTest {
    @Test
    fun picturesAndTheScreenDrawAtOnce() {
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        Store.init(ctx)
        val members = Packs.all.take(4).flatMap { it.members }.take(8)
        val props = listOf(Prop.HEART, Prop.LETTER, Prop.MUSIC, Prop.COFFEE, Prop.SPARKLE)
        val pool = Executors.newFixedThreadPool(4)
        val start = CountDownLatch(1)
        val made = AtomicInteger()
        val failed = AtomicInteger()
        repeat(4) { t ->
            pool.execute {
                start.await()
                repeat(12) { i ->
                    try {
                        val m = members[(t * 3 + i) % members.size]
                        val prop = props[(t + i) % props.size]
                        val b = Portrait.snap(m, 160, 200, if (prop == Prop.HEART) Act.LOVE else Act.IDLE, prop)
                        if (b.width == 160) made.incrementAndGet()
                        b.recycle()
                        // and props straight onto a canvas, like the screen does, from this thread too
                        val c = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
                        repeat(20) { k -> PropPainter.draw(Canvas(c), props[k % props.size], 32f, 32f, 24f, 0xFFFF6B8B.toInt(), null, "hi", k * 0.1f, 1f, 0xFF2B2235.toInt(), 1.5f, true, 1f) }
                        c.recycle()
                    } catch (e: Throwable) { failed.incrementAndGet(); e.printStackTrace() }
                }
            }
        }
        start.countDown()
        // the "screen": the main thread draws the same props the whole time
        val screen = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(screen)
        pool.shutdown()
        var k = 0
        while (!pool.isTerminated) {
            PropPainter.draw(canvas, props[k % props.size], 48f, 48f, 30f, 0xFF7FB2FF.toInt(), null, "yo", k * 0.05f, -1f, 0xFF2B2235.toInt(), 2f, true, 1f)
            k++
            if (k > 400_000) break
        }
        pool.awaitTermination(2, TimeUnit.MINUTES)
        assertEquals("nothing failed", 0, failed.get())
        assertEquals("every picture came out", 48, made.get())
    }
}
