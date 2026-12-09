package app.elyazisi.work

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NoticesTest {
    private val now = 1_000_000_000_000L
    private fun p(expires: Long, notified: Long? = null) =
        Project("p", "n", createdAt = 0, lastModifiedAt = 0, expiresAt = expires, notifiedAt = notified)

    @Test fun dueWithinDayAndNotNotified() {
        val a = p(now + DAY_MS / 2)
        assertEquals(listOf(a), dueForNotice(listOf(a, p(now + 3 * DAY_MS)), now))
    }

    @Test fun alreadyNotifiedSkipped() {
        assertTrue(dueForNotice(listOf(p(now + DAY_MS / 2, notified = now - 1)), now).isEmpty())
    }

    @Test fun extendedClearsNotice() {
        val e = p(now + DAY_MS / 2, notified = now - 1).extended(now)
        assertNull(e.notifiedAt)
        assertTrue(dueForNotice(listOf(e), now).isEmpty()) // now ~7.5 days out
    }

    @Test fun expiredNotDue() {
        assertTrue(dueForNotice(listOf(p(now), p(now - 1)), now).isEmpty())
    }
}
