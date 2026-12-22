package org.koitharu.kotatsu.core.network

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import okio.IOException
import org.koitharu.kotatsu.core.exceptions.CloudFlareBlockedException
import org.koitharu.kotatsu.core.exceptions.CloudFlareProtectedException
import org.koitharu.kotatsu.parsers.model.MangaSource
import org.koitharu.kotatsu.parsers.network.CloudFlareHelper

class CloudFlareInterceptor : Interceptor {

	override fun intercept(chain: Interceptor.Chain): Response {
		val request = chain.request()
		val response = chain.proceed(request)
		// Cloudflare origin/server failures are not verification challenges.
		if (response.code in 520..527 || response.code == 530) return response
		// Do not route anonymous HTTP requests into a cookie-bearing verification WebView.
		if (!request.url.isHttps || !response.request.url.isHttps ||
			response.request.tag(ExpiredTlsAnonymous::class.java) != null
		) return response
		val protection = CloudFlareHelper.checkResponseForProtection(response).let {
			if (it == CloudFlareHelper.PROTECTION_NOT_DETECTED && isChallengeServedAsPage(response)) {
				CloudFlareHelper.PROTECTION_CAPTCHA
			} else {
				it
			}
		}
		return when (protection) {
			CloudFlareHelper.PROTECTION_BLOCKED -> response.closeThrowing(
				CloudFlareBlockedException(
					url = request.url.toString(),
					source = request.tag(MangaSource::class.java),
				),
			)

			CloudFlareHelper.PROTECTION_CAPTCHA -> response.closeThrowing(
				CloudFlareProtectedException(
					url = resolvableUrl(request),
					source = request.tag(MangaSource::class.java),
					headers = request.headers,
				),
			)

			else -> response
		}
	}

	internal companion object {

		private const val CHALLENGE_PEEK_BYTES = 64L * 1024

		/**
		 * A Cloudflare check that does not come as a 403 or 503: some sites answer a redirected
		 * request (www to bare domain, old domain to new) with the check page and a 200. Cloudflare
		 * marks those with `cf-mitigated: challenge`; older pages are recognised by their title and
		 * challenge script. Without this the check page is parsed as an empty list.
		 */
		fun isChallengeServedAsPage(response: Response): Boolean {
			if (response.header("cf-mitigated").equals("challenge", ignoreCase = true)) {
				return true
			}
			if (response.code != 200 || response.header("Server")?.contains("cloudflare", ignoreCase = true) != true) {
				return false
			}
			if (response.header("Content-Type")?.contains("text/html", ignoreCase = true) != true) {
				return false
			}
			val head = try {
				response.peekBody(CHALLENGE_PEEK_BYTES).string()
			} catch (_: Exception) {
				return false
			}
			return head.contains("<title>Just a moment...</title>", ignoreCase = true) &&
				head.contains("/cdn-cgi/challenge-platform/", ignoreCase = true)
		}

		/**
		 * The page the verification WebView should open. A challenged POST (e.g. a Madara
		 * `/ajax/chapters/` call) cannot be replayed as a GET, so resolving on its URL never
		 * clears the challenge: use the page that made the call (same-host Referer) or the site root.
		 * The same goes for an API: opened as a page, some answer with an error once the check is passed, which
		 * reads as a check that failed. The clearance is the same for the whole host.
		 */
		fun resolvableUrl(request: Request): String {
			if (request.method.equals("GET", ignoreCase = true) && !isApiCall(request)) {
				return request.url.toString()
			}
			val referer = request.header("Referer")?.toHttpUrlOrNull()
			if (referer != null && referer.isHttps && referer.host == request.url.host && referer != request.url) {
				return referer.toString()
			}
			return request.url.newBuilder().encodedPath("/").query(null).fragment(null).build().toString()
		}

		private fun isApiCall(request: Request): Boolean = request.url.pathSegments.dropLast(1).any {
			it.equals("api", ignoreCase = true) || it.equals("wp-json", ignoreCase = true)
		}
	}

	private fun Response.closeThrowing(error: IOException): Nothing {
		try {
			close()
		} catch (e: Exception) {
			error.addSuppressed(e)
		}
		throw error
	}
}
