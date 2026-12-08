package app.elyazisi.key

import app.elyazisi.key.ProvisionException.Kind
import app.elyazisi.key.ProvisionStep.*
import app.elyazisi.net.FakeHttp
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class KeyProvisionerTest {
    private val crm = "https://cloudresourcemanager.googleapis.com/v3"
    private val su = "https://serviceusage.googleapis.com/v1"
    private val ak = "https://apikeys.googleapis.com/v2"
    private val keys = "$ak/projects/elyazisi-abcd1234/locations/global/keys"
    private val sleeps = mutableListOf<Long>()

    private fun prov(http: FakeHttp, ping: suspend (String) -> Boolean = { true }) =
        KeyProvisioner(http, ping) { sleeps += it }

    private suspend fun failure(p: KeyProvisioner): ProvisionException =
        try { p.provision("tok") {}; fail("expected ProvisionException"); error("unreachable") }
        catch (e: ProvisionException) { e }

    @Test fun createsProjectEnablesApiAndCreatesKey() = runTest {
        val http = FakeHttp()
            .on("GET", "$crm/projects:search", body = "{}")
            .on("POST", "$crm/projects", body = """{"name":"operations/p1","done":false}""")
            .on("GET", "$crm/operations/p1", body = """{"name":"operations/p1","done":true}""")
            .on("POST", "$su/projects/elyazisi-", body = """{"name":"operations/s1","done":false}""")
            .on("GET", "$su/operations/s1", body = """{"done":true}""")
            .on("GET", "$ak/projects/elyazisi-", body = "{}")
            .on("POST", "$ak/projects/elyazisi-", body = """{"name":"operations/k1","done":false}""")
            .on("GET", "$ak/operations/k1", body = """{"done":true,"response":{"keyString":"AIzaTEST"}}""")
        val steps = mutableListOf<ProvisionStep>()
        assertEquals("AIzaTEST", prov(http).provision("tok") { steps += it })
        assertEquals(listOf(SEARCHING, CREATING_PROJECT, ENABLING_API, CREATING_KEY, TESTING), steps)
        assertEquals(
            listOf("GET projects:search", "POST v3/projects", "GET operations/p1", "POST :enable",
                "GET operations/s1", "GET keys", "POST keys", "GET operations/k1"),
            http.calls.map { c ->
                val u = c.url
                c.method + " " + when {
                    "projects:search" in u -> "projects:search"
                    u == "$crm/projects" -> "v3/projects"
                    u.endsWith(":enable") -> ":enable"
                    u.endsWith("/keys") -> "keys"
                    else -> u.substringAfter("/v").substringAfter("/")
                }
            },
        )
        assertEquals("Bearer tok", http.calls[0].headers["Authorization"])
        assertTrue(http.calls[1].body!!.contains("El Yazisi Okuyucu"))
        assertTrue(http.calls.last { it.method == "POST" }.body!!.contains("generativelanguage.googleapis.com"))
    }

    @Test fun reusesExistingProjectAndKey() = runTest {
        val http = FakeHttp()
            .on("GET", "$crm/projects:search", body = """{"projects":[{"projectId":"elyazisi-abcd1234","state":"ACTIVE"}]}""")
            .on("POST", "$su/projects/elyazisi-abcd1234/services/generativelanguage.googleapis.com:enable", body = """{"done":true}""")
            .on("GET", keys, body = """{"keys":[{"name":"projects/1/locations/global/keys/k","displayName":"El Yazisi Okuyucu"}]}""")
            .on("GET", "$ak/projects/1/locations/global/keys/k/keyString", body = """{"keyString":"AIzaOLD"}""")
        assertEquals("AIzaOLD", prov(http).provision("tok") {})
        assertTrue(http.calls.none { it.method == "POST" && it.url == "$crm/projects" })
    }

    @Test fun termsErrorMapsToTermsRequired() = runTest {
        val http = FakeHttp()
            .on("GET", "$crm/projects:search")
            .on("POST", "$crm/projects", 403, """{"error":{"message":"Callers must accept Terms of Service"}}""")
        assertEquals(Kind.TERMS_REQUIRED, failure(prov(http)).kind)
    }

    @Test fun operationErrorFails() = runTest {
        val http = FakeHttp()
            .on("GET", "$crm/projects:search")
            .on("POST", "$crm/projects", body = """{"done":true,"error":{"code":9,"message":"boom"}}""")
        assertEquals(Kind.FAILED, failure(prov(http)).kind)
    }

    @Test fun httpErrorFailsWithCodeAndTruncatedBody() = runTest {
        val http = FakeHttp().on("GET", "$crm/projects:search", 500, "x".repeat(400))
        val e = failure(prov(http))
        assertEquals(Kind.FAILED, e.kind)
        assertEquals("HTTP 500: " + "x".repeat(300), e.message)
    }

    @Test fun ioExceptionMapsToNetwork() = runTest {
        val http = FakeHttp().fail("GET", "$crm/projects:search")
        assertEquals(Kind.NETWORK, failure(prov(http)).kind)
    }

    @Test fun pingRetriesThenSucceeds() = runTest {
        val http = FakeHttp()
            .on("GET", "$crm/projects:search", body = """{"projects":[{"projectId":"elyazisi-abcd1234","state":"ACTIVE"}]}""")
            .on("POST", "$su/", body = """{"done":true}""")
            .on("GET", keys, body = """{"keys":[{"name":"projects/1/locations/global/keys/k","displayName":"El Yazisi Okuyucu"}]}""")
            .on("GET", "$ak/projects/1/", body = """{"keyString":"AIzaOLD"}""")
        var n = 0
        assertEquals("AIzaOLD", prov(http) { ++n > 2 }.provision("tok") {})
        assertEquals(listOf(3000L, 3000L), sleeps)
    }
}
