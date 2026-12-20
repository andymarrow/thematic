package app.thematic.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import app.thematic.net.Notes
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Pictures for "Tell us", the phone's way (the computer app has its own version of this file, PickPicture.kt).

/**
 * The phone's photo picker (it offers the camera too). Call the answer with how many still fit; what's chosen comes
 * back to [got] made small, with how many couldn't be used.
 */
@Composable
internal fun rememberPictureChooser(got: (List<Pic>, Int) -> Unit): (Int) -> Unit {
    val ctx = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val answer by rememberUpdatedState(got)
    var room by remember { mutableIntStateOf(Notes.PICS) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(Notes.PICS)) { uris ->
        val chosen = uris.take(room)
        if (chosen.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            val made = withContext(Dispatchers.Default) { chosen.map { runCatching { shrink(ctx, it) }.getOrNull() } }
            answer(made.filterNotNull(), made.count { it == null })
        }
    }
    return remember(launcher) {
        { r: Int ->
            room = r
            if (r > 0) runCatching { launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
        }
    }
}

/** Pictures dropped from elsewhere: only the computer has that. */
@Suppress("UNUSED_PARAMETER")
internal fun Modifier.pictureDrop(room: () -> Int, over: (Boolean) -> Unit, got: (List<Pic>, Int) -> Unit): Modifier = this

/** The picture made small enough to send, or null if it can't be read or stays too big. */
private fun shrink(ctx: Context, uri: Uri): Pic? {
    val full = decode(ctx, uri, Notes.PIC_SIDE) ?: return null
    var side = Notes.PIC_SIDE
    var quality = 80
    repeat(4) {
        val small = fit(full, side)
        val out = ByteArrayOutputStream()
        small.compress(Bitmap.CompressFormat.JPEG, quality, out)
        if (out.size() <= Notes.PIC_MAX) return Pic(out.toByteArray(), fit(small, 320).asImageBitmap())
        if (quality > 60) quality = 60 else side = side * 3 / 4
    }
    return null
}

/** Read at no more than twice [side] (turned the right way up where the phone can), so a big photo never fills memory. */
private fun decode(ctx: Context, uri: Uri, side: Int): Bitmap? {
    if (Build.VERSION.SDK_INT >= 28) {
        val src = ImageDecoder.createSource(ctx.contentResolver, uri)
        return ImageDecoder.decodeBitmap(src) { d, info, _ ->
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            d.setTargetSampleSize(sample(max(info.size.width, info.size.height), side))
        }
    }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    val opts = BitmapFactory.Options().apply { inSampleSize = sample(max(bounds.outWidth, bounds.outHeight), side) }
    return ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
}

private fun sample(longest: Int, side: Int): Int {
    var n = 1
    while (longest / (n * 2) >= side) n *= 2
    return n
}

/** [b] no longer than [side] on its longest side, on white (a see-through picture would turn black otherwise). */
private fun fit(b: Bitmap, side: Int): Bitmap {
    val s = minOf(1f, side.toFloat() / max(b.width, b.height))
    val w = max(1, (b.width * s).roundToInt())
    val h = max(1, (b.height * s).roundToInt())
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    Canvas(out).apply {
        drawColor(Color.WHITE)
        drawBitmap(b, null, Rect(0, 0, w, h), Paint(Paint.FILTER_BITMAP_FLAG))
    }
    return out
}
