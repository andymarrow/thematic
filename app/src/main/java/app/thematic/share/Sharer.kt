package app.thematic.share

import android.app.Activity
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import app.thematic.R
import java.io.File
import java.io.FileOutputStream

/** Hands a card to the share sheet, or keeps it in the phone's Pictures. Nothing is uploaded by us. */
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

    /** Opens the share sheet with [bmp]. */
    fun share(ctx: Context, bmp: Bitmap, name: String, text: String? = null) {
        val dir = File(ctx.cacheDir, "cards").apply { mkdirs() }
        // yesterday's cards aren't needed any more
        dir.listFiles()?.forEach { if (System.currentTimeMillis() - it.lastModified() > 86_400_000L) it.delete() }
        val f = File(dir, clean(name) + ".png")
        FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".share", f)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            if (text != null) putExtra(Intent.EXTRA_TEXT, text)
            clipData = ClipData.newRawUri(null, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(send, null)
        if (ctx !is Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(chooser)
    }

    /** Saving straight to Pictures needs no permission from Android 10 on. */
    val canSave get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

    /** Keeps [bmp] in Pictures/Floofs. True if it worked. */
    fun save(ctx: Context, bmp: Bitmap, name: String): Boolean {
        if (!canSave) return false
        return runCatching {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, clean(name) + "-" + System.currentTimeMillis() / 1000 + ".png")
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Floofs")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val r = ctx.contentResolver
            val uri = r.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
            r.openOutputStream(uri)?.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } ?: return false
            values.clear(); values.put(MediaStore.Images.Media.IS_PENDING, 0)
            r.update(uri, values, null, null)
            true
        }.getOrDefault(false)
    }
}
