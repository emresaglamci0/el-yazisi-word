package app.elyazisi.ui

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import app.elyazisi.work.Page
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val MAX_BYTES = 4 * 1024 * 1024
private const val MAX_EDGE = 2000

/** Reads a scanned JPEG; if it is over 4 MB, re-encodes it at most 2000 px on the long edge. Blocking. */
fun scannedJpeg(resolver: ContentResolver, uri: Uri): ByteArray {
    val bytes = (resolver.openInputStream(uri) ?: throw IOException("cannot open $uri")).use { it.readBytes() }
    if (bytes.size <= MAX_BYTES) return bytes
    val bmp = decodeSampled(bytes, MAX_EDGE) ?: return bytes
    val long = maxOf(bmp.width, bmp.height)
    val scaled = if (long <= MAX_EDGE) bmp
    else Bitmap.createScaledBitmap(bmp, bmp.width * MAX_EDGE / long, bmp.height * MAX_EDGE / long, true)
    return ByteArrayOutputStream().also { scaled.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
}

/** Decodes with the largest power-of-two sample that keeps the long edge >= [edge]; with [atMost], the smallest that brings it <= [edge]. */
private fun decodeSampled(bytes: ByteArray, edge: Int, atMost: Boolean = false): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    val long = maxOf(bounds.outWidth, bounds.outHeight)
    if (atMost) while (long / sample > edge) sample *= 2
    else while (long / (sample * 2) >= edge) sample *= 2
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
}

/** The page image decoded for [edge] px, cropped to fill; a lined blank sheet while loading or if unreadable. */
@Composable
fun PageImage(page: Page?, load: (Page) -> ByteArray, modifier: Modifier = Modifier, edge: Int = 400, scale: ContentScale = ContentScale.Crop, atMost: Boolean = false) {
    val image by produceState<ImageBitmap?>(null, page?.id, edge) {
        value = page?.let {
            withContext(Dispatchers.IO) {
                try { decodeSampled(load(it), edge, atMost)?.asImageBitmap() } catch (e: IOException) { null }
            }
        }
    }
    val img = image
    if (img != null) Image(img, contentDescription = null, modifier = modifier, contentScale = scale)
    else BlankSheet(modifier)
}
