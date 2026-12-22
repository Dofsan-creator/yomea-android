package org.koitharu.kotatsu.core.network

import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.koitharu.kotatsu.core.network.SlowSiteRetryInterceptor.Companion.retryDelayAfterError
import org.koitharu.kotatsu.core.network.SlowSiteRetryInterceptor.Companion.retryDelayAfterResponse
import java.io.IOException
import java.net.SocketTimeoutException

class SlowSiteRetryInterceptorTest {

	private val get = Request.Builder().url("https://example.org/manga").build()
	private val post = Request.Builder().url("https://example.org/ajax").post("a=1".toRequestBody()).build()

	@Test
	fun overloadedSiteIsTriedAgainLaterEachTime() {
		assertEquals(1_000L, retryDelayAfterResponse(get, response(get, 504), 0))
		assertEquals(3_000L, retryDelayAfterResponse(get, response(get, 502), 1))
		assertNull(retryDelayAfterResponse(get, response(get, 503), 2))
	}

	@Test
	fun onlyReadsAndServerErrorsAreTriedAgain() {
		assertNull(retryDelayAfterResponse(post, response(post, 504), 0))
		assertNull(retryDelayAfterResponse(get, response(get, 500), 0))
		assertNull(retryDelayAfterResponse(get, response(get, 404), 0))
		assertNull(retryDelayAfterResponse(get, response(get, 200), 0))
	}

	@Test
	fun cloudflareCheckIsLeftToItsOwnHandling() {
		assertNull(retryDelayAfterResponse(get, response(get, 503, "Server" to "cloudflare"), 0))
		assertNull(retryDelayAfterResponse(get, response(get, 503, "cf-mitigated" to "challenge"), 0))
		// A gateway error behind Cloudflare is the site's, and worth a second try
		assertEquals(1_000L, retryDelayAfterResponse(get, response(get, 502, "Server" to "cloudflare"), 0))
	}

	@Test
	fun retryAfterIsHonouredWhenShort() {
		assertEquals(5_000L, retryDelayAfterResponse(get, response(get, 503, "Retry-After" to "5"), 0))
		assertNull(retryDelayAfterResponse(get, response(get, 503, "Retry-After" to "120"), 0))
	}

	@Test
	fun timeoutIsTriedAgainOnce() {
		assertEquals(2_000L, retryDelayAfterError(get, SocketTimeoutException(), 0))
		assertNull(retryDelayAfterError(get, SocketTimeoutException(), 1))
		assertNull(retryDelayAfterError(post, SocketTimeoutException(), 0))
		assertNull(retryDelayAfterError(get, IOException(), 0))
	}

	private fun response(request: Request, code: Int, vararg headers: Pair<String, String>): Response =
		Response.Builder()
			.request(request)
			.protocol(Protocol.HTTP_1_1)
			.code(code)
			.message("")
			.apply { headers.forEach { (name, value) -> header(name, value) } }
			.body("".toResponseBody())
			.build()
}
