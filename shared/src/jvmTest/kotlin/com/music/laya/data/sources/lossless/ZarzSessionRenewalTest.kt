package com.music.laya.data.sources.lossless

import com.music.laya.platform.HttpRequest
import com.music.laya.platform.HttpResponse
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** Exercises the actual renewal state machine without a broker account or captcha. */
class ZarzSessionRenewalTest {
    private suspend fun fixture(
        expires: Instant,
        responseCode: Int = 200,
        body: suspend (ZarzSession, MutableList<HttpRequest>, MutableMap<String, String?>, Instant) -> Unit,
    ) {
        val beforeRead = LosslessStore.read
        val beforeWrite = LosslessStore.write
        val renewed = Clock.System.now() + 24.hours
        val store = mutableMapOf<String, String?>(
            "zarz_session_renewal-test" to
                """{"install_id":"fixture","session_id":"session","session_secret":"secret","expires_at":"$expires"}""",
        )
        val requests = mutableListOf<HttpRequest>()
        try {
            LosslessStore.read = { store[it] }
            LosslessStore.write = { key, value -> store[key] = value }
            val session = ZarzSession("renewal-test@1", { "test" }) { request ->
                requests += request
                HttpResponse(responseCode, emptyMap(),
                    """{"expires_at":"$renewed"}""".encodeToByteArray(), request.url)
            }
            body(session, requests, store, renewed)
        } finally {
            LosslessStore.read = beforeRead
            LosslessStore.write = beforeWrite
        }
    }

    @Test fun openingAppExtendsAValidSessionBeforeItsLastHour() = runBlocking {
        fixture(Clock.System.now() + 6.hours) { session, requests, store, renewed ->
            session.renewEarly()
            val request = requests.single()
            assertEquals("POST", request.method)
            assertEquals("${ZarzSession.BASE}/session/refresh", request.url)
            assertEquals("session", request.headers["X-Zarz-Session"])
            assertTrue(request.headers["X-Zarz-Signature"].orEmpty().isNotBlank())
            assertEquals("""{"install_id":"fixture"}""", request.body?.decodeToString())
            assertEquals(renewed.toEpochMilliseconds(), session.expiresAtMs.value)
            assertTrue(store.getValue("zarz_session_renewal-test")!!.contains(renewed.toString()))
            assertTrue(session.verified.value)
        }
    }

    @Test fun idleExpiryCheckRenewsDuringTheLastHourAndAvoidsRepeatingIt() = runBlocking {
        fixture(Clock.System.now() + 30.minutes) { session, requests, _, renewed ->
            session.renewOrCheck()
            session.renewOrCheck()
            assertEquals(1, requests.size)
            assertEquals(renewed.toEpochMilliseconds(), session.expiresAtMs.value)
            assertFalse(session.expired.value)
        }
    }

    @Test fun routineExpiryCheckWaitsUntilRenewalIsDue() = runBlocking {
        val expiry = Clock.System.now() + 6.hours
        fixture(expiry) { session, requests, _, _ ->
            session.renewOrCheck()
            assertTrue(requests.isEmpty())
            assertEquals(expiry.toEpochMilliseconds(), session.expiresAtMs.value)
            assertTrue(session.verified.value)
        }
    }

    @Test fun failedRefreshPreservesTheStillUsableSession() = runBlocking {
        val expiry = Clock.System.now() + 30.minutes
        fixture(expiry, responseCode = 503) { session, requests, _, _ ->
            session.renewOrCheck()
            assertEquals(1, requests.size)
            assertEquals(expiry.toEpochMilliseconds(), session.expiresAtMs.value)
            assertTrue(session.verified.value)
            assertFalse(session.expired.value)
        }
    }
}
