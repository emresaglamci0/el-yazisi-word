package app.elyazisi.work

import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.util.UUID
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

enum class PageStatus { PENDING, DONE, FAILED }

@Serializable
data class Page(
    val id: String,
    val imageFile: String,
    val text: String = "",
    val status: PageStatus = PageStatus.PENDING,
)

@Serializable
data class Work(val pages: List<Page> = emptyList())

/** Tek belge: dir/current/work.json + dir/current/<id>.jpg. */
class WorkStore(dir: File) {
    private val current = File(dir, "current")
    private val json = Json { ignoreUnknownKeys = true }

    /** True once load() moved an unreadable work.json aside. */
    var recoveredFromCorrupt = false
        private set

    /** work.json yoksa bos Work; ayristirilamazsa work.json.corrupt'a tasir ve bos Work doner. IO hatalari yayilir. */
    fun load(): Work {
        val f = File(current, "work.json")
        if (!f.exists()) return Work()
        val text = f.readText()
        return try {
            json.decodeFromString<Work>(text)
        } catch (e: SerializationException) {
            Files.move(f.toPath(), File(current, "work.json.corrupt").toPath(), REPLACE_EXISTING)
            recoveredFromCorrupt = true
            Work()
        } catch (e: IllegalArgumentException) {
            Files.move(f.toPath(), File(current, "work.json.corrupt").toPath(), REPLACE_EXISTING)
            recoveredFromCorrupt = true
            Work()
        }
    }

    /** Atomik yazar. Resim dosyalarina dokunmaz (bkz. deleteImage). */
    fun save(work: Work) {
        current.mkdirs()
        val tmp = File(current, "work.json.tmp")
        java.io.FileOutputStream(tmp).use { it.write(json.encodeToString(work).toByteArray()); it.fd.sync() }
        val target = File(current, "work.json")
        try {
            Files.move(tmp.toPath(), target.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
        } catch (e: AtomicMoveNotSupportedException) {
            Files.move(tmp.toPath(), target.toPath(), REPLACE_EXISTING)
        }
    }

    /** jpg'i yazar ve yeni Page dondurur; work.json'a EKLEMEZ, cagiran ekleyip save() cagirmali. */
    fun addImage(jpeg: ByteArray): Page {
        current.mkdirs()
        val id = UUID.randomUUID().toString()
        val page = Page(id = id, imageFile = "$id.jpg")
        File(current, page.imageFile).writeBytes(jpeg)
        return page
    }

    fun imageBytes(page: Page): ByteArray = imagePath(page).readBytes()

    /** Yalnizca bu sayfanin jpg'ini siler. */
    fun deleteImage(page: Page) {
        imagePath(page).delete()
    }

    private fun imagePath(page: Page): File {
        val n = page.imageFile
        require(n == File(n).name && '/' !in n && '\\' !in n && n != "..") { "gecersiz imageFile" }
        return File(current, n)
    }

    fun clear() {
        current.deleteRecursively()
    }
}
