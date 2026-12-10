package app.elyazisi.read

const val BLANK_PAGE = "[boş sayfa]"

interface PageReader {
    suspend fun read(jpeg: ByteArray): String
}

sealed class ReadError : Exception() {
    data object NoInternet : ReadError()
    /** Per-minute free-tier limit: wait and retry. */
    data class RateLimited(val retryAfterMs: Long) : ReadError()
    /** Per-day free-tier limit: stop until tomorrow. */
    data object QuotaExceeded : ReadError()
    data object InvalidKey : ReadError()
    data class Failed(val detail: String) : ReadError()
}
