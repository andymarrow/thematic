package androidx.core.content.res

import android.content.Context
import android.graphics.Typeface

object ResourcesCompat {
    private val loaded = HashMap<Int, Typeface?>()

    /** The app's own font file for this id (the phone's res/font files ship inside the Mac app). */
    @JvmStatic fun getFont(@Suppress("UNUSED_PARAMETER") ctx: Context, id: Int): Typeface? = synchronized(loaded) {
        loaded.getOrPut(id) {
            val name = app.thematic.R.fontFile(id) ?: return@getOrPut null
            runCatching { ResourcesCompat::class.java.getResourceAsStream("/$name")?.use { Typeface.fromBytes(it.readBytes()) } }.getOrNull()
        }
    }
}
