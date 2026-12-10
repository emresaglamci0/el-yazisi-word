package app.elyazisi.ui

import app.elyazisi.form.FormData
import app.elyazisi.form.FormTemplate
import app.elyazisi.form.RawCell
import app.elyazisi.form.validate
import app.elyazisi.read.FormReaderApi
import app.elyazisi.read.ReadError
import app.elyazisi.work.Project
import app.elyazisi.work.ProjectStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The form-data part of [AppViewModel], owned by it and kept apart only for size. Saves go through the
 * ViewModel's [change] (touch, persist, last write wins); reads through its queue.
 */
internal class FormFlow(
    private val scope: CoroutineScope,
    private val store: ProjectStore,
    private val reader: FormReaderApi,
    private val io: CoroutineDispatcher,
    private val state: MutableStateFlow<UiState>,
    private val find: (String) -> Project?,
    private val change: (id: String, after: (() -> Unit)?, f: (Project) -> Project?) -> Unit,
    private val enqueue: (ReadJob) -> Unit,
    private val stop: (ReadError) -> Unit,
    private val attempt: suspend (suspend () -> List<RawCell>) -> List<RawCell>?,
    private val sleep: suspend (Long) -> Unit,
) {
    /** Projects whose template is being proposed; one proposal per project at a time. */
    private val proposingIds = mutableSetOf<String>()

    fun isProposing(pid: String) = pid in proposingIds
    /** Locks the (edited) template, rechecks saved values on the phone, then reads the unread participants. */
    fun confirmTemplate(t: FormTemplate, renames: Map<String, String>, dropped: Set<String>) {
        val pid = state.value.open?.id ?: return
        changeForm { it.confirmTemplate(t, renames, dropped) }
        state.update { it.copy(proposal = null, screen = Screen.FORM_REVIEW) }
        readUnread(pid)
    }

    /** Reads participants that are unread or have fields added since; read fields stay as they are. */
    fun readMissingFields() { state.value.open?.let { p -> p.form?.let { readForms(p.id, it.missing()) } } }

    fun setCell(participantId: String, field: String, value: String?) = changeForm { it.setCell(participantId, field, value) }

    fun approve(participantId: String) = changeForm { it.approve(participantId) }

    fun notePrivacy() = changeForm { it.copy(privacyNoted = true) }

    /** Numbers are never given again; the participant's page images go once project.json no longer lists them. */
    fun deleteParticipant(participantId: String) {
        val pid = state.value.open?.id ?: return
        var gone = emptyList<app.elyazisi.work.Page>()
        change(pid, { gone.forEach { store.deleteImage(pid, it) } }) { p ->
            p.form?.participants?.find { it.id == participantId }?.let { part ->
                gone = p.pages.filter { it.id in part.pageIds }
                p.copy(pages = p.pages.filter { it.id !in part.pageIds }, form = p.form.removeParticipant(participantId))
            }
        }
        state.update { if (it.editingParticipantId == participantId) it.copy(editingParticipantId = null, screen = Screen.FORM_REVIEW) else it }
    }

    fun readUnread(pid: String) { find(pid)?.form?.let { f -> readForms(pid, f.participants.filter { !it.read }.map { it.id }) } }

    private fun changeForm(f: (FormData) -> FormData) {
        val pid = state.value.open?.id ?: return
        change(pid, null) { p -> p.form?.let { p.copy(form = f(it)) } }
    }

    private fun readForms(pid: String, ids: List<String>) {
        if (ids.isNotEmpty()) enqueue(ReadJob(pid, ids) { readParticipant(pid, it) })
    }

    /** One request per participant: all its pages and the template. The result is saved as soon as it comes. */
    private suspend fun readParticipant(pid: String, participantId: String) {
        val p = find(pid) ?: return
        val t = p.form?.template ?: return
        val part = p.form.participants.find { it.id == participantId } ?: return
        val pages = part.pageIds.mapNotNull { id -> p.pages.find { it.id == id } }
        state.update { it.copy(message = it.message.takeIf { m -> m == Msg.PAGES_ADDED }) }
        // A failed participant stays unread, so the next "Oku" tries it again.
        val raw = attempt { reader.readForm(pages.map { store.imageBytes(pid, it) }, t) } ?: return
        val cells = validate(t, raw)
        // Template changed while reading: drop the result rather than file it under the wrong fields.
        change(pid, null) { it.form?.takeIf { f -> f.template == t }?.let { f -> it.copy(form = f.applyRead(participantId, cells)) } }
    }

    /** Asks Gemini for a template from the first participant's pages; one call, outside the read queue. */
    fun propose(pid: String) {
        if (pid in proposingIds) return
        val p = find(pid) ?: return
        val first = p.form?.participants?.firstOrNull() ?: return
        val pages = first.pageIds.mapNotNull { id -> p.pages.find { it.id == id } }
        proposingIds += pid
        state.update { it.copy(proposing = it.open?.id == pid || it.proposing, message = it.message.takeIf { m -> m == Msg.PAGES_ADDED }) }
        fun ifOpen(f: (UiState) -> UiState) = state.update { if (it.open?.id == pid) f(it) else it }
        scope.launch {
            try {
                val t = withContext(io) { proposeWithRetry(pages.map { store.imageBytes(pid, it) }) }
                ifOpen { it.copy(proposal = t) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ReadError) {
                if (e is ReadError.RateLimited || e is ReadError.Failed) ifOpen { it.copy(message = Msg.TEMPLATE_FAILED) } else stop(e)
            } catch (e: Exception) {
                ifOpen { it.copy(message = Msg.TEMPLATE_FAILED) }
            } finally {
                proposingIds -= pid
                ifOpen { it.copy(proposing = false) }
            }
        }
    }

    /** Waits out up to 3 per-minute limits, like the read queue. */
    private suspend fun proposeWithRetry(pages: List<ByteArray>): FormTemplate {
        var tries = 0
        while (true) {
            try {
                return reader.proposeTemplate(pages)
            } catch (e: ReadError.RateLimited) {
                if (++tries > 3) throw e
                sleep(e.retryAfterMs.coerceIn(1_000, 120_000))
            }
        }
    }
}
