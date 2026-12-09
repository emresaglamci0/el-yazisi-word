package app.elyazisi.ui

import app.elyazisi.key.AuthException
import app.elyazisi.key.KeySource
import app.elyazisi.read.PageReader
import app.elyazisi.read.ReadError
import app.elyazisi.work.Page
import app.elyazisi.work.PageStatus
import app.elyazisi.work.Work
import app.elyazisi.work.WorkStore
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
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

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private class FakeKeys(var key: String? = "k") : KeySource {
        override fun load() = key
        override fun save(key: String) { this.key = key }
        override fun clear() { key = null }
    }

    /** Page image is one byte: its 1-based number. [answer] gets that number. */
    private class FakeReader(val answer: (Int) -> String) : PageReader {
        val calls = mutableListOf<Int>()
        override suspend fun read(jpeg: ByteArray): String {
            calls += jpeg[0].toInt()
            return answer(jpeg[0].toInt())
        }
    }

    private fun store() = WorkStore(tmp.root)

    private fun seed(vararg statuses: PageStatus): List<Page> {
        val s = store()
        val pages = statuses.mapIndexed { i, st ->
            s.addImage(byteArrayOf((i + 1).toByte())).copy(status = st, text = if (st == PageStatus.DONE) "eski" else "")
        }
        s.save(Work(pages))
        return pages
    }

    private fun vm(reader: PageReader, keys: KeySource = FakeKeys(), provision: suspend (String, (app.elyazisi.key.ProvisionStep) -> Unit) -> String = { _, _ -> "yeni" },
        ping: suspend (String) -> Boolean = { true },
    ) = AppViewModel(store(), reader, keys, provision, ping, dispatcher)

    @Test fun quotaMidBatchKeepsDonePages() = runTest {
        seed(PageStatus.PENDING, PageStatus.PENDING, PageStatus.PENDING)
        val vm = vm(FakeReader { if (it == 2) throw ReadError.QuotaExceeded else "metin $it" })
        advanceUntilIdle()
        vm.readAll()
        advanceUntilIdle()
        val saved = store().load().pages
        assertEquals(listOf(PageStatus.DONE, PageStatus.PENDING, PageStatus.PENDING), saved.map { it.status })
        assertEquals("metin 1", saved[0].text)
        assertEquals(Msg.QUOTA, vm.state.value.message)
        assertEquals(Screen.REVIEW, vm.state.value.screen)
        assertNull(vm.state.value.progress)
    }

    @Test fun readAllSkipsDonePages() = runTest {
        seed(PageStatus.DONE, PageStatus.PENDING, PageStatus.FAILED)
        val reader = FakeReader { "metin $it" }
        val vm = vm(reader)
        advanceUntilIdle()
        vm.readAll()
        advanceUntilIdle()
        assertEquals(listOf(2, 3), reader.calls)
        assertEquals(listOf("eski", "metin 2", "metin 3"), store().load().pages.map { it.text })
        assertEquals(Screen.REVIEW, vm.state.value.screen)
    }

    @Test fun failedPageMarkedAndBatchContinues() = runTest {
        seed(PageStatus.PENDING, PageStatus.PENDING)
        val vm = vm(FakeReader { if (it == 1) throw ReadError.Failed("x") else "metin $it" })
        advanceUntilIdle()
        vm.readAll()
        advanceUntilIdle()
        assertEquals(listOf(PageStatus.FAILED, PageStatus.DONE), store().load().pages.map { it.status })
    }

    @Test fun editTextPersistsImmediately() = runTest {
        val pages = seed(PageStatus.DONE)
        val vm = vm(FakeReader { "" })
        advanceUntilIdle()
        vm.editText(pages[0].id, "düzeltildi")
        advanceUntilIdle()
        assertEquals("düzeltildi", store().load().pages[0].text)
    }

    @Test fun newDocumentClearsStore() = runTest {
        seed(PageStatus.DONE, PageStatus.PENDING)
        val vm = vm(FakeReader { "" })
        advanceUntilIdle()
        vm.newDocument()
        advanceUntilIdle()
        assertTrue(store().load().pages.isEmpty())
        assertFalse(File(tmp.root, "current").exists())
        assertTrue(vm.state.value.pages.isEmpty())
    }

    @Test fun invalidKeyClearsVaultAndGoesToSetup() = runTest {
        seed(PageStatus.PENDING)
        val keys = FakeKeys()
        val vm = vm(FakeReader { throw ReadError.InvalidKey }, keys)
        advanceUntilIdle()
        assertEquals(Screen.PAGES, vm.state.value.screen)
        vm.readAll()
        advanceUntilIdle()
        assertNull(keys.key)
        assertEquals(Screen.SETUP, vm.state.value.screen)
    }

    @Test fun deleteRemovesImageFile() = runTest {
        val pages = seed(PageStatus.PENDING, PageStatus.PENDING)
        val vm = vm(FakeReader { "" })
        advanceUntilIdle()
        vm.delete(pages[0].id)
        advanceUntilIdle()
        assertFalse(File(tmp.root, "current/${pages[0].imageFile}").exists())
        assertEquals(listOf(pages[1].id), store().load().pages.map { it.id })
    }

    @Test fun addScannedAndMovePersistOrder() = runTest {
        val vm = vm(FakeReader { "" })
        advanceUntilIdle()
        vm.addScanned(listOf(byteArrayOf(1), byteArrayOf(2)))
        advanceUntilIdle()
        val ids = vm.state.value.pages.map { it.id }
        vm.move(0, 1)
        advanceUntilIdle()
        assertEquals(ids.reversed(), store().load().pages.map { it.id })
    }

    @Test fun addScannedWaitsForInitialLoad() = runTest {
        val vm = vm(FakeReader { "" })
        vm.addScanned(listOf(byteArrayOf(1))) // load has not run yet
        advanceUntilIdle()
        assertEquals(1, vm.state.value.pages.size)
        assertEquals(1, store().load().pages.size)
        assertNull(vm.state.value.message)
    }

    @Test fun corruptWorkShowsRecoveredMessage() = runTest {
        File(tmp.root, "current").mkdirs()
        File(tmp.root, "current/work.json").writeText("{bozuk")
        val vm = vm(FakeReader { "" })
        advanceUntilIdle()
        assertEquals(Msg.RECOVERED, vm.state.value.message)
    }

    @Test fun setupSavesKeyOrShowsNotTestUser() = runTest {
        val keys = FakeKeys(null)
        val vm = vm(FakeReader { "" }, keys)
        advanceUntilIdle()
        assertEquals(Screen.SETUP, vm.state.value.screen)
        vm.setup { throw AuthException(true, "access_denied") }
        advanceUntilIdle()
        assertEquals(Msg.NOT_TEST_USER, vm.state.value.message)
        vm.setup { "token" }
        advanceUntilIdle()
        assertEquals("yeni", keys.key)
        assertEquals(Screen.PAGES, vm.state.value.screen)
    }

    @Test fun manualKeySavedOnPing() = runTest {
        val keys = FakeKeys(null)
        val vm = vm(FakeReader { "" }, keys, ping = { it == "AIzaX" })
        advanceUntilIdle()
        vm.submitManualKey("AIzaX")
        advanceUntilIdle()
        assertEquals("AIzaX", keys.key)
        assertEquals(Screen.PAGES, vm.state.value.screen)
    }

    @Test fun manualKeyRejectedWhenPingFails() = runTest {
        val keys = FakeKeys(null)
        val vm = vm(FakeReader { "" }, keys, ping = { false })
        advanceUntilIdle()
        vm.submitManualKey("AIzaX")
        advanceUntilIdle()
        assertNull(keys.key)
        assertEquals(Msg.KEY_REJECTED, vm.state.value.message)
        assertEquals(Screen.SETUP, vm.state.value.screen)
    }

    @Test fun manualKeyWithoutInternetSaysNoInternet() = runTest {
        val keys = FakeKeys(null)
        val vm = vm(FakeReader { "" }, keys, ping = { throw java.io.IOException("offline") })
        advanceUntilIdle()
        vm.submitManualKey("AIzaX")
        advanceUntilIdle()
        assertNull(keys.key)
        assertEquals(Msg.NO_INTERNET, vm.state.value.message)
    }

    @Test fun authCancelledVsFailedHighlightsFallbackOnlyForFailure() = runTest {
        val vm = vm(FakeReader { "" }, FakeKeys(null))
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
}
