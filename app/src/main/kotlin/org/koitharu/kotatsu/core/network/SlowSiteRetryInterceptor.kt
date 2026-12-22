package org.koitharu.kotatsu.core.network

import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import okhttp3.internal.closeQuietly
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

/**
 * A site that is overloaded or slow for a moment gets a second chance, a little later each time (0.2.8, E8).
 *
 * Only reads (GET, HEAD) are tried again, at most twice for a 502, 503 or 504 and once for a timeout, so a
 * struggling site is never flooded. A Cloudflare check (a 503 served by Cloudflare) is left to
 * [CloudFlareInterceptor], and a cancelled call stops waiting at once.
 */
class SlowSiteRetryInterceptor(
	private val sleep: (Long) -> Unit = Thread::sleep,
) : Interceptor {

	override fun intercept(chain: Interceptor.Chain): Response {
		val request = chain.request()
		var attempt = 0
		while (true) {
			val response = try {
				chain.proceed(request)
			} catch (error: SocketTimeoutException) {
				val delay = retryDelayAfterError(request, error, attempt) ?: throw error
				if (!pause(chain, delay)) throw error
				attempt++
				continue
			}
			val delay = retryDelayAfterResponse(request, response, attempt) ?: return response
			response.closeQuietly()
			if (!pause(chain, delay)) {
				throw InterruptedIOException("Canceled")
			}
			attempt++
		}
	}

	private fun pause(chain: Interceptor.Chain, delayMillis: Long): Boolean {
		var left = delayMillis
		while (left > 0) {
			if (chain.call().isCanceled()) return false
			val step = minOf(left, SLEEP_STEP_MILLIS)
			try {
				sleep(step)
			} catch (_: InterruptedException) {
				Thread.currentThread().interrupt()
				return false
			}
			left -= step
		}
		return !chain.call().isCanceled()
	}

	internal companion object {

		private const val SLEEP_STEP_MILLIS = 250L
		private const val MAX_STATUS_RETRIES = 2
		private const val MAX_TIMEOUT_RETRIES = 1
		private val MAX_RETRY_AFTER_MILLIS = TimeUnit.SECONDS.toMillis(10)
		private val BACKOFF_MILLIS = longArrayOf(1_000L, 3_000L)
		private val RETRY_CODES = setOf(502, 503, 504)

		/** How long to wait before trying [request] again after [response], or null to keep the response. */
		fun retryDelayAfterResponse(request: Request, response: Response, attempt: Int): Long? {
			if (!isRetryable(request) || attempt >= MAX_STATUS_RETRIES) return null
			if (response.code !in RETRY_CODES) return null
			if (response.code == 503 && isCloudflare(response)) return null
			val retryAfter = response.header(CommonHeaders.RETRY_AFTER)?.trim()?.toLongOrNull()
			if (retryAfter != null) {
				val millis = TimeUnit.SECONDS.toMillis(retryAfter.coerceAtLeast(0))
				// A site asking for a long pause gets it: the error is shown instead of waiting here
				return millis.takeIf { it <= MAX_RETRY_AFTER_MILLIS }
			}
			return BACKOFF_MILLIS[attempt.coerceIn(0, BACKOFF_MILLIS.lastIndex)]
		}

		/** How long to wait before trying [request] again after a timeout, or null to give up. */
		fun retryDelayAfterError(request: Request, error: Throwable, attempt: Int): Long? {
			if (!isRetryable(request) || attempt >= MAX_TIMEOUT_RETRIES) return null
			if (error !is SocketTimeoutException) return null
			return BACKOFF_MILLIS[attempt.coerceIn(0, BACKOFF_MILLIS.lastIndex)] * 2
		}

		private fun isRetryable(request: Request) = request.method == "GET" || request.method == "HEAD"

		private fun isCloudflare(response: Response): Boolean =
			response.header("cf-mitigated") != null ||
				response.header("Server")?.contains("cloudflare", ignoreCase = true) == true
	}
}
