package app.elyazisi.read

import org.junit.Assert.assertEquals
import org.junit.Test

class RateLimitTest {
    private fun body(quotaId: String, delay: String? = null) = """{"error":{"code":429,"status":"RESOURCE_EXHAUSTED","details":[
        {"@type":"type.googleapis.com/google.rpc.QuotaFailure","violations":[{"quotaId":"$quotaId"}]}""" +
        (delay?.let { """,{"@type":"type.googleapis.com/google.rpc.RetryInfo","retryDelay": "$it"}""" } ?: "") + "]}}"

    @Test fun perDayIsQuota() {
        assertEquals(ReadError.QuotaExceeded, classify429(body("GenerateRequestsPerDayPerProjectPerModel-FreeTier", "40s")))
    }

    @Test fun perMinuteWithRetryDelay() {
        assertEquals(ReadError.RateLimited(17_000), classify429(body("GenerateRequestsPerMinutePerProjectPerModel-FreeTier", "17s")))
        assertEquals(ReadError.RateLimited(1_500), classify429(body("GenerateRequestsPerMinutePerProjectPerModel-FreeTier", "1.5s")))
    }

    @Test fun perMinuteWithoutDelayDefaults30s() {
        assertEquals(ReadError.RateLimited(30_000), classify429(body("GenerateRequestsPerMinutePerProjectPerModel-FreeTier")))
    }

    @Test fun unknownIsQuota() {
        assertEquals(ReadError.QuotaExceeded, classify429("{}"))
    }
}
