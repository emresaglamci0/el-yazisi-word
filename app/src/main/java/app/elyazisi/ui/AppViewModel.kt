package app.elyazisi.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.elyazisi.form.FormData
import app.elyazisi.form.FormTemplate
import app.elyazisi.key.AuthException
import app.elyazisi.key.KeySource
import app.elyazisi.key.ProvisionException
import app.elyazisi.key.ProvisionStep
import app.elyazisi.read.FormReaderApi
import app.elyazisi.read.PageReader
import app.elyazisi.read.ReadError
import app.elyazisi.work.Page
import app.elyazisi.work.PageStatus
import app.elyazisi.work.Project
import app.elyazisi.work.ProjectStore
import app.elyazisi.work.autoName
import app.elyazisi.work.canExtend
import app.elyazisi.work.clampedToClock
import app.elyazisi.work.extended
import app.elyazisi.work.touched
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private val KEY_RE = Regex("^AIza[0-9A-Za-z_-]{35}$")

fun extractKey(clip: String?): String? = clip?.trim()?.takeIf { KEY_RE.matches(it) }

enum class Screen { SETUP, FALLBACK, PROJECTS, PROJECT, EDIT, SETTINGS, TEMPLATE, FORM_REVIEW, PARTICIPANT }

private val PROJECT_SCREENS = setOf(Screen.PROJECT, Screen.EDIT, Screen.TEMPLATE, Screen.FORM_REVIEW, Screen.PARTICIPANT)

/** A form project shows its template until one is confirmed. */
private fun screenOf(p: Project) = when {
    p.form == null -> Screen.PROJECT
    p.form.template == null -> Screen.TEMPLATE
    else -> Screen.FORM_REVIEW
}

/** Mapped to strings.xml by the screens; kept as an enum so the ViewModel stays JVM-testable. */
enum class Msg { NO_INTERNET, QUOTA, NOT_TEST_USER, AUTH_CANCELLED, SETUP_FAILED, KEY_INVALID, KEY_REJECTED, LOAD_FAILED, SAVE_FAILED, RECOVERED, PROJECT_DELETED, PAGES_ADDED, EXTEND_MAXED, TEMPLATE_FAILED }

data class UiState(
    val screen: Screen,
    /** Most recently changed first. */
    val projects: List<Project> = emptyList(),
    val open: Project? = null,
    val editingPageId: String? = null,
    val editingParticipantId: String? = null,
    /** Gemini is proposing a template for the open form. */
    val proposing: Boolean = false,
    /** The proposed template, shown until confirmed; not saved (an unconfirmed form keeps template == null). */
    val proposal: FormTemplate? = null,
    /** The project being read now; [queued] wait their turn. */
    val readingProjectId: String? = null,
    val queued: List<String> = emptyList(),
    /** (finished, total) of [readingProjectId]'s batch. */
    val progress: Pair<Int, Int>? = null,
    /** Waiting out Gemini's per-minute limit. */
    val waiting: Boolean = false,
    val settingUp: Boolean = false,
    val highlightFallback: Boolean = false,
    val message: Msg? = null,
    /** Page count behind [Msg.PAGES_ADDED]. */
    val addedCount: Int = 0,
)

class AppViewModel(
    private val store: ProjectStore,
    private val reader: PageReader,
    private val keys: KeySource,
    private val provision: suspend (String, (ProvisionStep) -> Unit) -> String =
        { _, _ -> throw ProvisionException(ProvisionException.Kind.FAILED, "not wired") },
    private val ping: suspend (String) -> Boolean = { false },
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val now: () -> Long = System::currentTimeMillis,
    private val today: () -> java.time.LocalDate = java.time.LocalDate::now,
    private val formReader: FormReaderApi = object : FormReaderApi {
        override suspend fun proposeTemplate(pages: List<ByteArray>): FormTemplate = error("not wired")
        override suspend fun readForm(pages: List<ByteArray>, template: FormTemplate): List<app.elyazisi.form.RawCell> = error("not wired")
    },
    private val sleep: suspend (Long) -> Unit = { kotlinx.coroutines.delay(it) },
) : ViewModel() {
    private val _state = MutableStateFlow(UiState(if (keys.load() != null) Screen.PROJECTS else Screen.SETUP))
    val state: StateFlow<UiState> = _state.asStateFlow()

    private val saveLock = Mutex()
    private val forms = FormFlow(
        viewModelScope, store, formReader, io, _state, ::find,
        change = { id, after, f -> change(id, after = after, f = f) },
        enqueue = { if (loaded) queue.enqueue(it) },
        stop = { stop(it) },
        attempt = { attempt(it) },
        sleep = sleep,
    )
    private val queue = ReadQueue(viewModelScope, io, now, sleep).also { it.onStop = ::stop }
    /** False until startup succeeds: never write over projects we could not read. */
    private var loaded = false

    private val loadJob: Job = viewModelScope.launch {
        try {
            val list = withContext(io) {
                // On failure current/ stays for the next start; other projects still load.
                try { store.migrateV1(now()) } catch (e: Exception) {}
                store.purgeExpired(now())
                store.list().map { p -> p.clampedToClock(now()).also { if (it != p) store.save(it) } }
            }
            loaded = true
            _state.update { it.copy(projects = list, message = if (store.recoveredFromCorrupt) Msg.RECOVERED else it.message) }
        } catch (e: IOException) {
            _state.update { it.copy(message = Msg.LOAD_FAILED) }
        }
    }

    init {
        viewModelScope.launch {
            queue.state.collect { q ->
                _state.update { it.copy(readingProjectId = q.readingProjectId, queued = q.queued, progress = q.progress, waiting = q.waiting) }
            }
        }
    }

    private fun find(id: String) = _state.value.projects.find { it.id == id }

    fun show(screen: Screen) = _state.update { it.copy(screen = screen, message = null) }

    fun dismissMessage() = _state.update { it.copy(message = null) }

    fun imageBytes(projectId: String, page: Page): ByteArray = store.imageBytes(projectId, page)

    fun setup(getToken: suspend () -> String) {
        if (_state.value.settingUp) return
        _state.update { it.copy(settingUp = true, message = null, highlightFallback = false) }
        viewModelScope.launch {
            try {
                val token = getToken()
                val key = withContext(io) { provision(token) {} }
                withContext(io) { keys.save(key) }
                _state.update { it.copy(screen = Screen.PROJECTS) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: AuthException) {
                when {
                    e.notTestUser -> _state.update { it.copy(message = Msg.NOT_TEST_USER) }
                    e.cancelled -> _state.update { it.copy(message = Msg.AUTH_CANCELLED) }
                    else -> _state.update { it.copy(message = Msg.SETUP_FAILED, highlightFallback = true) }
                }
            } catch (e: ProvisionException) {
                if (e.kind == ProvisionException.Kind.NETWORK) _state.update { it.copy(message = Msg.NO_INTERNET) }
                else _state.update { it.copy(message = Msg.SETUP_FAILED, highlightFallback = true) }
            } catch (e: Exception) {
                _state.update { it.copy(message = Msg.SETUP_FAILED, highlightFallback = true) }
            } finally {
                _state.update { it.copy(settingUp = false) }
            }
        }
    }

    fun submitManualKey(key: String) {
        if (_state.value.settingUp) return
        _state.update { it.copy(settingUp = true, message = null) }
        viewModelScope.launch {
            try {
                val ok = try { withContext(io) { ping(key) } } catch (e: CancellationException) { throw e }
                    catch (e: IOException) { _state.update { it.copy(message = Msg.NO_INTERNET) }; return@launch }
                    catch (e: Exception) { false }
                if (ok) {
                    withContext(io) { keys.save(key) }
                    _state.update { it.copy(screen = Screen.PROJECTS) }
                } else _state.update { it.copy(message = Msg.KEY_REJECTED) }
            } finally {
                _state.update { it.copy(settingUp = false) }
            }
        }
    }

    /** Forgets the key; projects stay on the phone. A read in flight fails on the missing key and stops. */
    fun signOut() {
        queue.cancelAll()
        viewModelScope.launch {
            withContext(io) { keys.clear() }
            _state.update { it.copy(screen = Screen.SETUP, message = null) }
        }
    }

    /** Called when the app returns to the foreground: drops projects that expired while the process lived on. */
    fun refresh() {
        viewModelScope.launch {
            loadJob.join()
            if (!loaded) return@launch
            val gone = saveLock.withLock { withContext(io) { store.purgeExpired(now()) } }
            val wasOpen = _state.value.open?.id in gone
            gone.forEach { forget(it) }
            if (wasOpen) _state.update { it.copy(message = Msg.PROJECT_DELETED) }
        }
    }

    fun openProject(id: String) {
        viewModelScope.launch {
            loadJob.join()
            val p = find(id)
            if (p == null || !withContext(io) { store.exists(id) }) {
                forget(id)
                _state.update { it.copy(screen = Screen.PROJECTS, message = Msg.PROJECT_DELETED) }
            } else {
                _state.update { it.copy(open = p, editingPageId = null, editingParticipantId = null, proposal = null, proposing = forms.isProposing(id), screen = screenOf(p), message = null) }
                // A form left without a template (proposal failed, app closed) asks again rather than stay stuck.
                if (p.form != null && p.form.template == null) forms.propose(id)
            }
        }
    }

    fun closeProject() = _state.update { it.copy(open = null, editingPageId = null, editingParticipantId = null, proposal = null, proposing = false, screen = Screen.PROJECTS, message = null) }

    fun editPage(pageId: String) = _state.update { it.copy(editingPageId = pageId, screen = Screen.EDIT) }

    fun newProjectFromScan(jpegs: List<ByteArray>) = create(jpegs, null)

    /** Pages are split into participants in scan order; Gemini then proposes a template from the first one. */
    fun newFormFromScan(jpegs: List<ByteArray>, pagesPerForm: Int) = create(jpegs, FormData(pagesPerForm.coerceAtLeast(1)))

    private fun create(jpegs: List<ByteArray>, form: FormData?) {
        if (jpegs.isEmpty()) return
        viewModelScope.launch {
            loadJob.join()
            if (!loaded) { _state.update { it.copy(message = Msg.SAVE_FAILED) }; return@launch }
            try {
                val names = _state.value.projects.map { it.name }
                val p = saveLock.withLock {
                    withContext(io) {
                        val c = store.create(autoName(today(), names), now())
                        try {
                            val pages = jpegs.map { store.addImage(c.id, it) }
                            c.copy(pages = pages, form = form?.addParticipants(pages.map { it.id })).also { store.save(it) }
                        } catch (e: Exception) {
                            store.delete(c.id) // no half-made project
                            throw e
                        }
                    }
                }
                put(p)
                _state.update { it.copy(open = p, editingPageId = null, editingParticipantId = null, proposal = null, proposing = false, screen = screenOf(p), addedCount = jpegs.size, message = Msg.PAGES_ADDED) }
                if (form != null) forms.propose(p.id)
            } catch (e: IOException) {
                _state.update { it.copy(message = Msg.SAVE_FAILED) }
            }
        }
    }

    /** Adds to the open project; if it is gone, the scan becomes a new project instead of being lost. */
    fun addPages(jpegs: List<ByteArray>) {
        if (jpegs.isEmpty()) return
        val pid = _state.value.open?.id ?: return newProjectFromScan(jpegs)
        addImages(pid, jpegs, { newProjectFromScan(jpegs) }) { p, added -> p.copy(pages = p.pages + added) }
    }

    /** New participants continue the numbering; with a confirmed template they are read at once. */
    fun addForms(jpegs: List<ByteArray>) {
        if (jpegs.isEmpty()) return
        val open = _state.value.open ?: return
        val form = open.form ?: return
        addImages(open.id, jpegs, { newFormFromScan(jpegs, form.pagesPerForm) }, then = { forms.readUnread(open.id) }) { p, added ->
            p.copy(pages = p.pages + added, form = p.form?.addParticipants(added.map { it.id }))
        }
    }

    private fun addImages(pid: String, jpegs: List<ByteArray>, orNew: () -> Unit, then: () -> Unit = {}, f: (Project, List<Page>) -> Project) {
        viewModelScope.launch {
            try {
                // Under the lock so a concurrent delete cannot leave stray images behind.
                val added = saveLock.withLock { withContext(io) { if (store.exists(pid)) jpegs.map { store.addImage(pid, it) } else null } }
                if (added == null) {
                    forget(pid)
                    orNew()
                    return@launch
                }
                change(pid) { f(it, added) }
                _state.update { it.copy(addedCount = added.size, message = Msg.PAGES_ADDED) }
                then()
            } catch (e: IOException) {
                _state.update { it.copy(message = Msg.SAVE_FAILED) }
            }
        }
    }

    fun movePage(from: Int, to: Int) = changeOpen { p ->
        if (from !in p.pages.indices || to !in p.pages.indices) null
        else p.copy(pages = p.pages.toMutableList().apply { add(to, removeAt(from)) })
    }

    fun deletePage(pageId: String) {
        val pid = _state.value.open?.id ?: return
        val page = find(pid)?.pages?.find { it.id == pageId } ?: return
        // The image goes only after project.json no longer lists it.
        change(pid, after = { store.deleteImage(pid, page) }) { p -> p.copy(pages = p.pages - page) }
    }

    /** A pending or failed page the user typed in counts as read, so a later read never overwrites it. */
    fun editText(pageId: String, text: String) = changeOpen { p ->
        p.copy(pages = p.pages.map {
            if (it.id != pageId) it
            else it.copy(text = text, status = if (it.status != PageStatus.DONE && text.isNotBlank()) PageStatus.DONE else it.status)
        })
    }

    fun rename(name: String) = changeOpen { p -> name.trim().takeIf { it.isNotEmpty() }?.let { p.copy(name = it) } }

    fun extend() {
        val p = _state.value.open ?: return
        if (!p.canExtend(now())) _state.update { it.copy(message = Msg.EXTEND_MAXED) }
        else change(p.id, touch = false) { it.extended(now()) }
    }

    fun deleteProject(id: String) {
        if (!loaded) return
        forget(id)
        viewModelScope.launch { saveLock.withLock { withContext(io) { store.delete(id) } } }
    }

    fun readAll() {
        val p = _state.value.open ?: return
        if (p.form != null) forms.readUnread(p.id) else enqueue(p.id, null)
    }

    // --- form verisi (logic in FormFlow) ---

    fun retryProposal() { _state.value.open?.id?.let(forms::propose) }
    fun confirmTemplate(t: FormTemplate, renames: Map<String, String> = emptyMap(), dropped: Set<String> = emptySet()) =
        forms.confirmTemplate(t, renames, dropped)
    fun readMissingFields() = forms.readMissingFields()
    fun setCell(participantId: String, field: String, value: String?) = forms.setCell(participantId, field, value)
    fun approve(participantId: String) = forms.approve(participantId)
    fun notePrivacy() = forms.notePrivacy()
    fun openParticipant(id: String) = _state.update { it.copy(editingParticipantId = id, screen = Screen.PARTICIPANT) }
    fun deleteParticipant(participantId: String) = forms.deleteParticipant(participantId)

    /** Reads one page; while another project is being read, queues this project's unread pages instead. */
    fun retry(pageId: String) { _state.value.open?.id?.let { enqueue(it, pageId) } }

    private fun enqueue(pid: String, only: String?) {
        if (!loaded) return
        // While another project is read, a retry queues all of this project's unread pages.
        val ids = only?.takeIf { queue.state.value.readingProjectId == null }?.let { listOf(it) }
            ?: find(pid)?.pages.orEmpty().filter { it.status != PageStatus.DONE }.map { it.id }
        queue.enqueue(ReadJob(pid, ids) { readPage(pid, it) })
    }

    private suspend fun readPage(pid: String, pageId: String) {
        // Skips pages typed in while the project waited its turn.
        val page = find(pid)?.pages?.find { it.id == pageId && it.status != PageStatus.DONE } ?: return
        // Clears old errors, but lets "N sayfa eklendi" finish showing.
        _state.update { it.copy(message = it.message.takeIf { m -> m == Msg.PAGES_ADDED }) }
        val text = attempt { reader.read(store.imageBytes(pid, page)) }
        change(pid) { p ->
            p.copy(pages = p.pages.map {
                if (it.id != pageId) it else if (text == null) it.copy(status = PageStatus.FAILED) else it.copy(text = text, status = PageStatus.DONE)
            })
        }
    }

    /** Runs [block] on [io]; null if this item failed. Queue-level errors (rate limit, quota, internet, key) go up. */
    private suspend fun <T> attempt(block: suspend () -> T): T? = try {
        withContext(io) { block() }
    } catch (e: ReadError.Failed) {
        null
    } catch (e: CancellationException) {
        throw e
    } catch (e: ReadError) {
        throw e
    } catch (e: Exception) {
        null
    }

    /** A fatal read error has stopped the whole queue. */
    private fun stop(e: ReadError) {
        when (e) {
            ReadError.QuotaExceeded -> _state.update { it.copy(message = Msg.QUOTA) }
            ReadError.NoInternet -> _state.update { it.copy(message = Msg.NO_INTERNET) }
            ReadError.InvalidKey -> {
                _state.update { it.copy(message = Msg.KEY_INVALID) }
                viewModelScope.launch {
                    withContext(io) { keys.clear() }
                    _state.update { it.copy(screen = Screen.SETUP) }
                }
            }
            else -> {}
        }
    }

    /** Drops a project from memory and the queue; cancels its read. */
    private fun forget(id: String) {
        _state.update { s ->
            val wasOpen = s.open?.id == id
            s.copy(
                projects = s.projects.filter { it.id != id },
                open = if (wasOpen) null else s.open, editingPageId = if (wasOpen) null else s.editingPageId,
                editingParticipantId = if (wasOpen) null else s.editingParticipantId, proposal = if (wasOpen) null else s.proposal, proposing = if (wasOpen) false else s.proposing,
                screen = if (wasOpen && s.screen in PROJECT_SCREENS) Screen.PROJECTS else s.screen,
            )
        }
        queue.cancel(id)
    }

    private fun changeOpen(f: (Project) -> Project?) { _state.value.open?.id?.let { change(it, f = f) } }

    /** Applies [f] (null = no change) in memory, touching unless told not to, then persists. */
    private fun change(id: String, touch: Boolean = true, after: (() -> Unit)? = null, f: (Project) -> Project?) {
        val p = find(id) ?: return
        val n = f(p) ?: return
        put(if (touch) n.touched(now()) else n)
        persist(id, after)
    }

    private fun put(p: Project) = _state.update { s ->
        s.copy(
            projects = (s.projects.filter { it.id != p.id } + p).sortedByDescending { it.lastModifiedAt },
            open = if (s.open?.id == p.id) p else s.open,
        )
    }

    /** Saves the latest in-memory copy; the lock makes the last write win. A project gone from disk is dropped, not recreated. */
    private fun persist(id: String, after: (() -> Unit)? = null) {
        viewModelScope.launch {
            try {
                val gone = saveLock.withLock {
                    withContext(io) {
                        val p = find(id) ?: return@withContext false
                        if (!store.exists(id)) return@withContext true
                        store.save(p)
                        after?.invoke()
                        false
                    }
                }
                if (gone) {
                    val wasOpen = _state.value.open?.id == id
                    forget(id)
                    if (wasOpen) _state.update { it.copy(message = Msg.PROJECT_DELETED) }
                }
            } catch (e: IOException) {
                _state.update { it.copy(message = Msg.SAVE_FAILED) }
            }
        }
    }
}
