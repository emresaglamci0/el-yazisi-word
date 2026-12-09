package app.elyazisi.read

import app.elyazisi.net.Http
import app.elyazisi.net.HttpResponse
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.IOException
import java.util.Base64

// gemini-2.5-flash was shut down 2026-12-01 and routes here; 3.5 Flash-Lite is free-tier and defaults to minimal thinking.
const val GEMINI_MODEL = "gemini-3.5-flash-lite"

const val PROMPT = "Bu görüntüdeki el yazısını olduğu gibi yazıya dök. Düzeltme, özet veya yorum ekleme. " +
    "Satır ve paragraf yapısını koru. Türkçe karakterleri (ç, ğ, ı, İ, ö, ş, ü) doğru kullan. " +
    "Okuyamadığın kelimenin yerine [?] yaz. Yalnızca metni döndür."

class GeminiPageReader(
    private val http: Http,
    private val apiKey: () -> String,
    private val model: String = GEMINI_MODEL,
) : PageReader {
    private val url get() = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent"

    private suspend fun post(key: String, parts: List<JsonObject>): HttpResponse {
        val body = buildJsonObject {
            put("contents", buildJsonArray { add(buildJsonObject { put("parts", buildJsonArray { parts.forEach { add(it) } }) }) })
            put("generationConfig", buildJsonObject { put("temperature", 0) })
        }
        val r = http.send("POST", url, mapOf("x-goog-api-key" to key, "Content-Type" to "application/json"), body.toString())
        // Shows up in logcat as System.err; never includes the key.
        if (r.code != 200) System.err.println("Gemini HTTP ${r.code}: ${r.body.take(300)}")
        return r
    }

    override suspend fun read(jpeg: ByteArray): String {
        val image = buildJsonObject {
            put("inline_data", buildJsonObject {
                put("mime_type", "image/jpeg")
                put("data", Base64.getEncoder().encodeToString(jpeg))
            })
        }
        val r = try {
            post(apiKey(), listOf(image, buildJsonObject { put("text", PROMPT) }))
        } catch (e: IOException) {
            throw ReadError.NoInternet
        }
        val invalid = r.body.contains("API_KEY_INVALID") || r.body.contains("PERMISSION_DENIED")
        when {
            r.code == 429 -> throw ReadError.QuotaExceeded
            (r.code == 400 || r.code == 403) && invalid -> throw ReadError.InvalidKey
            r.code != 200 -> throw ReadError.Failed("HTTP ${r.code}: ${r.body.take(300)}")
        }
        return try {
            val parts = Json.parseToJsonElement(r.body).jsonObject["candidates"]?.jsonArray?.firstOrNull()
                ?.jsonObject?.get("content")?.jsonObject?.get("parts")?.jsonArray
            parts?.joinToString("") { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull ?: "" }?.trim()
                ?.ifEmpty { null } ?: BLANK_PAGE
        } catch (e: Exception) {
            throw ReadError.Failed("Bad response: ${r.body.take(300)}")
        }
    }

    /** Throws IOException when offline, so callers can say "no internet" instead of "bad key". */
    suspend fun ping(key: String): Boolean =
        post(key, listOf(buildJsonObject { put("text", "ping") })).code.let { it == 200 || it == 429 } // 429: key valid, daily quota used
}
