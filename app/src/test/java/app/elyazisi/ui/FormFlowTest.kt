package app.elyazisi.ui

import app.elyazisi.form.CellStatus
import app.elyazisi.form.FieldType
import app.elyazisi.form.FormField
import app.elyazisi.form.FormTemplate
import app.elyazisi.form.ItemGroup
import app.elyazisi.form.RawCell
import app.elyazisi.form.suspicious
import app.elyazisi.key.KeySource
import app.elyazisi.read.FormReaderApi
import app.elyazisi.read.PageReader
import app.elyazisi.work.ProjectStore
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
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
class FormFlowTest {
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

    private val T = FormTemplate(groups = listOf(ItemGroup("m", 1, 2, 1, 5)))

    /** Page image is one byte: its number. Participants are told apart by their first page's number. */
    private class FakeFormReader(val template: FormTemplate, val answer: suspend (Int) -> List<RawCell>) : FormReaderApi {
        val proposed = mutableListOf<List<Int>>()
        val reads = mutableListOf<List<Int>>()
        override suspend fun proposeTemplate(pages: List<ByteArray>): FormTemplate {
            proposed += pages.map { it[0].toInt() }
            return template
        }
        override suspend fun readForm(pages: List<ByteArray>, template: FormTemplate): List<RawCell> {
            reads += pages.map { it[0].toInt() }
            return answer(pages[0][0].toInt())
        }
    }

    private fun ok(vararg kv: Pair<String, String>) = kv.map { RawCell(it.first, it.second, "ok") }

    private fun store() = ProjectStore(tmp.root)

    private fun vm(fr: FormReaderApi) = AppViewModel(
        store(), object : PageReader { override suspend fun read(jpeg: ByteArray) = "" }, FakeKeys(), ping = { true }, io = dispatcher,
        now = { clock }, today = { LocalDate.of(2026, 12, 10) }, formReader = fr,
    )

    private fun jpegs(from: Int, n: Int) = (from until from + n).map { byteArrayOf(it.toByte()) }

    private fun AppViewModel.form() = state.value.open!!.form!!
    private fun AppViewModel.saved() = store().load(state.value.open!!.id)!!.form!!

    /** New form of [pages] pages, two per participant, template confirmed and read. */
    private fun TestScope.readForm(fr: FakeFormReader, pages: Int = 4): AppViewModel {
        val vm = vm(fr)
        advanceUntilIdle()
        vm.newFormFromScan(jpegs(1, pages), 2); advanceUntilIdle()
        vm.confirmTemplate(T); advanceUntilIdle()
        return vm
    }

    @Test fun newFormSplitsAndProposes() = runTest {
        val fr = FakeFormReader(T) { emptyList() }
        val vm = vm(fr)
        advanceUntilIdle()
        vm.newFormFromScan(jpegs(1, 4), 2); advanceUntilIdle()
        assertEquals(listOf(listOf(1, 2)), fr.proposed)
        assertEquals(Screen.TEMPLATE, vm.state.value.screen)
        assertEquals(T, vm.state.value.proposal)
        assertFalse(vm.state.value.proposing)
        assertEquals(listOf("K001", "K002"), vm.saved().participants.map { it.id })
        assertNull(vm.saved().template) // not locked until confirmed
        assertTrue(fr.reads.isEmpty())
    }

    @Test fun confirmQueuesAndReadsAll() = runTest {
        val fr = FakeFormReader(T) { ok("m1" to "$it", "m2" to "5") }
        val vm = readForm(fr)
        assertEquals(listOf(listOf(1, 2), listOf(3, 4)), fr.reads.sortedBy { it[0] })
        assertEquals(T, vm.saved().template)
        assertEquals(Screen.FORM_REVIEW, vm.state.value.screen)
        vm.saved().participants.forEach { assertTrue(it.read) }
        assertEquals("3", vm.saved().participants[1].cells["m1"]!!.value)
        assertEquals(CellStatus.OK, vm.saved().participants[1].cells["m1"]!!.status)
    }

    @Test fun userCellNotOverwrittenByRead() = runTest {
        val fr = FakeFormReader(T) { ok("m1" to "4", "m2" to "4") }
        val vm = vm(fr)
        advanceUntilIdle()
        vm.newFormFromScan(jpegs(1, 2), 2); advanceUntilIdle()
        vm.setCell("K001", "m1", "2"); advanceUntilIdle()
        vm.confirmTemplate(T); advanceUntilIdle()
        val cells = vm.saved().participants[0].cells
        assertEquals("2", cells["m1"]!!.value)
        assertEquals(CellStatus.KULLANICI, cells["m1"]!!.status)
        assertEquals("4", cells["m2"]!!.value)
    }

    @Test fun setCellNullIsIntentionalBlank() = runTest {
        val fr = FakeFormReader(T) { ok("m1" to "4", "m2" to "4") }
        val vm = readForm(fr, pages = 2)
        clock += 1000
        vm.setCell("K001", "m1", null); advanceUntilIdle()
        val c = vm.saved().participants[0].cells["m1"]!!
        assertNull(c.value)
        assertEquals(CellStatus.KULLANICI, c.status)
        assertEquals(clock, store().load(vm.state.value.open!!.id)!!.lastModifiedAt)
    }

    @Test fun blankCountsAsMissingNotSuspicious() = runTest {
        val fr = FakeFormReader(T) { ok("m1" to "3") + RawCell("m2", null, "bos") }
        val vm = readForm(fr, pages = 2)
        val c = vm.saved().participants[0].cells["m2"]!!
        assertEquals(CellStatus.BOS, c.status)
        assertFalse(c.status.suspicious)
    }

    @Test fun addFormsContinuesNumbering() = runTest {
        val fr = FakeFormReader(T) { ok("m1" to "1", "m2" to "1") }
        val vm = readForm(fr)
        vm.deleteParticipant("K002"); advanceUntilIdle()
        vm.addForms(jpegs(10, 3)); advanceUntilIdle()
        val ps = vm.saved().participants
        assertEquals(listOf("K001", "K003", "K004"), ps.map { it.id })
        assertTrue(ps.last().incompletePages)
        // Added forms of a confirmed template are read at once.
        assertTrue(ps.all { it.read })
    }

    @Test fun deleteParticipantKeepsOtherNumbers() = runTest {
        val fr = FakeFormReader(T) { ok("m1" to "1", "m2" to "1") }
        val vm = readForm(fr, pages = 6)
        val pid = vm.state.value.open!!.id
        val gone = vm.form().participants[1].pageIds
        vm.deleteParticipant("K002"); advanceUntilIdle()
        assertEquals(listOf("K001", "K003"), vm.saved().participants.map { it.id })
        val p = store().load(pid)!!
        assertEquals(4, p.pages.size)
        assertTrue(p.pages.none { it.id in gone })
        assertTrue(gone.none { File(File(tmp.root, "projects/$pid"), "$it.jpg").exists() })
        assertTrue(p.pages.all { File(File(tmp.root, "projects/$pid"), it.imageFile).exists() })
    }

    @Test fun templateEditRevalidatesWithoutApi() = runTest {
        val fr = FakeFormReader(T) { ok("m1" to "4", "m2" to "2") }
        val vm = readForm(fr)
        val before = fr.reads.size
        vm.confirmTemplate(FormTemplate(groups = listOf(ItemGroup("m", 1, 2, 1, 3)))); advanceUntilIdle()
        assertEquals(before, fr.reads.size)
        val cells = vm.saved().participants[0].cells
        assertEquals(app.elyazisi.form.Cell("4", CellStatus.SUPHELI), cells["m1"])
        assertEquals("2", cells["m2"]!!.value)
    }

    @Test fun userValueFlaggedByTemplateNotOverwrittenByRead() = runTest {
        val fr = FakeFormReader(T) { ok("m1" to "4", "m2" to "4") }
        val vm = vm(fr)
        advanceUntilIdle()
        vm.newFormFromScan(jpegs(1, 2), 2); advanceUntilIdle()
        vm.setCell("K001", "m1", "9"); advanceUntilIdle()
        vm.confirmTemplate(T); advanceUntilIdle()
        val cells = vm.saved().participants[0].cells
        assertEquals(app.elyazisi.form.Cell("9", CellStatus.SUPHELI), cells["m1"])
        assertEquals("4", cells["m2"]!!.value)
    }

    @Test fun renameKeepsCells() = runTest {
        val t = FormTemplate(fields = listOf(FormField("yas", type = FieldType.NUMBER)))
        val fr = FakeFormReader(t) { ok("yas" to "30") }
        val vm = vm(fr)
        advanceUntilIdle()
        vm.newFormFromScan(jpegs(1, 2), 2); advanceUntilIdle()
        vm.confirmTemplate(t); advanceUntilIdle()
        vm.confirmTemplate(FormTemplate(fields = listOf(FormField("Yaşı", type = FieldType.NUMBER))), mapOf("yas" to "Yaşı")); advanceUntilIdle()
        val cells = vm.saved().participants[0].cells
        assertEquals(setOf("yasi"), cells.keys)
        assertEquals(app.elyazisi.form.Cell("30", CellStatus.OK), cells["yasi"])
        assertEquals(1, fr.reads.size)
    }

    @Test fun openTemplateLessFormProposes() = runTest {
        val s = store()
        val c = s.create("F", t0)
        val pages = jpegs(1, 2).map { s.addImage(c.id, it) }
        s.save(c.copy(pages = pages, form = app.elyazisi.form.FormData(2).addParticipants(pages.map { it.id })))
        val fr = FakeFormReader(T) { emptyList() }
        val vm = vm(fr)
        advanceUntilIdle()
        vm.openProject(c.id); advanceUntilIdle()
        assertEquals(Screen.TEMPLATE, vm.state.value.screen)
        assertEquals(listOf(listOf(1, 2)), fr.proposed)
        assertEquals(T, vm.state.value.proposal)
    }

    @Test fun twoFormsProposeIndependently() = runTest {
        val never = CompletableDeferred<Unit>()
        val proposed = mutableListOf<Int>()
        val fr = object : FormReaderApi {
            override suspend fun proposeTemplate(pages: List<ByteArray>): FormTemplate {
                proposed += pages[0][0].toInt()
                if (pages[0][0].toInt() == 1) never.await()
                return T
            }
            override suspend fun readForm(pages: List<ByteArray>, template: FormTemplate) = emptyList<RawCell>()
        }
        val vm = vm(fr)
        advanceUntilIdle()
        vm.newFormFromScan(jpegs(1, 2), 2); advanceUntilIdle()
        vm.newFormFromScan(jpegs(5, 2), 2); advanceUntilIdle()
        assertEquals(listOf(1, 5), proposed)
        assertEquals(T, vm.state.value.proposal)
        assertFalse(vm.state.value.proposing)
    }

    @Test fun confirmUniquifiesNames() = runTest {
        val fr = FakeFormReader(T) { emptyList() }
        val vm = vm(fr)
        advanceUntilIdle()
        vm.newFormFromScan(jpegs(1, 2), 2); advanceUntilIdle()
        vm.confirmTemplate(FormTemplate(fields = listOf(
            FormField("Yaş", type = FieldType.NUMBER), FormField("yas", type = FieldType.NUMBER), FormField("m1", type = FieldType.TEXT),
        ), groups = T.groups)); advanceUntilIdle()
        assertEquals(listOf("yas", "yas_2", "m1_2", "m1", "m2"), vm.saved().template!!.allFields().map { it.name })
    }

    @Test fun readMissingFieldsQueuesOnlyAffected() = runTest {
        var second = false
        val fr = FakeFormReader(T) { if (second) ok("m1" to "5", "m2" to "5", "yas" to "30") else ok("m1" to "1", "m2" to "1") }
        val vm = readForm(fr)
        vm.confirmTemplate(T.copy(fields = listOf(FormField("yas", type = FieldType.NUMBER)))); advanceUntilIdle()
        vm.setCell("K001", "yas", "20"); advanceUntilIdle()
        second = true
        val before = fr.reads.size
        vm.readMissingFields(); advanceUntilIdle()
        assertEquals(listOf(listOf(3, 4)), fr.reads.drop(before))
        val k2 = vm.saved().participants[1].cells
        assertEquals("30", k2["yas"]!!.value)
        assertEquals("1", k2["m1"]!!.value) // already read cells stay
        assertEquals("20", vm.saved().participants[0].cells["yas"]!!.value)
    }

    @Test fun resultSavedPerParticipant() = runTest {
        val never = CompletableDeferred<Unit>()
        val fr = FakeFormReader(T) { if (it == 3) never.await(); ok("m1" to "2", "m2" to "2") }
        val vm = readForm(fr)
        vm.signOut(); advanceUntilIdle()
        val ps = vm.saved().participants
        assertTrue(ps[0].read)
        assertFalse(ps[1].read)
    }

    @Test fun approveAndOpenParticipant() = runTest {
        val fr = FakeFormReader(T) { ok("m1" to "2", "m2" to "2") }
        val vm = readForm(fr)
        val pid = vm.state.value.open!!.id
        val lm = store().load(pid)!!.lastModifiedAt
        clock += 1000
        vm.openParticipant("K002"); advanceUntilIdle()
        assertEquals(Screen.PARTICIPANT, vm.state.value.screen)
        assertEquals("K002", vm.state.value.editingParticipantId)
        assertEquals(lm, store().load(pid)!!.lastModifiedAt) // looking is not a change
        vm.approve("K002"); advanceUntilIdle()
        assertTrue(vm.saved().participants[1].approved)
        assertEquals(clock, store().load(pid)!!.lastModifiedAt)
    }

    @Test fun proposalFailureShowsMessageAndRetries() = runTest {
        var fail = true
        val fr = object : FormReaderApi {
            override suspend fun proposeTemplate(pages: List<ByteArray>): FormTemplate =
                if (fail) throw app.elyazisi.read.ReadError.Failed("x") else T
            override suspend fun readForm(pages: List<ByteArray>, template: FormTemplate) = emptyList<RawCell>()
        }
        val vm = vm(fr)
        advanceUntilIdle()
        vm.newFormFromScan(jpegs(1, 2), 2); advanceUntilIdle()
        assertEquals(Msg.TEMPLATE_FAILED, vm.state.value.message)
        assertNull(vm.state.value.proposal)
        fail = false
        vm.retryProposal(); advanceUntilIdle()
        assertEquals(T, vm.state.value.proposal)
    }

    @Test fun proposalRateLimitedRetries() = runTest {
        var n = 0
        val fr = object : FormReaderApi {
            override suspend fun proposeTemplate(pages: List<ByteArray>): FormTemplate =
                if (++n < 3) throw app.elyazisi.read.ReadError.RateLimited(5000) else T
            override suspend fun readForm(pages: List<ByteArray>, template: FormTemplate) = emptyList<RawCell>()
        }
        val vm = vm(fr)
        advanceUntilIdle()
        vm.newFormFromScan(jpegs(1, 2), 2); advanceUntilIdle()
        assertEquals(T, vm.state.value.proposal)
        assertTrue(vm.state.value.message != Msg.TEMPLATE_FAILED)
    }
}
