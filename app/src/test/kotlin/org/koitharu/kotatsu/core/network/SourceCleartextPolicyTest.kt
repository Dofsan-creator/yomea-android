package org.koitharu.kotatsu.core.network

import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SourceCleartextPolicyTest {
	private val origin = SourceRequestOrigin("TEST_SOURCE", "example.org")
	private fun request(url: String) = Request.Builder().url(url).build()

	@Test fun httpsIsUnaffected() {
		assertEquals(CleartextDecision.SECURE, evaluateCleartextRequest(request("https://other.org/"), null, null))
	}

	@Test fun httpRequiresExplicitConsent() {
		assertEquals(CleartextDecision.CONSENT_REQUIRED, evaluateCleartextRequest(request("http://example.org/"), origin, null))
		assertEquals(CleartextDecision.ALLOWED, evaluateCleartextRequest(request("http://example.org/"), origin, "example.org"))
	}

	@Test fun otherHostsAndSubdomainsAreBlocked() {
		for (host in listOf("other.org", "cdn.example.org", "example.org.evil.test")) {
			assertEquals(CleartextDecision.BLOCKED, evaluateCleartextRequest(request("http://$host/"), origin, "example.org"))
		}
	}

	@Test fun previousConsentDoesNotApplyToChangedDomain() {
		val nextOrigin = SourceRequestOrigin("TEST_SOURCE", "example.net")
		assertEquals(CleartextDecision.CONSENT_REQUIRED, evaluateCleartextRequest(request("http://example.net/"), nextOrigin, "example.org"))
	}

	@Test fun untaggedAndUnexpectedPortAreBlocked() {
		assertEquals(CleartextDecision.BLOCKED, evaluateCleartextRequest(request("http://example.org/"), null, "example.org"))
		assertEquals(CleartextDecision.BLOCKED, evaluateCleartextRequest(request("http://example.org:8080/"), origin, "example.org"))
	}

	@Test fun credentialQueriesAndPostRequestsAreBlocked() {
		assertEquals(CleartextDecision.BLOCKED, evaluateCleartextRequest(request("http://example.org/?token=secret"), origin, "example.org"))
		val post = request("http://example.org/").newBuilder().post("secret".toRequestBody()).build()
		assertEquals(CleartextDecision.BLOCKED, evaluateCleartextRequest(post, origin, "example.org"))
	}

	@Test fun credentialsAndCustomHeadersAreRemoved() {
		val initial = request("http://example.org/").newBuilder()
			.header("Authorization", "Bearer secret")
			.header("Cookie", "session=secret")
			.header("Referer", "https://example.org/private")
			.header("X-Api-Key", "secret")
			.header("Accept", "image/*")
			.build()
		val anonymous = anonymousCleartextRequest(initial)
		for (header in listOf("Authorization", "Cookie", "Referer", "X-Api-Key")) assertNull(anonymous.header(header))
		assertEquals("image/*", anonymous.header("Accept"))
		assertEquals("no-cache, no-store", anonymous.header("Cache-Control"))
	}

	@Test fun authenticatedProxyIsBlocked() {
		val initial = request("http://example.org/").newBuilder().header("Proxy-Authorization", "Basic secret").build()
		assertEquals(CleartextDecision.BLOCKED, evaluateCleartextRequest(initial, origin, "example.org"))
	}
}
