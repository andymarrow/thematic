package app.thematic.share

import android.content.Context
import android.graphics.Bitmap
import androidx.core.content.res.ResourcesCompat
import app.thematic.R
import java.io.File

/** On a Mac a card goes to Pictures/Floofs and is shown in Finder, ready to drop into a message or a post. */
object Sharer {
    @Volatile private var fonts: CardFonts? = null

    fun fonts(ctx: Context): CardFonts = fonts ?: runCatching {
        CardFonts(
            ResourcesCompat.getFont(ctx, R.font.fredoka_semibold)!!,
            ResourcesCompat.getFont(ctx, R.font.fredoka_medium)!!,
            ResourcesCompat.getFont(ctx, R.font.nunito_semibold)!!,
            ResourcesCompat.getFont(ctx, R.font.nunito_extrabold)!!,
        )
    }.getOrDefault(CardFonts.fallback).also { fonts = it }

    private fun clean(name: String) = name.replace(Regex("[^A-Za-z0-9_-]+"), "-").trim('-').ifEmpty { "floofs" }

    private fun write(bmp: Bitmap, name: String): File {
        val dir = File(System.getProperty("user.home"), "Pictures/Floofs").apply { mkdirs() }
        val f = File(dir, clean(name) + "-" + System.currentTimeMillis() / 1000 + ".png")
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return f
    }

    fun share(ctx: Context, bmp: Bitmap, name: String, text: String? = null) {
        val f = runCatching { write(bmp, name) }.getOrNull() ?: return
        // show the picture where it was saved: Finder on a Mac, File Explorer (with it selected) on Windows
        runCatching {
            if (app.thematic.desktop.isWindows) ProcessBuilder("explorer.exe", "/select,", f.absolutePath).start()
            // Linux: the folder it's in, in the desktop's own file manager
            else if (app.thematic.desktop.isLinux) ProcessBuilder("xdg-open", f.parentFile.absolutePath).start()
            else ProcessBuilder("open", "-R", f.absolutePath).start()
        }
        if (text != null) runCatching {
            java.awt.Toolkit.getDefaultToolkit().systemClipboard.setContents(java.awt.datatransfer.StringSelection(text), null)
        }
    }

    val canSave get() = true

    fun save(ctx: Context, bmp: Bitmap, name: String): Boolean = runCatching { write(bmp, name); true }.getOrDefault(false)
}
