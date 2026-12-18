package org.koitharu.kotatsu.core.network

import android.content.Context
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import org.koitharu.kotatsu.core.exceptions.SourceCleartextBlockedException
import org.koitharu.kotatsu.core.exceptions.SourceCleartextConsentException
import org.koitharu.kotatsu.core.model.MangaSource
import org.koitharu.kotatsu.core.prefs.SourceSettings
import org.koitharu.kotatsu.parsers.model.ParserMangaSource

/**
 * Applied to the manga client both before the cache/connection and on the network path.
 * The latter also sees cookies added by OkHttp and each real redirect request.
 */
internal class SourceCleartextInterceptor(
	private val context: Context,
	private val network: Boolean,
) : Interceptor {
	override fun intercept(chain: Interceptor.Chain): Response {
		val request = chain.request()
		val decision = requireAllowed(request)
		val outgoing = when {
			decision == CleartextDecision.ALLOWED -> anonymousCleartextRequest(request)
			!network && hasCleartextConsentForHost(request) -> request.newBuilder()
				.header("Cache-Control", "no-cache, no-store")
				.build()
			else -> request
		}
		val response = chain.proceed(outgoing)
		try {
			if (network) {
				// Refuse disallowed HTTP redirects before OkHttp follows them.
				if (response.code in 300..399 && response.code != 304) {
					val target = response.header("Location")?.let(request.url::resolve)
					if (target != null && !target.isHttps) {
						requireAllowed(request.newBuilder().url(target).build())
					}
				}
				return if (decision == CleartextDecision.ALLOWED) {
					response.newBuilder()
						.removeHeader("Set-Cookie")
						.removeHeader("Set-Cookie2")
						.header("Cache-Control", "no-store")
						.build()
				} else response
			}
			// Also validate each cached redirect and the final response at the application boundary.
			var current: Response? = response
			while (current != null) {
				requireAllowed(current.request)
				current = current.priorResponse
			}
			return response
		} catch (e: Exception) {
			response.close()
			throw e
		}
	}

	private fun hasCleartextConsentForHost(request: Request): Boolean {
		val origin = request.tag(SourceRequestOrigin::class.java) ?: return false
		if (request.url.host != origin.host) return false
		val source = MangaSource(origin.sourceName) as? ParserMangaSource ?: return false
		return SourceSettings(context, source).allowedCleartextHost == origin.host
	}

	private fun requireAllowed(request: Request): CleartextDecision {
		if (request.url.isHttps) return CleartextDecision.SECURE
		val origin = request.tag(SourceRequestOrigin::class.java)
		val source = origin?.let { MangaSource(it.sourceName) as? ParserMangaSource }
		val decision = evaluateCleartextRequest(
			request,
			if (source != null) origin else null,
			source?.let { SourceSettings(context, it).allowedCleartextHost },
		)
		when (decision) {
			CleartextDecision.CONSENT_REQUIRED -> {
				val required = checkNotNull(origin)
				throw SourceCleartextConsentException(required.sourceName, required.host)
			}
			CleartextDecision.BLOCKED -> throw SourceCleartextBlockedException()
			else -> return decision
		}
	}
}
