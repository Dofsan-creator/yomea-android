package org.koitharu.kotatsu.core.network

import android.os.Build
import okhttp3.Authenticator
import okhttp3.ConnectionPool
import okhttp3.CookieJar
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import org.koitharu.kotatsu.core.exceptions.SourceExpiredTlsConsentException
import org.koitharu.kotatsu.core.exceptions.SourceExpiredTlsRejectedException
import java.io.IOException
import java.net.Proxy
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

/**
 * Added only to the manga client, after the parser source/host tag and HTTP policy.
 * Every request first uses the unmodified strict client. Only the known expired
 * certificate of SUSHISCANFR may reach the isolated anonymous path.
 */
internal class SourceExpiredTlsInterceptor(private val baseClient: OkHttpClient) : Interceptor {

	override fun intercept(chain: Interceptor.Chain): Response {
		val request = chain.request()
		if (Build.VERSION.SDK_INT < 24 || !isScopedExpiredTlsRequest(request)) return chain.proceed(request)
		try {
			return chain.proceed(request).also { response ->
				if (response.networkResponse != null &&
					response.request.url.host == SushiScanExpiredCertificate.HOST
				) ExpiredTlsAccess.grant.revoke()
			}
		} catch (error: IOException) {
			if (chain.call().isCanceled() || !isExpiredTlsFailure(error)) throw error
			// Do not silently go around the user's chosen proxy.
			if (!isDirect(request)) throw error
			return retryScoped(chain, request, error)
		}
	}

	private fun isDirect(request: Request): Boolean = runCatching {
		val proxies = baseClient.proxy?.let { listOf(it) } ?: baseClient.proxySelector.select(request.url.toUri())
		proxies.isNotEmpty() && proxies.all { it.type() == Proxy.Type.DIRECT }
	}.getOrDefault(false)

	private fun retryScoped(chain: Interceptor.Chain, original: Request, strictFailure: IOException): Response {
		val approved = ExpiredTlsAccess.grant.isActive()
		var request = original
		try {
			repeat(6) {
				if (chain.call().isCanceled() || !isScopedExpiredTlsRequest(request) || !isDirect(request)) {
					throw IOException("Request is no longer eligible for the scoped TLS path")
				}
				val manager = ScopedPeerManager(approved)
				val client = isolatedClient(manager, approved) { chain.call().isCanceled() }
				val anonymous = anonymousCleartextRequest(request).newBuilder()
					.header("Referer", "https://${SushiScanExpiredCertificate.HOST}/")
					.tag(ExpiredTlsAnonymous::class.java, ExpiredTlsAnonymous)
					.build()
				val response = try {
					client.newCall(anonymous).execute()
				} catch (failure: IOException) {
					// The trust callback sets this ONLY after checking the actual pinned peer.
					// In this probe case it throws, so the HTTP request cannot be transmitted.
					if (!approved && manager.confirmationRequired && !chain.call().isCanceled()) {
						throw SourceExpiredTlsConsentException(
							SushiScanExpiredCertificate.SOURCE,
							SushiScanExpiredCertificate.HOST,
							SushiScanExpiredCertificate.FINGERPRINT,
							strictFailure,
						)
					}
					throw failure
				}
				if (chain.call().isCanceled() || !ExpiredTlsAccess.grant.isActive()) {
					response.close()
					throw IOException("Temporary TLS permission is no longer active")
				}
				val target = if (response.code in REDIRECTS) {
					response.header("Location")?.let(response.request.url::resolve)
				} else null
				if (target == null) {
					return response.newBuilder()
						.removeHeader("Set-Cookie")
						.removeHeader("Set-Cookie2")
						.header("Cache-Control", "no-store")
						.build()
				}
				// Redirects are never automatically followed by the exception client. Only
				// a new eligible request on the same exact host may be tried.
				response.close()
				request = request.newBuilder().url(target).build()
			}
			throw IOException("Too many scoped TLS redirects")
		} catch (error: SourceExpiredTlsConsentException) {
			throw error
		} catch (error: IOException) {
			// A slow or failing site (time-out, 5xx, dropped connection) says nothing about its
			// certificate: keep the user's consent and report the network error as it is.
			if (!isTlsFailure(error)) throw error
			if (approved) ExpiredTlsAccess.grant.revoke()
			throw SourceExpiredTlsRejectedException(error)
		} catch (error: GeneralSecurityException) {
			if (approved) ExpiredTlsAccess.grant.revoke()
			throw SourceExpiredTlsRejectedException(error)
		}
	}

	private fun isolatedClient(
		manager: ScopedPeerManager,
		approved: Boolean,
		isParentCancelled: () -> Boolean,
	): OkHttpClient {
		val tls = SSLContext.getInstance("TLS")
		tls.init(null, arrayOf(manager), null)
		return OkHttpClient.Builder()
			.sslSocketFactory(tls.socketFactory, manager)
			// The ordinary OkHttp hostname verifier is deliberately NOT overridden.
			.dns(baseClient.dns)
			.proxy(baseClient.proxy)
			.proxySelector(baseClient.proxySelector)
			.proxyAuthenticator(Authenticator.NONE)
			.authenticator(Authenticator.NONE)
			.cookieJar(CookieJar.NO_COOKIES)
			.cache(null)
			.followRedirects(false)
			.followSslRedirects(false)
			.retryOnConnectionFailure(false)
			.protocols(listOf(Protocol.HTTP_1_1))
			.connectionPool(ConnectionPool(0, 1, TimeUnit.SECONDS))
			.connectTimeout(15, TimeUnit.SECONDS)
			.readTimeout(30, TimeUnit.SECONDS)
			.callTimeout(45, TimeUnit.SECONDS)
			.addNetworkInterceptor { network ->
				// Runs after the TLS handshake, but before the HTTP request is sent.
				val request = network.request()
				if (!approved || isParentCancelled() || !isScopedExpiredTlsRequest(request) ||
					request.header("Cookie") != null || !isDirect(request) || !ExpiredTlsAccess.grant.isActive()
				) {
					throw IOException("No active permission for this anonymous request")
				}
				network.proceed(request)
			}
			.build()
	}

	internal class ScopedPeerManager(
		private val approved: Boolean,
		private val roots: Array<X509Certificate> = platformRoots(),
		private val permissionActive: () -> Boolean = ExpiredTlsAccess.grant::isActive,
		private val nowMillis: () -> Long = System::currentTimeMillis,
	) : X509TrustManager {

		@Volatile
		var confirmationRequired = false
			private set

		override fun getAcceptedIssuers(): Array<X509Certificate> = roots.clone()

		override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {
			throw CertificateException("Client certificates are not accepted by the scoped TLS client")
		}

		override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
			SushiScanExpiredCertificate.verify(chain, roots, nowMillis())
			if (!approved || !permissionActive()) {
				if (!approved) confirmationRequired = true
				throw CertificateException("Explicit permission is required; no application data sent")
			}
		}
	}

	private companion object {
		val REDIRECTS = setOf(301, 302, 303, 307, 308)

		fun platformRoots(): Array<X509Certificate> =
			TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).run {
				init(null as KeyStore?)
				trustManagers.filterIsInstance<X509TrustManager>().singleOrNull()?.acceptedIssuers
					?: throw CertificateException("Platform trust manager unavailable")
			}
	}
}

/** True when [error] comes from the TLS handshake or certificate check, not from the site or the network. */
internal fun isTlsFailure(error: Throwable): Boolean = generateSequence(error) { it.cause }
	.take(8)
	.any { it is javax.net.ssl.SSLException || it is java.security.cert.CertificateException }
