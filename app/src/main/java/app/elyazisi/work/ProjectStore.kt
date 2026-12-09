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

/** v1 belge bicimi; yalniz migrateV1 okur. */
@Serializable
data class Work(val pages: List<Page> = emptyList())

/** dir/projects/<id>/project.json + <pageId>.jpg. v1: dir/current/work.json. */
class ProjectStore(private val dir: File) {
    private val root = File(dir, "projects")
    private val json = Json { ignoreUnknownKeys = true }

    private fun safeName(n: String, what: String) =
        require(n.isNotEmpty() && n == File(n).name && '/' !in n && '\\' !in n && n != ".." && n != ".") { "gecersiz $what" }

    private fun projectDir(id: String): File {
        safeName(id, "id")
        return File(root, id)
    }

    /** Okunamayan project.json project.json.corrupt'a tasinir ve null doner. IO hatalari yayilir. */
    fun load(id: String): Project? {
        val f = File(projectDir(id), "project.json")
        if (!f.exists()) return null
        val text = f.readText()
        return try {
            json.decodeFromString<Project>(text)
        } catch (e: SerializationException) {
            backup(f)
        } catch (e: IllegalArgumentException) {
            backup(f)
        }
    }

    /** True once load() moved an unreadable project.json aside. */
    var recoveredFromCorrupt = false
        private set

    fun exists(id: String): Boolean = File(projectDir(id), "project.json").exists()

    private fun backup(f: File): Project? {
        var t = File(f.parentFile, "project.json.corrupt")
        var n = 1
        while (t.exists()) t = File(f.parentFile, "project.json.corrupt.${n++}")
        Files.move(f.toPath(), t.toPath())
        recoveredFromCorrupt = true
        return null
    }

    fun list(): List<Project> =
        root.listFiles { f -> f.isDirectory }.orEmpty().mapNotNull { runCatching { load(it.name) }.getOrNull() }.sortedByDescending { it.lastModifiedAt }

    /** Atomik yazar. Resim dosyalarina dokunmaz. */
    fun save(p: Project) = synchronized(StoreLock) {
        val d = projectDir(p.id).also { it.mkdirs() }
        val tmpFile = File(d, "project.json.tmp")
        java.io.FileOutputStream(tmpFile).use { it.write(json.encodeToString(p).toByteArray()); it.fd.sync() }
        val target = File(d, "project.json")
        try {
            Files.move(tmpFile.toPath(), target.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
        } catch (e: AtomicMoveNotSupportedException) {
            Files.move(tmpFile.toPath(), target.toPath(), REPLACE_EXISTING)
        }
    }

    fun create(name: String, now: Long): Project =
        Project(UUID.randomUUID().toString(), name, createdAt = now, lastModifiedAt = now, expiresAt = now + 7 * DAY_MS).also { save(it) }

    /** jpg'i yazar ve yeni Page dondurur; project.json'a EKLEMEZ, cagiran ekleyip save() cagirmali. */
    fun addImage(projectId: String, jpeg: ByteArray): Page {
        val d = projectDir(projectId).also { it.mkdirs() }
        val id = UUID.randomUUID().toString()
        val page = Page(id = id, imageFile = "$id.jpg")
        File(d, page.imageFile).writeBytes(jpeg)
        return page
    }

    fun imageBytes(projectId: String, page: Page): ByteArray = imagePath(projectId, page).readBytes()

    fun deleteImage(projectId: String, page: Page) {
        imagePath(projectId, page).delete()
    }

    private fun imagePath(projectId: String, page: Page): File {
        safeName(page.imageFile, "imageFile")
        return File(projectDir(projectId), page.imageFile)
    }

    fun delete(projectId: String) {
        synchronized(StoreLock) { projectDir(projectId).deleteRecursively() }
    }

    /** expiresAt <= now olanlari siler; silinen id'leri doner. */
    fun purgeExpired(now: Long): List<String> = synchronized(StoreLock) {
        list().filter { it.isExpired(now) }.map { it.id }.onEach { delete(it) }
    }

    /** v1 current/ -> yeni proje. Yarida kalmissa (migratedFromV1 proje var) yalniz current/ silinir. */
    fun migrateV1(now: Long): Project? {
        val cur = File(dir, "current")
        if (!cur.exists()) return null
        if (list().any { it.migratedFromV1 }) {
            cur.deleteRecursively()
            return null
        }
        val wf = File(cur, "work.json")
        val work = if (wf.exists()) try { json.decodeFromString<Work>(wf.readText()) } catch (e: SerializationException) { null } catch (e: IllegalArgumentException) { null } else null
        if (work == null || work.pages.isEmpty()) return null
        val p = Project(
            UUID.randomUUID().toString(), "Önceki çalışma", work.pages,
            createdAt = now, lastModifiedAt = now, expiresAt = now + 7 * DAY_MS, migratedFromV1 = true,
        )
        val d = projectDir(p.id).also { it.mkdirs() }
        try {
            for (pg in work.pages) {
                safeName(pg.imageFile, "imageFile")
                File(cur, pg.imageFile).copyTo(File(d, pg.imageFile), overwrite = true)
            }
            save(p)
        } catch (e: Exception) {
            d.deleteRecursively() // yeni dizin, henuz project.json yok; current/ dokunulmaz
            throw e
        }
        cur.deleteRecursively()
        return p
    }
}
