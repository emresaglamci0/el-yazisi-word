package app.elyazisi.work

import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WorkStoreTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun jpgs(dir: File) = File(dir, "current").listFiles { f -> f.extension == "jpg" }.orEmpty()

    @Test fun reloadAfterSaveReturnsSameWork() {
        val s = WorkStore(tmp.root)
        val p = s.addImage(byteArrayOf(1, 2))
        val work = Work(listOf(p.copy(text = "merhaba", status = PageStatus.DONE)))
        s.save(work)
        assertEquals(work, WorkStore(tmp.root).load())
    }

    @Test fun addImageStoresBytes() {
        val s = WorkStore(tmp.root)
        val b = byteArrayOf(9, 8, 7)
        assertArrayEquals(b, s.imageBytes(s.addImage(b)))
    }

    @Test fun clearRemovesEverything() {
        val s = WorkStore(tmp.root)
        val p = s.addImage(byteArrayOf(1))
        s.save(Work(listOf(p)))
        s.clear()
        assertTrue(s.load().pages.isEmpty())
        assertEquals(0, jpgs(tmp.root).size)
    }

    @Test fun missingOrCorruptJsonLoadsEmpty() {
        val s = WorkStore(tmp.root)
        assertTrue(s.load().pages.isEmpty())
        File(tmp.root, "current").mkdirs()
        File(tmp.root, "current/work.json").writeText("{bozuk")
        assertTrue(s.load().pages.isEmpty())
    }

    @Test fun deleteImageRemovesOnlyThatFile() {
        val s = WorkStore(tmp.root)
        val a = s.addImage(byteArrayOf(1))
        val b = s.addImage(byteArrayOf(2))
        s.deleteImage(a)
        assertFalse(File(tmp.root, "current/${a.imageFile}").exists())
        assertTrue(File(tmp.root, "current/${b.imageFile}").exists())
    }

    @Test fun corruptJsonIsBackedUpAndImagesKept() {
        val s = WorkStore(tmp.root)
        val p = s.addImage(byteArrayOf(1))
        val bad = "{bozuk".toByteArray()
        File(tmp.root, "current/work.json").writeBytes(bad)
        assertFalse(s.recoveredFromCorrupt)
        assertTrue(s.load().pages.isEmpty())
        assertTrue(s.recoveredFromCorrupt)
        assertArrayEquals(bad, File(tmp.root, "current/work.json.corrupt").readBytes())
        s.save(Work())
        assertTrue(File(tmp.root, "current/${p.imageFile}").exists())
    }

    @Test fun rejectsTraversalImageFile() {
        val s = WorkStore(tmp.root)
        for (name in listOf("../x.jpg", "a/b.jpg", "a\\b.jpg", "..")) {
            val p = Page("i", name)
            assertThrows(IllegalArgumentException::class.java) { s.imageBytes(p) }
            assertThrows(IllegalArgumentException::class.java) { s.deleteImage(p) }
        }
    }
}
