package app.thematic.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.awtTransferable
import androidx.compose.ui.graphics.toComposeImageBitmap
import app.thematic.net.Notes
import java.awt.FileDialog
import java.awt.Frame
import java.awt.KeyboardFocusManager
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface

// Pictures for "Tell us", the computer's way: the system's own file window, or pictures dragged onto the card.
// (The phone's version of this file is app/.../ui/PhonePicture.kt.)

/** The kinds of picture the computer can read (Skia, which draws the app, reads them all). */
private val KINDS = listOf("jpg", "jpeg", "png", "webp", "gif", "bmp")

/** Anything bigger than this on disk isn't a picture anyone means to send. */
private const val LARGEST_FILE = 60L * 1024 * 1024

/**
 * Opens the computer's own window for choosing pictures. Call the answer with how many still fit; what's chosen
 * comes back to [got] made small, with how many couldn't be used.
 */
@Composable
internal fun rememberPictureChooser(got: (List<Pic>, Int) -> Unit): (Int) -> Unit {
    val scope = rememberCoroutineScope()
    val answer by rememberUpdatedState(got)
    return remember {
        { room: Int ->
            if (room > 0) {
                val files = runCatching { choose() }.getOrDefault(emptyList()).take(room)
                if (files.isNotEmpty()) scope.read(files.map { f -> { readFile(f) } }) { p, m -> answer(p, m) }
            }
        }
    }
}

/** Pictures dragged onto this from a folder or a web page; [over] says while one is held above it. */
@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
internal fun Modifier.pictureDrop(room: () -> Int, over: (Boolean) -> Unit, got: (List<Pic>, Int) -> Unit): Modifier = composed {
    val scope = rememberCoroutineScope()
    val roomNow by rememberUpdatedState(room)
    val overNow by rememberUpdatedState(over)
    val answer by rememberUpdatedState(got)
    val target = remember {
        object : DragAndDropTarget {
            override fun onEntered(event: DragAndDropEvent) = overNow(true)
            override fun onExited(event: DragAndDropEvent) = overNow(false)
            override fun onEnded(event: DragAndDropEvent) = overNow(false)
            override fun onDrop(event: DragAndDropEvent): Boolean {
                overNow(false)
                val n = roomNow()
                if (n <= 0) return false
                val jobs = dropped(event.awtTransferable).take(n)
                if (jobs.isEmpty()) return false
                scope.read(jobs) { p, m -> answer(p, m) }
                return true
            }
        }
    }
    dragAndDropTarget(shouldStartDragAndDrop = { e -> holdsPictures(e.awtTransferable) }, target = target)
}

/** Makes each picture small away from the screen's thread, then hands them over on it. */
private fun CoroutineScope.read(jobs: List<() -> Pic?>, got: (List<Pic>, Int) -> Unit) {
    launch {
        val made = withContext(Dispatchers.IO) { jobs.map { runCatching { it() }.getOrNull() } }
        got(made.filterNotNull(), made.count { it == null })
    }
}

private fun choose(): List<File> {
    val owner = KeyboardFocusManager.getCurrentKeyboardFocusManager().activeWindow as? Frame
    val d = FileDialog(owner, "", FileDialog.LOAD)
    d.isMultipleMode = true
    d.setFilenameFilter { _, name -> name.substringAfterLast('.', "").lowercase() in KINDS }
    // Windows' window ignores the filter above and goes by this instead
    if (IS_WINDOWS) d.file = KINDS.joinToString(";") { "*.$it" }
    d.isVisible = true
    return d.files.orEmpty().toList()
}

private fun holdsPictures(t: Transferable): Boolean =
    t.isDataFlavorSupported(DataFlavor.javaFileListFlavor) || t.isDataFlavorSupported(DataFlavor.imageFlavor)

/** What was dropped: picture files (anything else is left out), or a picture itself, dragged from a web page. */
private fun dropped(t: Transferable): List<() -> Pic?> {
    val files = runCatching { (t.getTransferData(DataFlavor.javaFileListFlavor) as List<*>).filterIsInstance<File>() }.getOrNull()
    if (files != null) return files.filter { it.extension.lowercase() in KINDS }.map { f -> { readFile(f) } }
    val image = runCatching { t.getTransferData(DataFlavor.imageFlavor) as? java.awt.Image }.getOrNull() ?: return emptyList()
    return listOf { readAwt(image) }
}

private fun readFile(f: File): Pic? = if (f.length() in 1..LARGEST_FILE) shrinkPicture(f.readBytes()) else null

private fun readAwt(image: java.awt.Image): Pic? {
    val w = image.getWidth(null)
    val h = image.getHeight(null)
    if (w <= 0 || h <= 0) return null
    val b = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB)
    b.createGraphics().apply { drawImage(image, 0, 0, null); dispose() }
    val out = ByteArrayOutputStream()
    ImageIO.write(b, "png", out)
    return shrinkPicture(out.toByteArray())
}

/** A picture (any kind the computer reads) made small enough to send as a JPEG, or null if it can't be. */
internal fun shrinkPicture(bytes: ByteArray): Pic? {
    val full = runCatching { Image.makeFromEncoded(bytes) }.getOrNull() ?: return null
    full.use { src ->
        var side = Notes.PIC_SIDE
        var quality = 80
        repeat(4) {
            val small = fit(src, side)
            val out = small.encodeToData(EncodedImageFormat.JPEG, quality)?.bytes
            if (out != null && out.size <= Notes.PIC_MAX) {
                val thumb = fit(small, 320)
                small.close()
                return Pic(out, thumb.toComposeImageBitmap())
            }
            small.close()
            if (quality > 60) quality = 60 else side = side * 3 / 4
        }
    }
    return null
}

/** [src] no longer than [side] on its longest side, on white (JPEG has no see-through). */
private fun fit(src: Image, side: Int): Image {
    val s = minOf(1f, side.toFloat() / max(src.width, src.height))
    val w = max(1, (src.width * s).roundToInt())
    val h = max(1, (src.height * s).roundToInt())
    Surface.makeRasterN32Premul(w, h).use { surface ->
        surface.canvas.clear(0xFFFFFFFF.toInt())
        surface.canvas.drawImageRect(
            src, Rect.makeWH(src.width.toFloat(), src.height.toFloat()), Rect.makeWH(w.toFloat(), h.toFloat()),
            FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR), null, true,
        )
        return surface.makeImageSnapshot()
    }
}
