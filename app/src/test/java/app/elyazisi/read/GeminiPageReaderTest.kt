package app.elyazisi.read

import app.elyazisi.net.FakeHttp
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.Base64

class GeminiPageReaderTest {
    private val url = "https://generativelanguage.googleapis.com/v1beta/models/"
    private val jpeg = byteArrayOf(1, 2, 3, 4)

    private fun reader(http: FakeHttp) = GeminiPageReader(http, { "KEY" })

    private suspend fun readError(http: FakeHttp): ReadError =
        try { reader(http).read(jpeg); fail("expected ReadError"); error("unreachable") }
        catch (e: ReadError) { e }

    @Test fun buildsRequestWithImageAndPrompt() = runTest {
        val http = FakeHttp().on("POST", url, body = """{"candidates":[{"content":{"parts":[{"text":"x"}]}}]}""")
        reader(http).read(jpeg)
        val c = http.calls.single()
        assertEquals("${url}gemini-3.5-flash-lite:generateContent", c.url)
        assertEquals("KEY", c.headers["x-goog-api-key"])
        assertTrue(c.body!!.contains(Base64.getEncoder().encodeToString(jpeg)))
        assertTrue(c.body!!.contains("image/jpeg"))
        assertTrue(c.body!!.contains("\"temperature\":0"))
        assertFalse(c.body!!.contains("thinkingBudget")) // Gemini 2.5-only field; 3.x models reject it
        val prompt = kotlinx.serialization.json.Json.parseToJsonElement(c.body!!).toString()
        assertTrue(prompt.contains(PROMPT))
    }

    @Test fun joinsCandidateText() = runTest {
        val http = FakeHttp().on("POST", url, body =
            """{"candidates":[{"content":{"parts":[{"text":"Merhaba "},{"text":"dünya\nşiş"}]}}]}""")
        assertEquals("Merhaba dünya\nşiş", reader(http).read(jpeg))
    }

    @Test fun emptyCandidateReturnsBlankMarker() = runTest {
        assertEquals(BLANK_PAGE, reader(FakeHttp().on("POST", url, body = """{"candidates":[]}""")).read(jpeg))
        assertEquals(BLANK_PAGE, reader(FakeHttp().on("POST", url,
            body = """{"promptFeedback":{"blockReason":"OTHER"}}""")).read(jpeg))
    }

    @Test fun maps429ToQuota() = runTest {
        assertEquals(ReadError.QuotaExceeded, readError(FakeHttp().on("POST", url, 429, "{}")))
    }

    @Test fun maps429PerMinuteToRateLimited() = runTest {
        assertEquals(ReadError.RateLimited(17_000), readError(FakeHttp().on("POST", url, 429,
            """{"error":{"details":[{"violations":[{"quotaId":"GenerateRequestsPerMinutePerProjectPerModel-FreeTier"}]},{"retryDelay": "17s"}]}}""")))
    }

    @Test fun mapsInvalidKey() = runTest {
        assertEquals(ReadError.InvalidKey, readError(FakeHttp().on("POST", url, 400, """{"error":{"status":"INVALID_ARGUMENT","details":[{"reason":"API_KEY_INVALID"}]}}""")))
        assertEquals(ReadError.InvalidKey, readError(FakeHttp().on("POST", url, 403, """{"error":{"status":"PERMISSION_DENIED"}}""")))
    }

    @Test fun mapsIOExceptionToNoInternet() = runTest {
        assertEquals(ReadError.NoInternet, readError(FakeHttp().fail("POST", url)))
    }

    @Test fun otherStatusAndMalformedJsonAreFailed() = runTest {
        val e = readError(FakeHttp().on("POST", url, 500, "boom"))
        assertTrue(e is ReadError.Failed && e.detail.contains("500") && e.detail.contains("boom"))
        assertTrue(readError(FakeHttp().on("POST", url, 200, "not json")) is ReadError.Failed)
    }

    @Test fun pingTreats429AsValid() = runTest {
        assertTrue(reader(FakeHttp().on("POST", url, 429)).ping("K"))
    }

    @Test fun pingTrueOn200FalseOtherwise() = runTest {
        assertTrue(reader(FakeHttp().on("POST", url, 200)).ping("K"))
        assertFalse(reader(FakeHttp().on("POST", url, 403)).ping("K"))
    }

    @Test(expected = java.io.IOException::class) fun pingPropagatesNetworkFailure() = runTest {
        reader(FakeHttp().fail("POST", url)).ping("K")
    }
}
