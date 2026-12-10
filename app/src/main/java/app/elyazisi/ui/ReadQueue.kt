package app.elyazisi.ui

import app.elyazisi.read.ReadError
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** [read] reads and saves one item; it handles per-item failures and throws only queue-level [ReadError]s. */
class ReadJob(val projectId: String, val itemIds: List<String>, val read: suspend (itemId: String) -> Unit)

data class QueueState(
    val readingProjectId: String? = null,
    val queued: List<String> = emptyList(),
    /** (finished, total) of [readingProjectId]'s items. */
    val progress: Pair<Int, Int>? = null,
    /** Waiting out the per-minute limit. */
    val waiting: Boolean = false,
)

private const val FAST_LIMIT = 4
private const val FAST_AFTER_MS = 10 * 60_000L

/**
 * Reads projects one after another; within a project up to 4 items at once ("fast mode") until a per-minute
 * limit is hit, then one at a time for 10 minutes. Runs on [scope] (main), so [ReadJob.read] must move the
 * network call to [io] itself and its saves stay serialized.
 */
class ReadQueue(
    private val scope: CoroutineScope,
    @Suppress("unused") private val io: CoroutineDispatcher,
    private val now: () -> Long,
    private val sleep: suspend (Long) -> Unit = { delay(it) },
) {
    /** Called when a daily quota, missing internet or a bad key stops the whole queue. */
    var onStop: (ReadError) -> Unit = {}

    private val _state = MutableStateFlow(QueueState())
    val state: StateFlow<QueueState> = _state.asStateFlow()

    private val pending = ArrayDeque<ReadJob>()
    private var current: Job? = null
    private var lastMinuteLimit: Long? = null
    private var waiters = 0

    private fun fast() = lastMinuteLimit.let { it == null || now() - it >= FAST_AFTER_MS }

    /** Ignored while the same project is being read or waits its turn. */
    fun enqueue(job: ReadJob) {
        if (job.projectId == _state.value.readingProjectId || pending.any { it.projectId == job.projectId }) return
        pending += job
        if (current == null) pump() else _state.update { it.copy(queued = pending.map { j -> j.projectId }) }
    }

    /** Drops a project from the queue; cancels its items if it is being read. */
    fun cancel(projectId: String) {
        pending.removeAll { it.projectId == projectId }
        if (_state.value.readingProjectId == projectId) { current?.cancel(); pump() }
        else _state.update { it.copy(queued = pending.map { j -> j.projectId }) }
    }

    fun cancelAll() {
        pending.clear()
        current?.cancel()
        pump()
    }

    /** Starts the next project, or goes idle. */
    private fun pump() {
        val job = pending.removeFirstOrNull()
        _state.value = QueueState(job?.projectId, pending.map { it.projectId }, job?.let { 0 to it.itemIds.size })
        current = job?.let {
            scope.launch {
                val stopped = try { readProject(it); null } catch (e: ReadError) { e }
                // Cancelled meanwhile (project deleted, sign-out): the queue has moved on without us.
                if (current !== coroutineContext[Job]) return@launch
                if (stopped != null) { pending.clear(); onStop(stopped) }
                pump()
            }
        }
    }

    private suspend fun readProject(job: ReadJob) = coroutineScope {
        var running = 0
        var done = 0
        val freed = Channel<Unit>(Channel.UNLIMITED)
        for (id in job.itemIds) {
            while (running >= (if (fast()) FAST_LIMIT else 1)) freed.receive()
            running++
            launch {
                try {
                    readWithRetry(job, id)
                    done++
                    _state.update { it.copy(progress = done to job.itemIds.size) }
                } finally {
                    running--
                    freed.trySend(Unit)
                }
            }
        }
    }

    private suspend fun readWithRetry(job: ReadJob, id: String) {
        while (true) {
            try {
                return job.read(id)
            } catch (e: ReadError.RateLimited) {
                lastMinuteLimit = now()
                waiters++
                _state.update { it.copy(waiting = true) }
                try {
                    sleep(e.retryAfterMs.coerceIn(1_000, 120_000))
                } finally {
                    waiters--
                    _state.update { it.copy(waiting = waiters > 0) }
                }
            }
        }
    }
}
