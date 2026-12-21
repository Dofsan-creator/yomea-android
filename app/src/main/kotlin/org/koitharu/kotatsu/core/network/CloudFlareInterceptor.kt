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
		return when (CloudFlareHelper.checkResponseForProtection(response)) {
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

		/**
		 * The page the verification WebView should open. A challenged POST (e.g. a Madara
		 * `/ajax/chapters/` call) cannot be replayed as a GET, so resolving on its URL never
		 * clears the challenge: use the page that made the call (same-host Referer) or the site root.
		 */
		fun resolvableUrl(request: Request): String {
			if (request.method.equals("GET", ignoreCase = true)) {
				return request.url.toString()
			}
			val referer = request.header("Referer")?.toHttpUrlOrNull()
			if (referer != null && referer.isHttps && referer.host == request.url.host) {
				return referer.toString()
			}
			return request.url.newBuilder().encodedPath("/").query(null).fragment(null).build().toString()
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
