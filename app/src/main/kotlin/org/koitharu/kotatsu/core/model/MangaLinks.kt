package org.koitharu.kotatsu.core.model

import java.net.URLDecoder
import java.net.URLEncoder

/**
 * The links a reader shares, and the ones the app opens.
 *
 * What identifies the manga sits after the `#`: a browser never sends that part, so the site serving the page is
 * not told what is being shared. Links from Kotatsu, whose parameters are after a `?`, are still understood.
 */
object MangaLinks {

	const val SCHEME = "yomea"
	const val PAGE_PATH = "/yomea-android/manga.html"

	private const val LEGACY_SCHEME = "kotatsu"
	private const val LEGACY_HOST = "kotatsu.app"

	fun build(host: String, source: String, title: String, url: String): String =
		"https://$host$PAGE_PATH#source=${source.encoded()}&name=${title.encoded()}&url=${url.encoded()}"

	fun isAppScheme(scheme: String?): Boolean =
		scheme.equals(SCHEME, ignoreCase = true) || scheme.equals(LEGACY_SCHEME, ignoreCase = true)

	fun isAppLink(scheme: String?, host: String?, path: String?, appHost: String): Boolean =
		isAppScheme(scheme) || host.equals(LEGACY_HOST, ignoreCase = true) ||
			(host.equals(appHost, ignoreCase = true) && path == PAGE_PATH)

	fun hasAppScheme(link: String): Boolean = isAppScheme(link.substringBefore("://", ""))

	/** The parameters of a link, given its still encoded query and fragment. */
	fun parameters(query: String?, fragment: String?): Map<String, String> =
		(query?.takeIf { it.isNotEmpty() } ?: fragment).orEmpty().split('&').mapNotNull { pair ->
			val name = pair.substringBefore('=', "")
			if (name.isEmpty()) null else name to decode(pair.substringAfter('='))
		}.toMap()

	private fun String.encoded(): String = URLEncoder.encode(this, "UTF-8").replace("+", "%20")

	private fun decode(value: String): String = try {
		URLDecoder.decode(value, "UTF-8")
	} catch (_: IllegalArgumentException) {
		value
	}
}
