package app.elyazisi.work

import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.util.UUID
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

    fun load(): Work = try {
        json.decodeFromString<Work>(File(current, "work.json").readText())
    } catch (e: Exception) {
        Work()
    }

    /** Atomik yazar; sayfalarin referans vermedigi jpg dosyalarini siler. */
    fun save(work: Work) {
        current.mkdirs()
        val tmp = File(current, "work.json.tmp")
        tmp.writeText(json.encodeToString(work))
        val target = File(current, "work.json")
        try {
            Files.move(tmp.toPath(), target.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
        } catch (e: AtomicMoveNotSupportedException) {
            Files.move(tmp.toPath(), target.toPath(), REPLACE_EXISTING)
        }
        val keep = work.pages.map { it.imageFile }.toSet()
        current.listFiles { f -> f.extension == "jpg" && f.name !in keep }?.forEach { it.delete() }
    }

    /** jpg'i yazar ve yeni Page dondurur; work.json'a EKLEMEZ, cagiran ekleyip save() cagirmali. */
    fun addImage(jpeg: ByteArray): Page {
        current.mkdirs()
        val id = UUID.randomUUID().toString()
        val page = Page(id = id, imageFile = "$id.jpg")
        File(current, page.imageFile).writeBytes(jpeg)
        return page
    }

    fun imageBytes(page: Page): ByteArray = File(current, page.imageFile).readBytes()

    fun clear() {
        current.deleteRecursively()
    }
}
