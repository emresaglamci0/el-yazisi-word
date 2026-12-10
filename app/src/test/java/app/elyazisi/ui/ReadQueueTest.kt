package app.elyazisi.ui

import app.elyazisi.read.ReadError
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadQueueTest {
    private var clock = 1_000_000L
    private val sleeps = mutableListOf<Long>()
    private val stops = mutableListOf<ReadError>()
    private var active = 0
    private var maxActive = 0

    private fun TestScope.queue() = ReadQueue(this, StandardTestDispatcher(testScheduler), { clock }, { sleeps += it })
        .also { it.onStop = { e -> stops += e } }

    /** Tracks how many reads overlap. */
    private suspend fun slowRead() {
        active++; maxActive = maxOf(maxActive, active)
        delay(100)
        active--
    }

    private fun items(n: Int) = (1..n).map { "i$it" }

    @Test fun minuteLimitWaitsAndRetries() = runTest {
        val q = queue()
        var calls = 0
        q.enqueue(ReadJob("p", listOf("a")) { calls++; if (calls == 1) throw ReadError.RateLimited(5000) })
        advanceUntilIdle()
        assertEquals(listOf(5000L), sleeps)
        assertEquals(2, calls)
        assertTrue(stops.isEmpty())
        assertNull(q.state.value.readingProjectId)
    }

    @Test fun dailyLimitStopsQueue() = runTest {
        val q = queue()
        val read = mutableListOf<String>()
        q.enqueue(ReadJob("p1", listOf("a", "b")) { read += it; if (it == "a") throw ReadError.QuotaExceeded })
        q.enqueue(ReadJob("p2", listOf("c")) { read += it })
        advanceUntilIdle()
        assertEquals(listOf(ReadError.QuotaExceeded), stops)
        assertEquals(listOf("a"), read)
        assertNull(q.state.value.readingProjectId)
        assertTrue(q.state.value.queued.isEmpty())
        assertNull(q.state.value.progress)
    }

    @Test fun fastModeRunsUpTo4Concurrently() = runTest {
        val q = queue()
        var done = 0
        q.enqueue(ReadJob("p", items(10)) { slowRead(); done++ })
        advanceUntilIdle()
        assertEquals(4, maxActive)
        assertEquals(10, done)
    }

    @Test fun afterMinuteLimitRunsSerially() = runTest {
        val q = queue()
        var first = true
        q.enqueue(ReadJob("p1", listOf("x")) { if (first) { first = false; throw ReadError.RateLimited(5000) } })
        advanceUntilIdle()
        q.enqueue(ReadJob("p2", items(6)) { slowRead() })
        advanceUntilIdle()
        assertEquals(1, maxActive)
    }

    @Test fun fastModeReturnsAfter10Minutes() = runTest {
        val q = queue()
        var first = true
        q.enqueue(ReadJob("p1", listOf("x")) { if (first) { first = false; throw ReadError.RateLimited(5000) } })
        advanceUntilIdle()
        clock += 10 * 60_000
        q.enqueue(ReadJob("p2", items(6)) { slowRead() })
        advanceUntilIdle()
        assertEquals(4, maxActive)
    }

    @Test fun fatalErrorAfterCancelDoesNotStopNextProject() = runTest {
        val q = queue()
        val read = mutableListOf<String>()
        q.enqueue(ReadJob("p1", listOf("a")) { q.cancel("p1"); throw ReadError.QuotaExceeded })
        q.enqueue(ReadJob("p2", listOf("b", "c")) { delay(100); read += it })
        q.enqueue(ReadJob("p3", listOf("d")) { read += it })
        advanceUntilIdle()
        assertTrue(stops.isEmpty())
        assertEquals(listOf("b", "c", "d"), read)
        assertNull(q.state.value.readingProjectId)
    }
}
