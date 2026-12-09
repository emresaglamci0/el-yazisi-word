package app.elyazisi.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.elyazisi.key.AuthException
import app.elyazisi.key.KeySource
import app.elyazisi.key.ProvisionException
import app.elyazisi.key.ProvisionStep
import app.elyazisi.read.PageReader
import app.elyazisi.read.ReadError
import app.elyazisi.work.Page
import app.elyazisi.work.PageStatus
import app.elyazisi.work.Work
import app.elyazisi.work.WorkStore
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

enum class Screen { SETUP, FALLBACK, PAGES, REVIEW }

/** Mapped to strings.xml by the screens; kept as an enum so the ViewModel stays JVM-testable. */
enum class Msg { NO_INTERNET, QUOTA, NOT_TEST_USER, AUTH_CANCELLED, SETUP_FAILED, KEY_INVALID, KEY_REJECTED, LOAD_FAILED, SAVE_FAILED, RECOVERED }

data class UiState(
    val screen: Screen,
    val pages: List<Page> = emptyList(),
    val settingUp: Boolean = false,
    val highlightFallback: Boolean = false,
    /** (current, total) while reading. */
    val progress: Pair<Int, Int>? = null,
    val message: Msg? = null,
)

class AppViewModel(
    private val store: WorkStore,
    private val reader: PageReader,
    private val keys: KeySource,
    private val provision: suspend (String, (ProvisionStep) -> Unit) -> String =
        { _, _ -> throw ProvisionException(ProvisionException.Kind.FAILED, "not wired") },
    private val ping: suspend (String) -> Boolean = { false },
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    private val _state = MutableStateFlow(UiState(if (keys.load() != null) Screen.PAGES else Screen.SETUP))
    val state: StateFlow<UiState> = _state.asStateFlow()

    private val saveLock = Mutex()
    private var readJob: Job? = null
    /** False until load() succeeds: never overwrite a work.json we could not read. */
    private var loaded = false

    private val loadJob: Job = viewModelScope.launch {
        try {
            val work = withContext(io) { store.load() }
            loaded = true
            _state.update { it.copy(pages = work.pages, message = if (store.recoveredFromCorrupt) Msg.RECOVERED else it.message) }
        } catch (e: IOException) {
            _state.update { it.copy(message = Msg.LOAD_FAILED) }
        }
    }

    private val pages get() = _state.value.pages

    fun show(screen: Screen) = _state.update { it.copy(screen = screen, message = null) }

    fun dismissMessage() = _state.update { it.copy(message = null) }

    fun imageBytes(page: Page): ByteArray = store.imageBytes(page)

    fun setup(getToken: suspend () -> String) {
        if (_state.value.settingUp) return
        _state.update { it.copy(settingUp = true, message = null, highlightFallback = false) }
        viewModelScope.launch {
            try {
                val token = getToken()
                val key = withContext(io) { provision(token) {} }
                withContext(io) { keys.save(key) }
                _state.update { it.copy(screen = Screen.PAGES) }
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
                    _state.update { it.copy(screen = Screen.PAGES) }
                } else _state.update { it.copy(message = Msg.KEY_REJECTED) }
            } finally {
                _state.update { it.copy(settingUp = false) }
            }
        }
    }

    fun addScanned(jpegs: List<ByteArray>) {
        viewModelScope.launch {
            loadJob.join()
            if (!loaded) { _state.update { it.copy(message = Msg.SAVE_FAILED) }; return@launch }
            try {
                val added = withContext(io) { jpegs.map { store.addImage(it) } }
                setPages(pages + added)
            } catch (e: IOException) {
                _state.update { it.copy(message = Msg.SAVE_FAILED) }
            }
        }
    }

    fun move(from: Int, to: Int) {
        if (from !in pages.indices || to !in pages.indices) return
        setPages(pages.toMutableList().apply { add(to, removeAt(from)) })
    }

    fun delete(id: String) {
        val page = pages.find { it.id == id } ?: return
        setPages(pages - page)
        viewModelScope.launch(io) { store.deleteImage(page) }
    }

    fun editText(id: String, text: String) = setPages(pages.map { if (it.id == id) it.copy(text = text) else it })

    fun readAll() = read(pages.filter { it.status != PageStatus.DONE }.map { it.id }, toReview = true)

    fun retry(id: String) = read(listOf(id), toReview = false)

    fun newDocument() {
        if (!loaded) return
        readJob?.cancel()
        _state.update { it.copy(pages = emptyList(), progress = null, message = null, screen = Screen.PAGES) }
        viewModelScope.launch { saveLock.withLock { withContext(io) { store.clear() } } }
    }

    private fun read(ids: List<String>, toReview: Boolean) {
        if (!loaded || readJob?.isActive == true) return
        readJob = viewModelScope.launch {
            var stopped = false
            for ((i, id) in ids.withIndex()) {
                val page = pages.find { it.id == id } ?: continue
                _state.update { it.copy(progress = i + 1 to ids.size, message = null) }
                val result: Page? = try {
                    page.copy(text = withContext(io) { reader.read(store.imageBytes(page)) }, status = PageStatus.DONE)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: ReadError.QuotaExceeded) {
                    stop(Msg.QUOTA); null
                } catch (e: ReadError.NoInternet) {
                    stop(Msg.NO_INTERNET); null
                } catch (e: ReadError.InvalidKey) {
                    withContext(io) { keys.clear() }
                    stop(Msg.KEY_INVALID)
                    _state.update { it.copy(screen = Screen.SETUP) }
                    null
                } catch (e: Exception) {
                    page.copy(status = PageStatus.FAILED)
                }
                if (result == null) { stopped = true; break }
                setPages(pages.map { if (it.id == id) result else it })
            }
            _state.update { it.copy(progress = null, screen = if (toReview && it.screen != Screen.SETUP && (if (stopped) pages.any { p -> p.status == PageStatus.DONE } else pages.isNotEmpty())) Screen.REVIEW else it.screen) }
        }
    }

    private fun stop(msg: Msg) = _state.update { it.copy(message = msg) }

    /** Updates state, then persists the latest pages; the lock makes the last write win. */
    private fun setPages(newPages: List<Page>) {
        if (!loaded) return
        _state.update { it.copy(pages = newPages) }
        viewModelScope.launch {
            try {
                saveLock.withLock { withContext(io) { store.save(Work(pages)) } }
            } catch (e: IOException) {
                _state.update { it.copy(message = Msg.SAVE_FAILED) }
            }
        }
    }
}
