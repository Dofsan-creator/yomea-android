package org.koitharu.kotatsu.browser.cloudflare

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** A rendered error document is not evidence that verification succeeded. */
internal class VerificationPageState {
	private var finished = false
	private var failed = false

	val canReportSuccess: Boolean
		get() = finished && !failed

	fun startNavigation() {
		finished = false
		failed = false
	}

	fun finishNavigation() {
		finished = true
	}

	fun recordFailure() {
		failed = true
	}
}

private const val CHALLENGE_HOST = "challenges.cloudflare.com"

/**
 * Whether a rejected certificate prevents the verification itself, and not only an advertisement or a third-party
 * picture of the page. The connection is refused either way. When the address cannot be read, it counts.
 *
 * @param pageUrls the addresses known for the page: the one to verify, the one shown and the one being opened
 */
internal fun isCertificateErrorBlocking(errorUrl: String?, pageUrls: List<String?>): Boolean {
	val host = errorUrl?.toHttpUrlOrNull()?.host ?: return true
	return host == CHALLENGE_HOST || pageUrls.any { it?.toHttpUrlOrNull()?.host == host }
}
