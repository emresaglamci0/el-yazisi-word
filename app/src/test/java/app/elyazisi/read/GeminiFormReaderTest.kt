package app.elyazisi.read

import app.elyazisi.form.FieldType
import app.elyazisi.form.FormField
import app.elyazisi.form.FormTemplate
import app.elyazisi.form.ItemGroup
import app.elyazisi.net.FakeHttp
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class GeminiFormReaderTest {
    private val url = "https://generativelanguage.googleapis.com/v1beta/models/"
    private val jpeg = byteArrayOf(1, 2, 3, 4)

    private fun reader(http: FakeHttp) = GeminiFormReader(http, { "KEY" })

    private fun reply(json: String): String {
        val text = kotlinx.serialization.json.JsonPrimitive(json).toString()
        return """{"candidates":[{"content":{"parts":[{"text":$text}]}}]}"""
    }

    private suspend fun readError(http: FakeHttp): ReadError =
        try { reader(http).readForm(listOf(jpeg), FormTemplate()); fail("expected ReadError"); error("unreachable") }
        catch (e: ReadError) { e }

    @Test fun proposeBuildsSchemaRequest() = runTest {
        val http = FakeHttp().on("POST", url, body = reply("""{"alanlar":[],"gruplar":[],"kagit_no_var":false}"""))
        reader(http).proposeTemplate(listOf(jpeg, jpeg))
        val b = http.calls.single().body!!
        assertEquals("KEY", http.calls.single().headers["x-goog-api-key"])
        assertTrue(b.contains("\"responseMimeType\":\"application/json\""))
        assertTrue(b.contains("responseSchema"))
        assertFalse(b.contains("thinkingBudget"))
        assertEquals(2, Regex("inline_data").findAll(b).count())
        assertTrue(kotlinx.serialization.json.Json.parseToJsonElement(b).toString().contains(TEMPLATE_PROMPT))
    }

    @Test fun proposeCleansNames() = runTest {
        val http = FakeHttp().on("POST", url, body = reply("""{
            "alanlar":[{"ad":"Yaşınız","soru":"Yaşınız?","tur":"sayi","min":1,"max":99},
                       {"ad":"yasiniz","soru":"Yaş","tur":"metin"},
                       {"soru":"Cinsiyet","tur":"secenek","secenekler":["K","E"]}],
            "gruplar":[{"onek":"m","bas":1,"bit":3,"min":1,"max":5,"maddeler":["a","b","c"]},
                       {"onek":"m","bas":1,"bit":2,"min":1,"max":5},
                       {"onek":"x","bas":5,"bit":1,"min":1,"max":5}],
            "kagit_no_var":false}"""))
        val t = reader(http).proposeTemplate(listOf(jpeg))
        assertEquals(listOf("yasiniz", "yasiniz_2", "cinsiyet"), t.fields.map { it.name })
        assertEquals(FieldType.NUMBER, t.fields[0].type)
        assertEquals("Yaşınız?", t.fields[0].label)
        assertEquals(FieldType.CHOICE, t.fields[2].type)
        assertEquals(listOf("K", "E"), t.fields[2].options)
        assertEquals(listOf(ItemGroup("m", 1, 3, 1, 5, listOf("a", "b", "c")), ItemGroup("m_2", 1, 2, 1, 5)), t.groups)
        val names = t.allFields().map { it.name }
        assertEquals(names.size, names.toSet().size)
    }

    @Test fun proposeAddsPaperNo() = runTest {
        val http = FakeHttp().on("POST", url, body = reply("""{"alanlar":[{"ad":"yas","soru":"Yaş","tur":"sayi"}],"gruplar":[],"kagit_no_var":true}"""))
        val t = reader(http).proposeTemplate(listOf(jpeg))
        assertEquals(FormField("kagit_no", "Kâğıt no", FieldType.TEXT), t.fields.first())
        assertEquals(2, t.fields.size)
    }

    @Test fun readParsesCells() = runTest {
        val http = FakeHttp().on("POST", url, body = reply("""{"alanlar":[
            {"ad":"m1","deger":"3","durum":"ok"},
            {"ad":"m2","durum":"coklu","degerler":["2","3"]},
            {"ad":"m3","durum":"bos"}]}"""))
        val tpl = FormTemplate(groups = listOf(ItemGroup("m", 1, 3, 1, 5)))
        val cells = reader(http).readForm(listOf(jpeg), tpl)
        assertEquals(3, cells.size)
        assertEquals("3", cells[0].value)
        assertEquals(listOf("2", "3"), cells[1].values)
        assertEquals("coklu", cells[1].status)
        assertEquals(null, cells[2].value)
        val body = http.calls.single().body!!
        assertTrue(body.contains("responseSchema"))
        assertTrue(body.contains("m1"))
    }

    @Test fun readSendsLabels() = runTest {
        val http = FakeHttp().on("POST", url, body = reply("""{"alanlar":[]}"""))
        val tpl = FormTemplate(
            listOf(FormField("yas", "Kaç yaşındasınız", FieldType.NUMBER), FormField("not", "", FieldType.TEXT)),
            listOf(ItemGroup("m", 1, 2, 1, 5, listOf("Madde bir metni"))),
        )
        reader(http).readForm(listOf(jpeg), tpl)
        val b = kotlinx.serialization.json.Json.parseToJsonElement(http.calls.single().body!!).toString()
        assertTrue(b.contains("Kaç yaşındasınız"))
        assertTrue(b.contains("Madde bir metni"))
        assertTrue(b.contains("\\\"tur\\\":\\\"sayi\\\""))
        assertTrue(b.contains("\\\"tur\\\":\\\"madde\\\""))
        assertTrue(b.contains("\\\"tur\\\":\\\"metin\\\""))
    }

    @Test fun hugeGroupDropped() = runTest {
        val http = FakeHttp().on("POST", url, body = reply("""{"alanlar":[{"ad":" ","soru":"Yaş","tur":"sayi"}],
            "gruplar":[{"onek":"m","bas":1,"bit":501,"min":1,"max":5},
            {"onek":"o","bas":0,"bit":2147483647,"min":1,"max":5},
            {"onek":"p","bas":-2000000000,"bit":2000000000,"min":1,"max":5},{"onek":"k","bas":1,"bit":500,"min":1,"max":5}],
            "kagit_no_var":false}"""))
        val t = reader(http).proposeTemplate(listOf(jpeg))
        assertEquals(listOf("k"), t.groups.map { it.prefix })
        assertEquals("yas", t.fields.single().name)
    }

    @Test fun read429MinuteIsRateLimited() = runTest {
        assertEquals(ReadError.RateLimited(17_000), readError(FakeHttp().on("POST", url, 429,
            """{"error":{"details":[{"violations":[{"quotaId":"GenerateRequestsPerMinutePerProjectPerModel-FreeTier"}]},{"retryDelay": "17s"}]}}""")))
    }

    @Test fun read429DayIsQuota() = runTest {
        assertEquals(ReadError.QuotaExceeded, readError(FakeHttp().on("POST", url, 429,
            """{"error":{"details":[{"violations":[{"quotaId":"GenerateRequestsPerDayPerProjectPerModel-FreeTier"}]}]}}""")))
    }

    @Test fun malformedJsonIsFailed() = runTest {
        assertTrue(readError(FakeHttp().on("POST", url, 200, "not json")) is ReadError.Failed)
        assertTrue(readError(FakeHttp().on("POST", url, 200, reply("{{nope"))) is ReadError.Failed)
        assertTrue(readError(FakeHttp().on("POST", url, 200, """{"candidates":[]}""")) is ReadError.Failed)
    }

    @Test fun mapsOtherErrors() = runTest {
        assertEquals(ReadError.NoInternet, readError(FakeHttp().fail("POST", url)))
        assertEquals(ReadError.InvalidKey, readError(FakeHttp().on("POST", url, 403, """{"error":{"status":"PERMISSION_DENIED"}}""")))
        assertTrue(readError(FakeHttp().on("POST", url, 500, "boom")) is ReadError.Failed)
    }
}
