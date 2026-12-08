package app.elyazisi.work

import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    @Test fun saveRemovesOrphanImages() {
        val s = WorkStore(tmp.root)
        val keep = s.addImage(byteArrayOf(1))
        val drop = s.addImage(byteArrayOf(2))
        s.save(Work(listOf(keep)))
        assertTrue(File(tmp.root, "current/${keep.imageFile}").exists())
        assertFalse(File(tmp.root, "current/${drop.imageFile}").exists())
    }
}
