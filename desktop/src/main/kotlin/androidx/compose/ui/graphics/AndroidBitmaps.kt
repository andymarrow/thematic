package androidx.compose.ui.graphics

/** The phone's `bitmap.asImageBitmap()`: a picture drawn by the shared code, shown in Compose. */
fun android.graphics.Bitmap.asImageBitmap(): ImageBitmap = asImage().toComposeImageBitmap()
