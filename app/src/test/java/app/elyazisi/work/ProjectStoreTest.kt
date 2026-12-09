package app.elyazisi.work

import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ProjectStoreTest {
    @get:Rule val tmp = TemporaryFolder()
    private val now = 1_000_000_000_000L
    private fun store() = ProjectStore(tmp.root)
    private fun pdir(id: String) = File(tmp.root, "projects/$id")

    @Test fun createSaveLoadRoundTrip() {
        val s = store()
        val c = s.create("A", now)
        assertEquals(now + 7 * DAY_MS, c.expiresAt)
        val img = s.addImage(c.id, byteArrayOf(1, 2))
        val p = c.copy(pages = listOf(img.copy(text = "merhaba", status = PageStatus.DONE)))
        s.save(p)
        assertEquals(p, store().load(c.id))
        assertArrayEquals(byteArrayOf(1, 2), s.imageBytes(c.id, img))
        assertNull(s.load("yok"))
    }

    @Test fun listSortedByLastModifiedDesc() {
        val s = store()
        val a = s.create("a", now)
        val b = s.create("b", now)
        s.save(a.copy(lastModifiedAt = 10))
        s.save(b.copy(lastModifiedAt = 20))
        assertEquals(listOf(b.id, a.id), s.list().map { it.id })
    }

    @Test fun corruptProjectIsSkippedAndBackedUp() {
        val s = store()
        val ok = s.create("ok", now)
        val d = pdir("bad").also { it.mkdirs() }
        File(d, "project.json").writeText("{bozuk")
        pdir("empty").mkdirs()
        assertEquals(listOf(ok.id), s.list().map { it.id })
        assertTrue(File(d, "project.json.corrupt").exists())
        assertFalse(File(d, "project.json").exists())
    }

    @Test fun deleteRemovesFolder() {
        val s = store()
        val p = s.create("a", now)
        s.delete(p.id)
        assertFalse(pdir(p.id).exists())
    }

    @Test fun deleteImageRemovesOnlyThatFile() {
        val s = store()
        val p = s.create("a", now)
        val a = s.addImage(p.id, byteArrayOf(1))
        val b = s.addImage(p.id, byteArrayOf(2))
        s.deleteImage(p.id, a)
        assertFalse(File(pdir(p.id), a.imageFile).exists())
        assertTrue(File(pdir(p.id), b.imageFile).exists())
    }

    @Test fun rejectsTraversalIds() {
        val s = store()
        val p = s.create("a", now)
        assertThrows(IllegalArgumentException::class.java) { s.load("../x") }
        assertThrows(IllegalArgumentException::class.java) { s.delete("../x") }
        assertThrows(IllegalArgumentException::class.java) { s.addImage("../x", byteArrayOf(1)) }
        for (name in listOf("../x.jpg", "a/b.jpg", "a\\b.jpg", "..")) {
            val pg = Page("i", name)
            assertThrows(IllegalArgumentException::class.java) { s.imageBytes(p.id, pg) }
            assertThrows(IllegalArgumentException::class.java) { s.deleteImage(p.id, pg) }
        }
    }

    @Test fun purgeAtExactBoundary() {
        val s = store()
        val a = s.create("a", now).also { s.save(it.copy(expiresAt = now)) }
        val b = s.create("b", now).also { s.save(it.copy(expiresAt = now + 1)) }
        assertEquals(listOf(a.id), s.purgeExpired(now))
        assertNull(s.load(a.id))
        assertNotNull(s.load(b.id))
    }

    private fun v1(): List<Page> {
        val cur = File(tmp.root, "current").also { it.mkdirs() }
        val pages = listOf(Page("1", "1.jpg", "bir", PageStatus.DONE), Page("2", "2.jpg", "iki", PageStatus.DONE))
        File(cur, "1.jpg").writeBytes(byteArrayOf(1))
        File(cur, "2.jpg").writeBytes(byteArrayOf(2))
        File(cur, "work.json").writeText(kotlinx.serialization.json.Json.encodeToString(Work.serializer(), Work(pages)))
        return pages
    }

    @Test fun migrateV1MovesPagesOnce() {
        val pages = v1()
        val s = store()
        val p = s.migrateV1(now)!!
        assertEquals("Önceki çalışma", p.name)
        assertEquals(pages, p.pages)
        assertEquals(now + 7 * DAY_MS, p.expiresAt)
        assertArrayEquals(byteArrayOf(2), s.imageBytes(p.id, p.pages[1]))
        assertFalse(File(tmp.root, "current").exists())
        assertNull(s.migrateV1(now))
        assertEquals(1, s.list().size)
    }

    @Test fun migrateV1ResumesAfterPartialCopy() {
        v1()
        val s = store()
        val p = s.migrateV1(now)!!
        File(tmp.root, "current").mkdirs()
        File(tmp.root, "current/work.json").writeText("{\"pages\":[]}")
        v1()
        assertNull(s.migrateV1(now + 5))
        assertFalse(File(tmp.root, "current").exists())
        assertEquals(listOf(p.id), s.list().map { it.id })
    }

    @Test fun migrateV1FailureLeavesNoOrphanAndKeepsCurrent() {
        val cur = File(tmp.root, "current").also { it.mkdirs() }
        File(cur, "work.json").writeText(kotlinx.serialization.json.Json.encodeToString(Work.serializer(), Work(listOf(Page("1", "yok.jpg")))))
        assertThrows(java.io.IOException::class.java) { store().migrateV1(now) }
        assertEquals(0, File(tmp.root, "projects").listFiles().orEmpty().size)
        assertTrue(File(cur, "work.json").exists())
    }

    @Test fun listSkipsInvalidAndUnreadableFolders() {
        val s = store()
        val ok = s.create("ok", now)
        File(pdir("unreadable"), "project.json").mkdirs() // directory: readText throws IOException
        assertEquals(listOf(ok.id), s.list().map { it.id })
        assertTrue(File(pdir("unreadable"), "project.json").exists())
        assertEquals(listOf(ok.id), s.purgeExpired(now + 8 * DAY_MS))
    }

    @Test fun secondCorruptionKeepsFirstBackup() {
        val s = store()
        val d = pdir("bad").also { it.mkdirs() }
        File(d, "project.json").writeText("{bir")
        s.list()
        File(d, "project.json").writeText("{iki")
        s.list()
        assertEquals("{bir", File(d, "project.json.corrupt").readText())
        assertEquals("{iki", File(d, "project.json.corrupt.1").readText())
    }
}
