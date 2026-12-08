package app.elyazisi.key

import app.elyazisi.net.Http
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.IOException
import java.net.URLEncoder
import kotlin.random.Random

enum class ProvisionStep { SEARCHING, CREATING_PROJECT, ENABLING_API, CREATING_KEY, TESTING }

class ProvisionException(val kind: Kind, message: String) : Exception(message) {
    enum class Kind { NETWORK, TERMS_REQUIRED, FAILED }
}

class KeyProvisioner(
    private val http: Http,
    private val ping: suspend (String) -> Boolean,
    private val sleep: suspend (Long) -> Unit = { delay(it) },
) {
    companion object {
        const val DISPLAY_NAME = "El Yazisi Okuyucu"
        const val GEMINI = "generativelanguage.googleapis.com"
        private const val CRM = "https://cloudresourcemanager.googleapis.com/v3"
        private const val SERVICE_USAGE = "https://serviceusage.googleapis.com/v1"
        private const val API_KEYS = "https://apikeys.googleapis.com/v2"
    }

    suspend fun provision(accessToken: String, onStep: (ProvisionStep) -> Unit): String {
        try {
            return run(accessToken, onStep)
        } catch (e: IOException) {
            throw ProvisionException(ProvisionException.Kind.NETWORK, e.message ?: "network error")
        }
    }

    private suspend fun run(token: String, onStep: (ProvisionStep) -> Unit): String {
        onStep(ProvisionStep.SEARCHING)
        val q = URLEncoder.encode("displayName:\"$DISPLAY_NAME\"", "UTF-8")
        val found = call(token, "GET", "$CRM/projects:search?query=$q")["projects"]?.jsonArray
            ?.map { it.jsonObject }?.firstOrNull { it["state"]?.jsonPrimitive?.contentOrNull == "ACTIVE" }
        val projectId = if (found != null) found.str("projectId") else {
            onStep(ProvisionStep.CREATING_PROJECT)
            val id = "elyazisi-" + Random.nextBytes(4).joinToString("") { "%02x".format(it) }
            val body = """{"projectId":"$id","displayName":"$DISPLAY_NAME"}"""
            awaitOp(token, call(token, "POST", "$CRM/projects", body), CRM)
            id
        }

        onStep(ProvisionStep.ENABLING_API)
        awaitOp(token, call(token, "POST", "$SERVICE_USAGE/projects/$projectId/services/$GEMINI:enable", "{}"), SERVICE_USAGE)

        onStep(ProvisionStep.CREATING_KEY)
        val keysUrl = "$API_KEYS/projects/$projectId/locations/global/keys"
        val existing = call(token, "GET", keysUrl)["keys"]?.jsonArray
            ?.map { it.jsonObject }?.firstOrNull { it["displayName"]?.jsonPrimitive?.contentOrNull == DISPLAY_NAME }
        val key = if (existing != null) {
            call(token, "GET", "$API_KEYS/${existing.str("name")}/keyString").str("keyString")
        } else {
            val body = """{"displayName":"$DISPLAY_NAME","restrictions":{"apiTargets":[{"service":"$GEMINI"}]}}"""
            awaitOp(token, call(token, "POST", keysUrl, body), API_KEYS).str("keyString")
        }

        onStep(ProvisionStep.TESTING)
        repeat(10) { i ->
            if (ping(key)) return key
            if (i < 9) sleep(3000)
        }
        throw fail("Anahtar olustu ama test basarisiz")
    }

    /** Polls the operation (2 s x up to 60) and returns its `response`. */
    private suspend fun awaitOp(token: String, first: JsonObject, base: String): JsonObject {
        var op = first
        var polls = 0
        while (op["done"]?.jsonPrimitive?.contentOrNull != "true") {
            if (polls++ == 60) throw fail("Islem zaman asimina ugradi")
            sleep(2000)
            op = call(token, "GET", "$base/${op.str("name")}")
        }
        op["error"]?.let { throw fail("Islem basarisiz: $it") }
        return op["response"] as? JsonObject ?: JsonObject(emptyMap())
    }

    private suspend fun call(token: String, method: String, url: String, body: String? = null): JsonObject {
        val headers = buildMap {
            put("Authorization", "Bearer $token")
            if (body != null) put("Content-Type", "application/json")
        }
        val r = http.send(method, url, headers, body)
        if (r.code >= 400) {
            if ((r.code == 400 || r.code == 403) && r.body.contains("terms", ignoreCase = true))
                throw ProvisionException(ProvisionException.Kind.TERMS_REQUIRED, "Google hizmet sartlari kabul edilmeli")
            throw fail("HTTP ${r.code}: ${r.body.take(300)}")
        }
        return Json.parseToJsonElement(r.body.ifBlank { "{}" }).jsonObject
    }

    private fun JsonObject.str(k: String) = this[k]?.jsonPrimitive?.contentOrNull ?: throw fail("Yanitta '$k' yok")
    private fun fail(m: String) = ProvisionException(ProvisionException.Kind.FAILED, m)
}
