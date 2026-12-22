package org.koitharu.kotatsu.core.network

import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.cert.CertPathValidatorException
import java.security.cert.CertificateException
import java.security.cert.CertificateExpiredException
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.time.Instant
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLPeerUnverifiedException

class SourceExpiredTlsPolicyTest {
	private val host = SushiScanExpiredCertificate.HOST
	private val source = SushiScanExpiredCertificate.SOURCE
	private val now = Instant.parse("2026-12-19T07:12:30Z").toEpochMilli()
	private val origin = SourceRequestOrigin(source, host)

	private fun request(url: String = "https://$host/catalogue?page=1", sourceOrigin: SourceRequestOrigin? = origin) =
		Request.Builder().url(url).tag(SourceRequestOrigin::class.java, sourceOrigin).build()

	private fun handshake(cause: Throwable) = SSLHandshakeException("validation failed").apply { initCause(cause) }

	private fun loadCertificates(name: String): Array<X509Certificate> =
		checkNotNull(javaClass.getResourceAsStream("/tls/$name")).use { stream ->
			CertificateFactory.getInstance("X.509").generateCertificates(stream)
				.map { it as X509Certificate }.toTypedArray()
		}

	private fun chain() = loadCertificates("sushiscan-expired-chain.pem")
	private fun roots() = loadCertificates("isrg-root-x1.pem")

	@Test fun publicCatalogueAndSearchAreEligible() {
		assertTrue(isScopedExpiredTlsRequest(request()))
		assertTrue(isScopedExpiredTlsRequest(request("https://$host/page/1/?s=One+Piece")))
		assertTrue(isScopedExpiredTlsRequest(request("https://$host/manga/example/").newBuilder().head().build()))
	}

	@Test fun otherSourcesDomainsPortsAndHttpAreNeverEligible() {
		assertFalse(isScopedExpiredTlsRequest(request(sourceOrigin = null)))
		assertFalse(isScopedExpiredTlsRequest(request(sourceOrigin = SourceRequestOrigin("SUSHISCAN", host))))
		assertFalse(isScopedExpiredTlsRequest(request("https://sushiscan.net/catalogue")))
		assertFalse(isScopedExpiredTlsRequest(request("https://www.$host/catalogue")))
		assertFalse(isScopedExpiredTlsRequest(request("https://$host.evil.example/catalogue")))
		assertFalse(isScopedExpiredTlsRequest(request("https://$host:8443/catalogue")))
		assertFalse(isScopedExpiredTlsRequest(request("http://$host/catalogue")))
		assertFalse(isScopedExpiredTlsRequest(request("https://$host/catalogue", SourceRequestOrigin(source, "other.example"))))
	}

	@Test fun credentialsWritesAndUnknownQueryKeysAreRejected() {
		assertFalse(isScopedExpiredTlsRequest(request().newBuilder().header("Authorization", "test").build()))
		assertFalse(isScopedExpiredTlsRequest(request().newBuilder().header("Proxy-Authorization", "test").build()))
		assertFalse(isScopedExpiredTlsRequest(request().newBuilder().post("test".toRequestBody()).build()))
		assertFalse(isScopedExpiredTlsRequest(request("https://user:pass@$host/catalogue")))
		assertFalse(isScopedExpiredTlsRequest(request("https://$host/wp-login.php")))
		assertFalse(isScopedExpiredTlsRequest(request("https://$host/catalogue?token=example")))
		assertFalse(isScopedExpiredTlsRequest(request("https://$host/catalogue?unknown=example")))
	}

	@Test fun anonymousRequestDropsCookiesAndCustomHeaders() {
		val outgoing = anonymousCleartextRequest(
			request().newBuilder()
				.header("Cookie", "session=example")
				.header("Authorization", "test")
				.header("X-Private", "test")
				.header("User-Agent", "test-agent")
				.build(),
		)
		assertNull(outgoing.header("Cookie"))
		assertNull(outgoing.header("Authorization"))
		assertNull(outgoing.header("X-Private"))
		assertEquals("test-agent", outgoing.header("User-Agent"))
		assertEquals("no-cache, no-store", outgoing.header("Cache-Control"))
	}

	@Test fun onlyTypedExpiryQualifies() {
		assertTrue(isExpiredTlsFailure(handshake(CertificateExpiredException("expired"))))
		assertTrue(isExpiredTlsFailure(handshake(CertPathValidatorException(
			"expired", null, null, -1, CertPathValidatorException.BasicReason.EXPIRED,
		))))
		assertFalse(isExpiredTlsFailure(SSLHandshakeException("expired")))
		assertFalse(isExpiredTlsFailure(CertificateExpiredException("not a TLS handshake")))
		assertFalse(isExpiredTlsFailure(handshake(SSLPeerUnverifiedException("wrong host"))))
	}

	@Test fun revokedOrOtherKnownValidationErrorCannotBeMaskedByExpiry() {
		for (reason in listOf(
			CertPathValidatorException.BasicReason.REVOKED,
			CertPathValidatorException.BasicReason.INVALID_SIGNATURE,
			CertPathValidatorException.BasicReason.NOT_YET_VALID,
			CertPathValidatorException.BasicReason.ALGORITHM_CONSTRAINED,
		)) {
			assertFalse(isExpiredTlsFailure(handshake(CertPathValidatorException(
				"other failure", CertificateExpiredException(), null, -1, reason,
			))))
		}
	}

	@Test fun grantExpiresAndCanBeRevoked() {
		var monotonic = 100L
		val grant = TemporaryExpiredTlsGrant { monotonic }
		assertFalse(grant.isActive())
		grant.approve()
		assertTrue(grant.isActive())
		monotonic += TimeUnit.DAYS.toNanos(7)
		assertFalse(grant.isActive())
		grant.approve()
		assertTrue(grant.isActive())
		grant.revoke()
		assertFalse(grant.isActive())
	}

	@Test fun grantTellsTheTimeLeft() {
		var monotonic = 0L
		val grant = TemporaryExpiredTlsGrant { monotonic }
		assertEquals(0L, grant.remainingMillis())
		grant.approve()
		monotonic += TimeUnit.DAYS.toNanos(3)
		assertEquals(TimeUnit.DAYS.toMillis(4), grant.remainingMillis())
		monotonic += TimeUnit.DAYS.toNanos(4)
		assertEquals(0L, grant.remainingMillis())
		assertFalse(grant.isActive())
	}

	@Test fun grantOutlivesTheApplicationUntilRevoked() {
		var now = TimeUnit.DAYS.toNanos(100)
		val store = object : ExpiredTlsGrantStore {
			override var approvedAt: Long? = null
		}
		TemporaryExpiredTlsGrant { now }.apply { attach(store) }.approve()
		now += TimeUnit.DAYS.toNanos(2)
		val reopened = TemporaryExpiredTlsGrant { now }.apply { attach(store) }
		assertTrue(reopened.isActive())
		reopened.revoke()
		assertNull(store.approvedAt)
		assertFalse(TemporaryExpiredTlsGrant { now }.apply { attach(store) }.isActive())
	}

	@Test fun capturedCertificateBuildsOnlyWithinTheDefinedWindow() {
		SushiScanExpiredCertificate.verify(chain(), roots(), now)
		assertTrue(runCatching {
			SushiScanExpiredCertificate.verify(chain(), roots(), Instant.parse("2026-11-01T00:00:00Z").toEpochMilli())
		}.exceptionOrNull() is CertificateException)
		assertTrue(runCatching {
			SushiScanExpiredCertificate.verify(chain(), roots(), Instant.parse("2027-02-01T00:00:00Z").toEpochMilli())
		}.exceptionOrNull() is CertificateException)
	}

	@Test fun changedLeafOrMissingTrustNeverQualifies() {
		val changed = chain().also { it[0] = it[1] }
		assertTrue(runCatching {
			SushiScanExpiredCertificate.verify(changed, roots(), now)
		}.exceptionOrNull() is CertificateException)
		assertTrue(runCatching {
			SushiScanExpiredCertificate.verify(chain(), emptyArray<X509Certificate>(), now)
		}.exceptionOrNull() is CertificateException)
		// An actual but unrelated anchor must not be sufficient either.
		assertTrue(runCatching {
			SushiScanExpiredCertificate.verify(chain().copyOfRange(0, 2), arrayOf(chain()[0]), now)
		}.exceptionOrNull() is CertificateException)
	}

	@Test fun peerProbeRefusesEvenThePinnedLeafUntilExplicitApproval() {
		val probe = SourceExpiredTlsInterceptor.ScopedPeerManager(
			approved = false, roots = roots(), permissionActive = { true }, nowMillis = { now },
		)
		assertTrue(runCatching { probe.checkServerTrusted(chain(), "RSA") }.exceptionOrNull() is CertificateException)
		assertTrue(probe.confirmationRequired)

		val wrongPeer = SourceExpiredTlsInterceptor.ScopedPeerManager(
			approved = false, roots = roots(), permissionActive = { false }, nowMillis = { now },
		)
		assertTrue(runCatching {
			wrongPeer.checkServerTrusted(chain().also { it[0] = it[1] }, "RSA")
		}.exceptionOrNull() is CertificateException)
		assertFalse(wrongPeer.confirmationRequired)
	}

	@Test fun approvedPinnedPeerSucceedsAndRevocationStopsIt() {
		var active = true
		val manager = SourceExpiredTlsInterceptor.ScopedPeerManager(
			approved = true, roots = roots(), permissionActive = { active }, nowMillis = { now },
		)
		manager.checkServerTrusted(chain(), "RSA")
		assertFalse(manager.confirmationRequired)
		active = false
		assertTrue(runCatching { manager.checkServerTrusted(chain(), "RSA") }.exceptionOrNull() is CertificateException)
		assertFalse(manager.confirmationRequired)
	}

	@Test
	fun onlyTlsFailuresRevokeTheConsent() {
		assertTrue(isTlsFailure(SSLHandshakeException("expired")))
		assertTrue(isTlsFailure(java.io.IOException("wrapped", CertificateExpiredException())))
		assertFalse(isTlsFailure(java.net.SocketTimeoutException("timeout")))
		assertFalse(isTlsFailure(java.io.IOException("HTTP 504")))
		assertFalse(isTlsFailure(java.net.ConnectException("refused")))
	}
}
