package org.koitharu.kotatsu.browser.cloudflare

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
