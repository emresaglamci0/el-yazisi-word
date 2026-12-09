package app.elyazisi.work

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RetentionTest {
    private val now = 1_000_000_000_000L
    private fun p(expires: Long, notified: Long? = null) =
        Project("p", "n", createdAt = 0, lastModifiedAt = 0, expiresAt = expires, notifiedAt = notified)

    @Test fun touchedExtendsToSevenDays() {
        val t = p(now + DAY_MS, notified = 5).touched(now)
        assertEquals(now, t.lastModifiedAt)
        assertEquals(now + 7 * DAY_MS, t.expiresAt)
        assertNull(t.notifiedAt)
    }

    @Test fun touchedKeepsLongerExpiry() {
        val t = p(now + 25 * DAY_MS, notified = 5).touched(now)
        assertEquals(now + 25 * DAY_MS, t.expiresAt)
        assertEquals(5L, t.notifiedAt)
    }

    @Test fun extendAddsSevenDays() {
        val e = p(now + 3 * DAY_MS, notified = 5).extended(now)
        assertEquals(now + 10 * DAY_MS, e.expiresAt)
        assertNull(e.notifiedAt)
    }

    @Test fun extendCapsAt30Days() {
        assertEquals(now + 30 * DAY_MS, p(now + 28 * DAY_MS).extended(now).expiresAt)
        val full = p(now + 30 * DAY_MS)
        assertEquals(now + 30 * DAY_MS, full.extended(now).expiresAt)
        assertFalse(full.canExtend(now))
        assertTrue(p(now + 29 * DAY_MS).canExtend(now))
    }

    @Test fun clampWhenClockMovedBack() {
        assertEquals(now + 30 * DAY_MS, p(now + 90 * DAY_MS).clampedToClock(now).expiresAt)
        assertEquals(now + 5 * DAY_MS, p(now + 5 * DAY_MS).clampedToClock(now).expiresAt)
    }

    @Test fun daysLeftUnderOneDay() {
        val x = p(now + DAY_MS / 2)
        assertEquals(1, x.daysLeft(now))
        assertTrue(x.expiresWithinDay(now))
        assertEquals(0, p(now - 5).daysLeft(now))
        assertEquals(2, p(now + DAY_MS + 1).daysLeft(now))
        assertFalse(p(now).expiresWithinDay(now))
        assertTrue(p(now).isExpired(now))
        assertFalse(p(now + 1).isExpired(now))
    }

    @Test fun autoNameAddsCounter() {
        val d = LocalDate.of(2026, 12, 9)
        assertEquals("9 Aralık", autoName(d, emptyList()))
        assertEquals("9 Aralık (2)", autoName(d, listOf("9 Aralık")))
        assertEquals("9 Aralık (3)", autoName(d, listOf("9 Aralık", "9 Aralık (2)")))
        assertEquals("1 Şubat", autoName(LocalDate.of(2026, 2, 1), emptyList()))
    }
}
