package org.koitharu.kotatsu.core.exceptions

import java.io.IOException

internal class SourceExpiredTlsConsentException(
	val sourceName: String,
	val host: String,
	val fingerprint: String,
	cause: Throwable,
) : IOException("The verified expired certificate for $host requires temporary consent", cause)

internal class SourceExpiredTlsRejectedException(cause: Throwable) :
	IOException("The temporary scoped TLS request was rejected", cause)

internal fun Throwable.findExpiredTlsConsentException(): SourceExpiredTlsConsentException? =
	generateSequence(this) { it.cause?.takeIf { c -> c !== it } }
		.take(16).filterIsInstance<SourceExpiredTlsConsentException>().firstOrNull()

internal fun Throwable.findExpiredTlsRejection(): SourceExpiredTlsRejectedException? =
	generateSequence(this) { it.cause?.takeIf { c -> c !== it } }
		.take(16).filterIsInstance<SourceExpiredTlsRejectedException>().firstOrNull()
