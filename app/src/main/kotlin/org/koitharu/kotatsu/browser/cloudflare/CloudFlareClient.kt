package org.koitharu.kotatsu.browser.cloudflare

import android.graphics.Bitmap
import android.net.http.SslError
import android.webkit.SslErrorHandler
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.browser.BrowserClient
import org.koitharu.kotatsu.core.network.cookies.MutableCookieJar
import org.koitharu.kotatsu.parsers.network.CloudFlareHelper

private const val LOOP_COUNTER = 3

open class CloudFlareClient(
	private val cookieJar: MutableCookieJar,
	protected val callback: CloudFlareCallback,
	private val targetUrl: String,
) : BrowserClient(callback) {

	private val oldClearance = getClearance()
	private var counter = 0
	private var startedUrl: String? = null
	private val pageState = VerificationPageState()

	val canReportSuccess: Boolean get() = pageState.canReportSuccess

	override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
		pageState.startNavigation()
		startedUrl = url
		super.onPageStarted(view, url, favicon)
		checkClearance()
	}

	override fun onPageCommitVisible(view: WebView, url: String) {
		super.onPageCommitVisible(view, url)
		callback.onPageLoaded()
	}

	override fun onPageFinished(webView: WebView, url: String) {
		pageState.finishNavigation()
		super.onPageFinished(webView, url)
		callback.onPageLoaded()
	}

	override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
		super.onReceivedError(view, request, error)
		if (!request.isForMainFrame) return
		pageState.recordFailure()
		callback.onVerificationError(view.context.getString(R.string.network_error))
	}

	override fun onReceivedHttpError(
		view: WebView,
		request: WebResourceRequest,
		errorResponse: WebResourceResponse,
	) {
		super.onReceivedHttpError(view, request, errorResponse)
		if (!request.isForMainFrame) return
		val code = errorResponse.statusCode
		pageState.recordFailure()
		// These statuses may carry the site's interactive verification page. Let WebView
		// present it, but do not report a successful navigation until a new page loads.
		if (code != 403 && code != 429 && code != 503) {
			callback.onVerificationError(
				view.context.getString(R.string.verification_http_error, code),
			)
		}
	}

	override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
		// The bad connection is always refused, but only the page itself can fail the verification: an advertisement
		// with an expired certificate used to leave the window open on a site that had already let the reader in.
		handler.cancel()
		if (!isCertificateErrorBlocking(error.url, listOf(targetUrl, startedUrl, view.url))) return
		pageState.recordFailure()
		callback.onVerificationError(view.context.getString(R.string.verification_certificate_message))
	}

	fun reset() {
		counter = 0
		pageState.startNavigation()
	}

	private fun checkClearance() {
		val clearance = getClearance()
		if (clearance != null && clearance != oldClearance) {
			callback.onCheckPassed()
		} else {
			counter++
			if (counter >= LOOP_COUNTER) {
				reset()
				callback.onLoopDetected()
			}
		}
	}

	private fun getClearance() = CloudFlareHelper.getClearanceCookie(cookieJar, targetUrl)
}
