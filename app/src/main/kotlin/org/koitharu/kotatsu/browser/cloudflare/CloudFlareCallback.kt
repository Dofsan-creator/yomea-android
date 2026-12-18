package org.koitharu.kotatsu.browser.cloudflare

import org.koitharu.kotatsu.browser.BrowserCallback

interface CloudFlareCallback : BrowserCallback {

	override fun onTitleChanged(title: CharSequence, subtitle: CharSequence?) = Unit

	fun onPageLoaded()

	fun onVerificationError(message: CharSequence)

	fun onCheckPassed()

	fun onLoopDetected()
}
