package app.elyazisi.net

import java.io.IOException

/** Canned responses matched by method + URL prefix, consumed in order; every call is recorded. */
class FakeHttp : Http {
    data class Call(val method: String, val url: String, val headers: Map<String, String>, val body: String?)
    private class Rule(val method: String, val prefix: String, val result: Any)

    val calls = mutableListOf<Call>()
    private val rules = mutableListOf<Rule>()

    fun on(method: String, urlPrefix: String, code: Int = 200, body: String = "{}") = apply {
        rules += Rule(method, urlPrefix, HttpResponse(code, body))
    }

    fun fail(method: String, urlPrefix: String, e: IOException = IOException("offline")) = apply {
        rules += Rule(method, urlPrefix, e)
    }

    override suspend fun send(method: String, url: String, headers: Map<String, String>, body: String?): HttpResponse {
        calls += Call(method, url, headers, body)
        val rule = rules.firstOrNull { it.method == method && url.startsWith(it.prefix) }
            ?: error("FakeHttp: no canned response for $method $url")
        rules.remove(rule)
        when (val r = rule.result) {
            is IOException -> throw r
            else -> return r as HttpResponse
        }
    }
}
