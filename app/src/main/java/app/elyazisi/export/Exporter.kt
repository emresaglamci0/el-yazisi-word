package app.elyazisi.export

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File
import java.io.OutputStream
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

const val MIME_DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
const val MIME_PDF = "application/pdf"

// No properties here: keeps the object init free of Android classes for the JVM unit test.
object Exporter {
    fun fileName(now: LocalDateTime, ext: String): String =
        "elyazisi-${now.format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmm"))}.$ext"

    /**
     * Saves into the public Downloads folder and returns a Uri usable for sharing.
     * On API 26-28 the caller must already hold WRITE_EXTERNAL_STORAGE (runtime permission).
     */
    fun saveToDownloads(context: Context, name: String, mime: String, write: (OutputStream) -> Unit): Uri {
        if (Build.VERSION.SDK_INT < 29) {
            val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            dir.mkdirs()
            val file = File(dir, name)
            file.outputStream().use(write)
            return FileProvider.getUriForFile(context, "app.elyazisi.files", file)
        }
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, mime)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw java.io.IOException("MediaStore insert failed")
        try {
            (resolver.openOutputStream(uri) ?: throw java.io.IOException("openOutputStream null")).use(write)
            resolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
        } catch (e: Throwable) {
            resolver.delete(uri, null, null)
            throw e
        }
        return uri
    }

    fun share(context: Context, uri: Uri, mime: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(send, null)
        if (context !is Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }
}
