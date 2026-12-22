package org.koitharu.kotatsu.reader.ui.site

import android.graphics.Bitmap
import android.net.Uri
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.OnBackPressedCallback
import androidx.core.view.isVisible
import org.koitharu.kotatsu.core.util.ext.configureForParser
import java.io.ByteArrayInputStream

/**
 * "Site page" mode of the reader (0.2.8).
 *
 * Some sources cannot be read inside Yomea, even after every legitimate attempt: the site
 * keeps its images to its own reader, or its image server refuses any client that is not a
 * browser. The parser then asks for a browser action. Instead of leaving the reader for a
 * separate browser screen, the reader shows the chapter's page on the site, inside itself.
 *
 * The page is the site as the site serves it: Yomea injects nothing, extracts nothing and
 * answers no challenge. A Cloudflare check or an age confirmation shown there is for the
 * reader to handle. Only http(s) navigation is allowed; other schemes (intents, files) are
 * dropped. Cookies are the app's shared WebView cookies, as in the in-app browser.
 */
class ReaderSitePage(
	private val host: FrameLayout,
	private val onLoadingChanged: (Boolean) -> Unit = {},
) {

	private var webView: WebView? = null

	/** Host of the chapter page: the site page does not leave this site. */
	@Volatile
	private var siteHost: String? = null

	val isShown: Boolean
		get() = host.isVisible

	/** Steps back in the site page's own history while it is shown. */
	val backCallback = object : OnBackPressedCallback(false) {
		override fun handleOnBackPressed() {
			val view = webView
			if (view != null && view.canGoBack()) view.goBack() else isEnabled = false
		}
	}

	/**
	 * Shows [url] in the reader. Returns false when the page cannot be shown here (not an http(s)
	 * address, or no WebView on this device); the caller then falls back to the usual dialog.
	 */
	fun show(url: String, userAgent: String?): Boolean {
		if (!isWebUrl(url)) return false
		val view = webView ?: createWebView(userAgent) ?: return false
		host.isVisible = true
		siteHost = Uri.parse(url).host
		if (view.url != url) {
			view.loadUrl(url)
		}
		view.onResume()
		updateBack(view)
		return true
	}

	fun hide() {
		if (!host.isVisible) return
		host.isVisible = false
		webView?.stopLoading()
		webView?.onPause()
		backCallback.isEnabled = false
		onLoadingChanged(false)
	}

	fun setInsets(top: Int, bottom: Int) {
		host.setPadding(host.paddingLeft, top, host.paddingRight, bottom)
	}

	fun onPause() {
		if (host.isVisible) webView?.onPause()
	}

	fun onResume() {
		if (host.isVisible) webView?.onResume()
	}

	fun destroy() {
		webView?.let {
			it.stopLoading()
			host.removeView(it)
			it.destroy()
		}
		webView = null
	}

	private fun createWebView(userAgent: String?): WebView? {
		val view = runCatching { WebView(host.context) }.getOrNull() ?: return null
		view.configureForParser(userAgent)
		with(view.settings) {
			allowFileAccess = false
			allowContentAccess = false
			javaScriptCanOpenWindowsAutomatically = false
			setSupportMultipleWindows(false)
		}
		view.webViewClient = SiteClient()
		host.addView(
			view,
			FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
		)
		webView = view
		return view
	}

	private fun updateBack(view: WebView) {
		backCallback.isEnabled = host.isVisible && view.canGoBack()
	}

	private inner class SiteClient : WebViewClient() {

		override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
			val url = request.url
			if (!isWebUrl(url.toString())) return true
			// Ads redirecting the page to other sites: the page stays on the chapter's site
			return request.isForMainFrame && !ReaderSiteFilter.isSameSite(siteHost, url.host)
		}

		override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
			if (ReaderSiteFilter.isAdHost(request.url.host)) {
				WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
			} else {
				null
			}

		override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
			super.onPageStarted(view, url, favicon)
			onLoadingChanged(true)
		}

		override fun onPageFinished(view: WebView, url: String?) {
			super.onPageFinished(view, url)
			onLoadingChanged(false)
		}

		override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
			super.doUpdateVisitedHistory(view, url, isReload)
			updateBack(view)
		}
	}

	companion object {

		fun isWebUrl(url: String): Boolean =
			url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)
	}
}
