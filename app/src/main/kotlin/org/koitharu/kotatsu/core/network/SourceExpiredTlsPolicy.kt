package org.koitharu.kotatsu.core.network

import android.os.SystemClock
import androidx.annotation.RequiresApi
import okhttp3.Request
import java.security.cert.CertPathValidatorException
import java.security.cert.CertificateExpiredException
import java.security.cert.CertificateNotYetValidException
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLPeerUnverifiedException

internal object ExpiredTlsAnonymous

/** No wildcard, no global trust override, no credentials, no unknown query parameters. */
internal fun isScopedExpiredTlsRequest(request: Request): Boolean {
	val origin = request.tag(SourceRequestOrigin::class.java) ?: return false
	if (origin.sourceName != SushiScanExpiredCertificate.SOURCE ||
		origin.host != SushiScanExpiredCertificate.HOST ||
		!request.url.isHttps || request.url.host != SushiScanExpiredCertificate.HOST ||
		request.url.port != 443 || request.url.username.isNotEmpty() ||
		request.url.password.isNotEmpty() || request.body != null ||
		request.method !in setOf("GET", "HEAD") ||
		request.header("Authorization") != null || request.header("Proxy-Authorization") != null
	) return false
	if (request.url.pathSegments.any {
			it.lowercase(Locale.ROOT) in NON_PUBLIC_PATHS
		}) return false
	return request.url.queryParameterNames.all { it.lowercase(Locale.ROOT) in PUBLIC_QUERY_KEYS }
}

private val PUBLIC_QUERY_KEYS = setOf("s", "page", "order", "genre[]", "status", "type", "v", "ver", "width", "height")
private val NON_PUBLIC_PATHS = setOf(
	"login", "logout", "signin", "sign-in", "auth", "oauth", "register", "account", "profile",
	"admin", "wp-admin", "wp-login.php", "wp-json", "checkout", "payment", "reset-password",
)

/** Only a typed expiration error qualifies; unrelated validation failures never do. */
@RequiresApi(24)
internal fun isExpiredTlsFailure(error: Throwable): Boolean {
	val causes = generateSequence(error) { it.cause?.takeIf { c -> c !== it } }.take(16).toList()
	if (causes.none { it is SSLHandshakeException }) return false
	if (causes.any {
			it is SSLPeerUnverifiedException || it is CertificateNotYetValidException ||
				(it is CertPathValidatorException && it.reason != CertPathValidatorException.BasicReason.EXPIRED &&
					it.reason != CertPathValidatorException.BasicReason.UNSPECIFIED)
		}) return false
	return causes.any {
		it is CertificateExpiredException ||
			(it is CertPathValidatorException && it.reason == CertPathValidatorException.BasicReason.EXPIRED)
	}
}

/** In-memory permission, including elapsed time while the phone sleeps. */
internal class TemporaryExpiredTlsGrant(private val nowNanos: () -> Long) {
	private var approvedAt: Long? = null

	@Synchronized
	fun approve() {
		approvedAt = nowNanos()
	}

	@Synchronized
	fun isActive(): Boolean = remainingMillis() > 0L

	/** Time left before the permission lapses, 0 when there is none (shown to the reader, 0.2.8 E5). */
	@Synchronized
	fun remainingMillis(): Long {
		val started = approvedAt ?: return 0L
		val elapsed = nowNanos() - started
		if (elapsed < 0 || elapsed >= DURATION_NANOS) {
			approvedAt = null
			return 0L
		}
		return TimeUnit.NANOSECONDS.toMillis(DURATION_NANOS - elapsed)
	}

	@Synchronized
	fun revoke() {
		approvedAt = null
	}

	private companion object {
		val DURATION_NANOS = TimeUnit.MINUTES.toNanos(30)
	}
}

internal object ExpiredTlsAccess {
	val grant = TemporaryExpiredTlsGrant(SystemClock::elapsedRealtimeNanos)
}
