package androidx.core.content

import android.content.Context
import android.net.Uri
import java.io.File

object FileProvider {
    @JvmStatic fun getUriForFile(@Suppress("UNUSED_PARAMETER") ctx: Context, @Suppress("UNUSED_PARAMETER") authority: String, file: File): Uri = Uri.fromFile(file)
}
