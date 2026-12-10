package app.elyazisi.read

private val RETRY_DELAY = Regex(""""retryDelay"\s*:\s*"([0-9.]+)s"""")

/** Gemini's 429 names the exhausted quota: per-minute is a short wait, per-day (or unknown) ends the day's reading. */
fun classify429(body: String): ReadError = when {
    "PerDay" in body -> ReadError.QuotaExceeded
    "PerMinute" in body -> ReadError.RateLimited(
        RETRY_DELAY.find(body)?.groupValues?.get(1)?.toDoubleOrNull()?.let { (it * 1000).toLong() } ?: 30_000
    )
    else -> ReadError.QuotaExceeded
}

