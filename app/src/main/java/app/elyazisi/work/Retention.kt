package app.elyazisi.work

import java.time.LocalDate
import kotlin.math.max
import kotlin.math.min

const val DAY_MS = 86_400_000L

private val MONTHS = listOf("Ocak", "Şubat", "Mart", "Nisan", "Mayıs", "Haziran", "Temmuz", "Ağustos", "Eylül", "Ekim", "Kasım", "Aralık")

fun Project.touched(now: Long): Project {
    val e = max(expiresAt, now + 7 * DAY_MS)
    return copy(lastModifiedAt = now, expiresAt = e, notifiedAt = if (e != expiresAt) null else notifiedAt)
}

fun Project.extended(now: Long): Project =
    copy(expiresAt = min(expiresAt + 7 * DAY_MS, now + 30 * DAY_MS), notifiedAt = null)

fun Project.canExtend(now: Long): Boolean = expiresAt < now + 30 * DAY_MS

fun Project.clampedToClock(now: Long): Project =
    if (expiresAt > now + 30 * DAY_MS) copy(expiresAt = now + 30 * DAY_MS) else this

fun Project.daysLeft(now: Long): Int = max(0L, (expiresAt - now + DAY_MS - 1) / DAY_MS).toInt()

fun Project.expiresWithinDay(now: Long): Boolean = expiresAt - now in 1..DAY_MS

fun Project.isExpired(now: Long): Boolean = expiresAt <= now

fun autoName(date: LocalDate, existing: Collection<String>): String {
    val base = "${date.dayOfMonth} ${MONTHS[date.monthValue - 1]}"
    if (base !in existing) return base
    var n = 2
    while ("$base ($n)" in existing) n++
    return "$base ($n)"
}
