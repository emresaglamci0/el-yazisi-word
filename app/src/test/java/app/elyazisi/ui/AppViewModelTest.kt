package app.elyazisi.ui

import app.elyazisi.key.AuthException
import app.elyazisi.key.KeySource
import app.elyazisi.read.PageReader
import app.elyazisi.read.ReadError
import app.elyazisi.work.DAY_MS
import app.elyazisi.work.Page
import app.elyazisi.work.PageStatus
import app.elyazisi.work.Project
import app.elyazisi.work.ProjectStore
import app.elyazisi.work.Work
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModelTest {
    @get:Rule val tmp = TemporaryFolder()
    private val dispatcher = StandardTestDispatcher()
    private val t0 = 1_000_000_000_000L
    private var clock = t0

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private class FakeKeys(var key: String? = "k") : KeySource {
        override fun load() = key
        override fun save(key: String) { this.key = key }
        override fun clear() { key = null }
    }

    /** Page image is one byte: its number. [answer] gets that number. */
    private class FakeReader(val answer: suspend (Int) -> String) : PageReader {
        val calls = mutableListOf<Int>()
        override suspend fun read(jpeg: ByteArray): String {
            calls += jpeg[0].toInt()
            return answer(jpeg[0].toInt())
        }
    }

    private fun store() = ProjectStore(tmp.root)

    /** Image bytes are first, first+1, ... */
    private fun seed(vararg statuses: PageStatus, name: String = "P", first: Int = 1): Project {
        val s = store()
        val p = s.create(name, t0)
        val pages = statuses.mapIndexed { i, st ->
            s.addImage(p.id, byteArrayOf((first + i).toByte())).copy(status = st, text = if (st == PageStatus.DONE) "eski" else "")
        }
        return p.copy(pages = pages).also { s.save(it) }
    }

    private fun saved(id: String) = store().load(id)!!

    private fun vm(reader: PageReader = FakeReader { "" }, keys: KeySource = FakeKeys(),
        provision: suspend (String, (app.elyazisi.key.ProvisionStep) -> Unit) -> String = { _, _ -> "yeni" },
        ping: suspend (String) -> Boolean = { true },
    ) = AppViewModel(store(), reader, keys, provision, ping, dispatcher, now = { clock }, today = { LocalDate.of(2026, 12, 9) })

    // --- v1 karsiliklari ---

    @Test fun quotaMidBatchKeepsDonePages() = runTest {
        val p = seed(PageStatus.PENDING, PageStatus.PENDING, PageStatus.PENDING)
        val vm = vm(FakeReader { if (it == 2) throw ReadError.QuotaExceeded else "metin $it" })
        advanceUntilIdle()
        vm.openProject(p.id); advanceUntilIdle()
        vm.readAll(); advanceUntilIdle()
        val pages = saved(p.id).pages
        assertEquals(listOf(PageStatus.DONE, PageStatus.PENDING, PageStatus.PENDING), pages.map { it.status })
        assertEquals("metin 1", pages[0].text)
        assertEquals(Msg.QUOTA, vm.state.value.message)
        assertEquals(Screen.PROJECT, vm.state.value.screen)
        assertNull(vm.state.value.progress)
        assertNull(vm.state.value.readingProjectId)
    }

    @Test fun readAllSkipsDonePages() = runTest {
        val p = seed(PageStatus.DONE, PageStatus.PENDING, PageStatus.FAILED)
        val reader = FakeReader { "metin $it" }
        val vm = vm(reader)
        advanceUntilIdle()
        vm.openProject(p.id); advanceUntilIdle()
        clock = t0 + DAY_MS
        vm.readAll(); advanceUntilIdle()
        assertEquals(listOf(2, 3), reader.calls)
        assertEquals(listOf("eski", "metin 2", "metin 3"), saved(p.id).pages.map { it.text })
        assertEquals(t0 + DAY_MS, saved(p.id).lastModifiedAt)
        assertEquals(saved(p.id), vm.state.value.open)
        assertEquals(Screen.PROJECT, vm.state.value.screen)
    }

    @Test fun failedPageMarkedAndBatchContinues() = runTest {
        val p = seed(PageStatus.PENDING, PageStatus.PENDING)
        val vm = vm(FakeReader { if (it == 1) throw ReadError.Failed("x") else "metin $it" })
        advanceUntilIdle()
        vm.openProject(p.id); advanceUntilIdle()
        vm.readAll(); advanceUntilIdle()
        assertEquals(listOf(PageStatus.FAILED, PageStatus.DONE), saved(p.id).pages.map { it.status })
    }

    @Test fun editTextPersistsImmediatelyAndTouches() = runTest {
        val p = seed(PageStatus.DONE)
        val vm = vm()
        advanceUntilIdle()
        vm.openProject(p.id); advanceUntilIdle()
        clock = t0 + 3 * DAY_MS
        vm.editText(p.pages[0].id, "düzeltildi")
        assertEquals("düzeltildi", vm.state.value.open!!.pages[0].text) // synchronous for the text field
        advanceUntilIdle()
        assertEquals("düzeltildi", saved(p.id).pages[0].text)
        assertEquals(clock + 7 * DAY_MS, saved(p.id).expiresAt)
        vm.rename("Tarih")
        advanceUntilIdle()
        assertEquals("Tarih", saved(p.id).name)
        assertEquals("Tarih", vm.state.value.projects.single().name)
    }

    @Test fun invalidKeyClearsVaultAndGoesToSetup() = runTest {
        val p = seed(PageStatus.PENDING)
        val keys = FakeKeys()
        val vm = vm(FakeReader { throw ReadError.InvalidKey }, keys)
        advanceUntilIdle()
        assertEquals(Screen.PROJECTS, vm.state.value.screen)
        vm.openProject(p.id); advanceUntilIdle()
        vm.readAll(); advanceUntilIdle()
        assertNull(keys.key)
        assertEquals(Screen.SETUP, vm.state.value.screen)
    }

    @Test fun deletePageRemovesImageFile() = runTest {
        val p = seed(PageStatus.PENDING, PageStatus.PENDING)
        val vm = vm()
        advanceUntilIdle()
        vm.openProject(p.id); advanceUntilIdle()
        vm.deletePage(p.pages[0].id); advanceUntilIdle()
        assertFalse(File(tmp.root, "projects/${p.id}/${p.pages[0].imageFile}").exists())
        assertEquals(listOf(p.pages[1].id), saved(p.id).pages.map { it.id })
    }

    @Test fun addPagesAppendsToOpenProjectAndTouches() = runTest {
        val p = seed(PageStatus.DONE)
        val vm = vm()
        advanceUntilIdle()
        vm.openProject(p.id); advanceUntilIdle()
        clock = t0 + 5 * DAY_MS
        vm.addPages(listOf(byteArrayOf(7), byteArrayOf(8)))
        advanceUntilIdle()
        val s = saved(p.id)
        assertEquals(3, s.pages.size)
        assertEquals(clock + 7 * DAY_MS, s.expiresAt)
        assertEquals(2, vm.state.value.addedCount)
        assertEquals(Msg.PAGES_ADDED, vm.state.value.message)
        val ids = s.pages.map { it.id }
        vm.movePage(0, 2); advanceUntilIdle()
        assertEquals(listOf(ids[1], ids[2], ids[0]), saved(p.id).pages.map { it.id })
    }

    @Test fun newProjectWaitsForInitialLoad() = runTest {
        val vm = vm()
        vm.newProjectFromScan(listOf(byteArrayOf(1))) // load has not run yet
        advanceUntilIdle()
        assertEquals(1, vm.state.value.open!!.pages.size)
        assertEquals(1, store().list().single().pages.size)
    }

    @Test fun corruptProjectShowsRecoveredMessage() = runTest {
        File(tmp.root, "projects/x").mkdirs()
        File(tmp.root, "projects/x/project.json").writeText("{bozuk")
        val vm = vm()
        advanceUntilIdle()
        assertEquals(Msg.RECOVERED, vm.state.value.message)
    }

    @Test fun setupSavesKeyOrShowsNotTestUser() = runTest {
        val keys = FakeKeys(null)
        val vm = vm(keys = keys)
        advanceUntilIdle()
        assertEquals(Screen.SETUP, vm.state.value.screen)
        vm.setup { throw AuthException(true, "access_denied") }
        advanceUntilIdle()
        assertEquals(Msg.NOT_TEST_USER, vm.state.value.message)
        vm.setup { "token" }
        advanceUntilIdle()
        assertEquals("yeni", keys.key)
        assertEquals(Screen.PROJECTS, vm.state.value.screen)
    }

    @Test fun manualKeySavedOnPing() = runTest {
        val keys = FakeKeys(null)
        val vm = vm(keys = keys, ping = { it == "AIzaX" })
        advanceUntilIdle()
        vm.submitManualKey("AIzaX")
        advanceUntilIdle()
        assertEquals("AIzaX", keys.key)
        assertEquals(Screen.PROJECTS, vm.state.value.screen)
    }

    @Test fun manualKeyRejectedWhenPingFails() = runTest {
        val keys = FakeKeys(null)
        val vm = vm(keys = keys, ping = { false })
        advanceUntilIdle()
        vm.submitManualKey("AIzaX")
        advanceUntilIdle()
        assertNull(keys.key)
        assertEquals(Msg.KEY_REJECTED, vm.state.value.message)
        assertEquals(Screen.SETUP, vm.state.value.screen)
    }

    @Test fun manualKeyWithoutInternetSaysNoInternet() = runTest {
        val keys = FakeKeys(null)
        val vm = vm(keys = keys, ping = { throw java.io.IOException("offline") })
        advanceUntilIdle()
        vm.submitManualKey("AIzaX")
        advanceUntilIdle()
        assertNull(keys.key)
        assertEquals(Msg.NO_INTERNET, vm.state.value.message)
    }

    @Test fun authCancelledVsFailedHighlightsFallbackOnlyForFailure() = runTest {
        val vm = vm(keys = FakeKeys(null))
        advanceUntilIdle()
        vm.setup { throw AuthException(false, "iptal", cancelled = true) }
        advanceUntilIdle()
        assertEquals(Msg.AUTH_CANCELLED, vm.state.value.message)
        assertFalse(vm.state.value.highlightFallback)
        vm.setup { throw AuthException(false, "hata") }
        advanceUntilIdle()
        assertEquals(Msg.SETUP_FAILED, vm.state.value.message)
        assertTrue(vm.state.value.highlightFallback)
    }

    // --- v2 ---

    @Test fun newProjectFromScanCreatesNamedProject() = runTest {
        val vm = vm()
        advanceUntilIdle()
        vm.newProjectFromScan(listOf(byteArrayOf(1), byteArrayOf(2)))
        advanceUntilIdle()
        val open = vm.state.value.open!!
        assertEquals("9 Aralık", open.name)
        assertEquals(2, open.pages.size)
        assertEquals(open, saved(open.id))
        assertEquals(Screen.PROJECT, vm.state.value.screen)
        assertEquals(2, vm.state.value.addedCount)
        vm.newProjectFromScan(listOf(byteArrayOf(3)))
        advanceUntilIdle()
        assertEquals("9 Aralık (2)", vm.state.value.open!!.name)
        assertEquals(2, vm.state.value.projects.size)
    }

    @Test fun emptyScanCreatesNothing() = runTest {
        val vm = vm()
        advanceUntilIdle()
        vm.newProjectFromScan(emptyList())
        advanceUntilIdle()
        assertTrue(store().list().isEmpty())
        assertNull(vm.state.value.open)
        assertEquals(Screen.PROJECTS, vm.state.value.screen)
    }

    @Test fun openingDoesNotTouch() = runTest {
        val p = seed(PageStatus.DONE)
        val vm = vm()
        advanceUntilIdle()
        clock = t0 + DAY_MS
        vm.openProject(p.id); advanceUntilIdle()
        assertEquals(Screen.PROJECT, vm.state.value.screen)
        assertEquals(p, vm.state.value.open)
        vm.editPage(p.pages[0].id)
        assertEquals(Screen.EDIT, vm.state.value.screen)
        assertEquals(p.pages[0].id, vm.state.value.editingPageId)
        vm.closeProject(); advanceUntilIdle()
        assertEquals(p, saved(p.id))
        assertNull(vm.state.value.open)
        assertEquals(Screen.PROJECTS, vm.state.value.screen)
    }

    @Test fun extendAddsSevenDaysUpTo30() = runTest {
        val p = seed(PageStatus.DONE)
        val vm = vm()
        advanceUntilIdle()
        vm.openProject(p.id); advanceUntilIdle()
        vm.extend(); advanceUntilIdle()
        assertEquals(t0 + 14 * DAY_MS, saved(p.id).expiresAt)
        assertEquals(t0, saved(p.id).lastModifiedAt)
        repeat(3) { vm.extend() }
        advanceUntilIdle()
        assertEquals(t0 + 30 * DAY_MS, saved(p.id).expiresAt)
        assertEquals(t0 + 30 * DAY_MS, vm.state.value.open!!.expiresAt)
        vm.extend(); advanceUntilIdle()
        assertEquals(Msg.EXTEND_MAXED, vm.state.value.message)
    }

    @Test fun deleteProjectDuringReadCancelsIt() = runTest {
        val p = seed(PageStatus.PENDING, PageStatus.PENDING)
        val gate = CompletableDeferred<Unit>()
        val reader = FakeReader { gate.await(); "metin $it" }
        val vm = vm(reader)
        advanceUntilIdle()
        vm.openProject(p.id); advanceUntilIdle()
        vm.readAll(); advanceUntilIdle()
        assertEquals(p.id, vm.state.value.readingProjectId)
        vm.deleteProject(p.id)
        gate.complete(Unit)
        advanceUntilIdle()
        assertFalse(File(tmp.root, "projects/${p.id}").exists())
        assertTrue(store().list().isEmpty())
        assertNull(vm.state.value.readingProjectId)
        assertNull(vm.state.value.open)
        assertTrue(vm.state.value.projects.isEmpty())
        assertEquals(Screen.PROJECTS, vm.state.value.screen)
        assertEquals(listOf(1, 2), reader.calls) // fast mode starts both pages; the delete cancels both
    }

    @Test fun readQueueRunsSecondProjectAfterFirst() = runTest {
        val a = seed(PageStatus.PENDING, name = "A", first = 1)
        val b = seed(PageStatus.PENDING, name = "B", first = 2)
        val gate = CompletableDeferred<Unit>()
        val reader = FakeReader { gate.await(); "metin $it" }
        val vm = vm(reader)
        advanceUntilIdle()
        vm.openProject(a.id); advanceUntilIdle()
        vm.readAll(); advanceUntilIdle()
        vm.openProject(b.id); advanceUntilIdle()
        vm.readAll(); advanceUntilIdle()
        assertEquals(a.id, vm.state.value.readingProjectId)
        assertEquals(listOf(b.id), vm.state.value.queued)
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(listOf(1, 2), reader.calls)
        assertEquals("metin 1", saved(a.id).pages[0].text) // written although B was open
        assertEquals("metin 2", saved(b.id).pages[0].text)
        assertEquals("metin 2", vm.state.value.open!!.pages[0].text)
        assertNull(vm.state.value.readingProjectId)
        assertTrue(vm.state.value.queued.isEmpty())
    }

    @Test fun openMissingProjectShowsDeletedMessage() = runTest {
        val p = seed(PageStatus.DONE)
        val vm = vm()
        advanceUntilIdle()
        File(tmp.root, "projects/${p.id}").deleteRecursively() // e.g. the daily purge
        vm.openProject(p.id); advanceUntilIdle()
        assertEquals(Screen.PROJECTS, vm.state.value.screen)
        assertEquals(Msg.PROJECT_DELETED, vm.state.value.message)
        assertNull(vm.state.value.open)
        assertTrue(vm.state.value.projects.isEmpty())
    }

    @Test fun startupPurgesExpiredAndMigratesV1() = runTest {
        val s = store()
        val old = seed(PageStatus.DONE, name = "eski")
        s.save(old.copy(expiresAt = t0 - 1))
        val far = seed(PageStatus.DONE, name = "uzak")
        s.save(far.copy(expiresAt = t0 + 60 * DAY_MS))
        val cur = File(tmp.root, "current").also { it.mkdirs() }
        File(cur, "a.jpg").writeBytes(byteArrayOf(9))
        File(cur, "work.json").writeText(Json.encodeToString(Work.serializer(), Work(listOf(Page("a", "a.jpg")))))
        val vm = vm()
        advanceUntilIdle()
        assertNull(store().load(old.id))
        assertEquals(t0 + 30 * DAY_MS, saved(far.id).expiresAt)
        assertEquals(setOf("uzak", "Önceki çalışma"), vm.state.value.projects.map { it.name }.toSet())
        assertFalse(cur.exists())
    }

    @Test fun failedV1MigrationDoesNotBlockOtherProjects() = runTest {
        val p = seed(PageStatus.DONE)
        val cur = File(tmp.root, "current").also { it.mkdirs() }
        File(cur, "work.json").writeText(Json.encodeToString(Work.serializer(), Work(listOf(Page("a", "yok.jpg")))))
        val vm = vm()
        advanceUntilIdle()
        assertEquals(listOf(p.id), vm.state.value.projects.map { it.id })
        assertTrue(File(cur, "work.json").exists())
        assertNull(vm.state.value.message)
    }

    @Test fun loadFailureBlocksWrites() = runTest {
        val p = seed(PageStatus.DONE)
        store().save(p.copy(expiresAt = t0 + 60 * DAY_MS)) // startup must re-save it (clamp) ...
        File(tmp.root, "projects/${p.id}/project.json.tmp").mkdirs() // ... and that write fails
        val vm = vm()
        advanceUntilIdle()
        assertEquals(Msg.LOAD_FAILED, vm.state.value.message)
        vm.newProjectFromScan(listOf(byteArrayOf(1)))
        advanceUntilIdle()
        assertEquals(Msg.SAVE_FAILED, vm.state.value.message)
        assertEquals(listOf(p.id), File(tmp.root, "projects").list()!!.toList())
        assertNull(vm.state.value.open)
    }

    @Test fun signOutClearsKeyKeepsProjects() = runTest {
        val p = seed(PageStatus.DONE)
        val keys = FakeKeys()
        val vm = vm(keys = keys)
        advanceUntilIdle()
        vm.signOut(); advanceUntilIdle()
        assertNull(keys.key)
        assertEquals(Screen.SETUP, vm.state.value.screen)
        assertEquals(listOf(p.id), vm.state.value.projects.map { it.id })
    }

    @Test fun failedPageEditedBecomesDone() = runTest {
        val p = seed(PageStatus.FAILED, PageStatus.FAILED)
        val vm = vm()
        advanceUntilIdle()
        vm.openProject(p.id); advanceUntilIdle()
        vm.editText(p.pages[0].id, "elle yazdim")
        vm.editText(p.pages[1].id, "  ")
        advanceUntilIdle()
        assertEquals(listOf(PageStatus.DONE, PageStatus.FAILED), saved(p.id).pages.map { it.status })
    }

    @Test fun addPagesToMissingProjectCreatesNewProject() = runTest {
        val p = seed(PageStatus.DONE)
        val vm = vm()
        advanceUntilIdle()
        vm.openProject(p.id); advanceUntilIdle()
        store().delete(p.id) // gone behind the VM's back
        vm.addPages(listOf(byteArrayOf(9), byteArrayOf(10)))
        advanceUntilIdle()
        val open = vm.state.value.open!!
        assertTrue(open.id != p.id)
        assertEquals(2, saved(open.id).pages.size)
        assertEquals(listOf(open.id), vm.state.value.projects.map { it.id })
        assertEquals(Screen.PROJECT, vm.state.value.screen)
        assertEquals(Msg.PAGES_ADDED, vm.state.value.message)
        assertEquals(2, vm.state.value.addedCount)
    }

    @Test fun pendingPageEditedIsNotOverwrittenByRead() = runTest {
        val p = seed(PageStatus.PENDING)
        val reader = FakeReader { "okunan" }
        val vm = vm(reader)
        advanceUntilIdle()
        vm.openProject(p.id); advanceUntilIdle()
        vm.editText(p.pages[0].id, "elle yazdim"); advanceUntilIdle()
        vm.readAll(); advanceUntilIdle()
        assertTrue(reader.calls.isEmpty())
        assertEquals("elle yazdim", saved(p.id).pages[0].text)
    }

    @Test fun refreshPurgesExpiredAndClosesOpenOne() = runTest {
        val p = seed(PageStatus.DONE)
        val vm = vm()
        advanceUntilIdle()
        vm.openProject(p.id); advanceUntilIdle()
        clock = t0 + 60 * DAY_MS
        vm.refresh(); advanceUntilIdle()
        assertNull(store().load(p.id))
        assertNull(vm.state.value.open)
        assertTrue(vm.state.value.projects.isEmpty())
        assertEquals(Screen.PROJECTS, vm.state.value.screen)
        assertEquals(Msg.PROJECT_DELETED, vm.state.value.message)
    }

    @Test fun signOutDuringReadShowsNoKeyMessage() = runTest {
        val p = seed(PageStatus.PENDING)
        val gate = CompletableDeferred<Unit>()
        val keys = FakeKeys()
        val vm = vm(FakeReader { gate.await(); throw ReadError.InvalidKey }, keys)
        advanceUntilIdle()
        vm.openProject(p.id); advanceUntilIdle()
        vm.readAll(); advanceUntilIdle()
        vm.signOut()
        gate.complete(Unit)
        advanceUntilIdle()
        assertNull(vm.state.value.message)
        assertNull(vm.state.value.readingProjectId)
        assertEquals(Screen.SETUP, vm.state.value.screen)
    }
}
