package org.koitharu.kotatsu.reader.ui.site

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.core.view.isVisible
import androidx.core.view.setPadding
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import com.google.android.material.button.MaterialButton
import com.google.android.material.color.MaterialColors
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.android.material.progressindicator.LinearProgressIndicator
import org.koitharu.kotatsu.R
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
 * The page is the site as the site serves it: Yomea extracts nothing and answers no challenge.
 * A Cloudflare check or an age confirmation shown there is for the reader to handle. Like an ad
 * blocker, it drops requests to ad and tracking networks and hides the site's own ad blocks
 * (one style sheet, see [ReaderSiteFilter.COSMETIC_SCRIPT]); the chapter itself is never touched.
 * Only http(s) navigation is allowed, and only within the chapter's site; other schemes (intents,
 * files) are dropped. Cookies are the app's shared WebView cookies, as in the in-app browser.
 */
class ReaderSitePage(
	private val host: FrameLayout,
	private val callback: Callback,
) {

	interface Callback {
		fun onSiteLoadingChanged(isLoading: Boolean)

		/** The site moved to another page of its own (its "next chapter" link, for instance). */
		fun onSiteUrlChanged(url: String)

		/** The reader scrolled to the bottom of the page: the chapter has been read through. */
		fun onSitePageEnd()

		fun onSiteToggleUi()
	}

	private var webView: WebView? = null
	private var progress: LinearProgressIndicator? = null
	private var errorView: View? = null
	private var isEndReported = false

	/** Host of the chapter page: the site page does not leave this site. */
	@Volatile
	private var siteHost: String? = null

	val isShown: Boolean
		get() = host.isVisible

	val currentUrl: String?
		get() = webView?.url

	/** How far down the page the reader is, from 0 to 1. */
	val scrollFraction: Float
		get() {
			val view = webView ?: return 0f
			val height = view.contentHeight * view.scale
			return if (height > 0f) (view.scrollY / height).coerceIn(0f, 1f) else 0f
		}

	/** Where to go back to once the page has loaded, after the screen was turned. */
	var pendingScroll = 0f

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
			isEndReported = false
			errorView?.isVisible = false
			view.loadUrl(url)
		}
		view.onResume()
		updateBack(view)
		return true
	}

	fun hide() {
		pendingScroll = 0f
		if (!host.isVisible) return
		host.isVisible = false
		webView?.stopLoading()
		webView?.onPause()
		backCallback.isEnabled = false
		progress?.isVisible = false
		callback.onSiteLoadingChanged(false)
	}

	fun reload() {
		errorView?.isVisible = false
		webView?.reload()
	}

	/** Scrolls by most of a screen, for the volume keys: [direction] is 1 (down) or -1 (up). */
	fun scrollByScreen(direction: Int) {
		val view = webView ?: return
		if (direction > 0) view.pageDown(false) else view.pageUp(false)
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
		// The source's own user agent: Cloudflare clearances are tied to it, and the parser keeps using it
		view.configureForParser(userAgent)
		with(view.settings) {
			allowFileAccess = false
			allowContentAccess = false
			javaScriptCanOpenWindowsAutomatically = false
			setSupportMultipleWindows(false)
			// Pinch to zoom, for sites that only serve a desktop layout
			setSupportZoom(true)
			builtInZoomControls = true
			displayZoomControls = false
		}
		// Dark pages with a dark theme: Android only darkens them when the app theme is dark
		if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
			WebSettingsCompat.setAlgorithmicDarkeningAllowed(view.settings, true)
		}
		view.webViewClient = SiteClient()
		view.webChromeClient = object : WebChromeClient() {
			override fun onProgressChanged(view: WebView, newProgress: Int) {
				progress?.let {
					it.setProgressCompat(newProgress, true)
					it.isVisible = newProgress < 100
				}
			}
		}
		view.setOnScrollChangeListener { v, _, _, _, _ ->
			if (!isEndReported && v.scrollY > 0 && !v.canScrollVertically(1)) {
				isEndReported = true
				callback.onSitePageEnd()
			}
		}
		host.addView(view, matchParent())
		host.addView(createErrorView(), matchParent())
		val bar = LinearProgressIndicator(host.context).apply {
			isIndeterminate = false
			max = 100
			isVisible = false
		}
		progress = bar
		host.addView(
			bar,
			FrameLayout.LayoutParams(
				ViewGroup.LayoutParams.MATCH_PARENT,
				ViewGroup.LayoutParams.WRAP_CONTENT,
				Gravity.TOP,
			),
		)
		host.addView(createToggleButton())
		webView = view
		return view
	}

	/** Shown instead of the browser's own error page when the site cannot be reached. */
	private fun createErrorView(): View {
		val context = host.context
		val margin = context.resources.getDimensionPixelOffset(R.dimen.margin_normal)
		val layout = LinearLayout(context).apply {
			orientation = LinearLayout.VERTICAL
			gravity = Gravity.CENTER
			setPadding(margin * 2)
			setBackgroundColor(MaterialColors.getColor(context, android.R.attr.colorBackground, Color.WHITE))
			isClickable = true
			isVisible = false
		}
		layout.addView(
			TextView(context).apply {
				setText(R.string.reader_site_error)
				gravity = Gravity.CENTER
				setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyLarge)
			},
		)
		layout.addView(
			MaterialButton(context).apply {
				setText(R.string.retry)
				setOnClickListener { reload() }
			},
			LinearLayout.LayoutParams(
				ViewGroup.LayoutParams.WRAP_CONTENT,
				ViewGroup.LayoutParams.WRAP_CONTENT,
			).apply { topMargin = margin },
		)
		errorView = layout
		return layout
	}

	/** Taps on the page belong to the site: this button shows and hides the reader bars. */
	private fun createToggleButton(): View {
		val context = host.context
		val margin = context.resources.getDimensionPixelOffset(R.dimen.margin_normal)
		return FloatingActionButton(context).apply {
			size = FloatingActionButton.SIZE_MINI
			setImageResource(R.drawable.ic_fullscreen)
			contentDescription = context.getString(R.string.reader_site_toggle_ui)
			alpha = 0.7f
			setOnClickListener { callback.onSiteToggleUi() }
			layoutParams = FrameLayout.LayoutParams(
				ViewGroup.LayoutParams.WRAP_CONTENT,
				ViewGroup.LayoutParams.WRAP_CONTENT,
				Gravity.BOTTOM or Gravity.END,
			).apply { setMargins(margin, margin, margin, margin) }
		}
	}

	private fun matchParent() = FrameLayout.LayoutParams(
		ViewGroup.LayoutParams.MATCH_PARENT,
		ViewGroup.LayoutParams.MATCH_PARENT,
	)

	private fun updateBack(view: WebView) {
		backCallback.isEnabled = host.isVisible && view.canGoBack()
	}

	private fun hideSiteAds(view: WebView) {
		view.evaluateJavascript(ReaderSiteFilter.COSMETIC_SCRIPT, null)
	}

	private inner class SiteClient : WebViewClient() {

		override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
			val url = request.url
			if (!isWebUrl(url.toString())) return true
			// Ads redirecting the page to other sites: the page stays on the chapter's site
			return request.isForMainFrame && !ReaderSiteFilter.isSameSite(siteHost, url.host)
		}

		override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
			if (ReaderSiteFilter.isBlockedHost(request.url.host)) {
				WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
			} else {
				null
			}

		override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
			super.onPageStarted(view, url, favicon)
			isEndReported = false
			callback.onSiteLoadingChanged(true)
		}

		override fun onPageCommitVisible(view: WebView, url: String?) {
			super.onPageCommitVisible(view, url)
			hideSiteAds(view)
		}

		override fun onPageFinished(view: WebView, url: String?) {
			super.onPageFinished(view, url)
			hideSiteAds(view)
			progress?.isVisible = false
			callback.onSiteLoadingChanged(false)
			val fraction = pendingScroll
			// A Cloudflare check comes before the page itself, and has nowhere to scroll to: kept for what follows
			if (fraction > 0f && view.contentHeight * view.scale > view.height * 1.5f) {
				pendingScroll = 0f
				view.post { view.scrollTo(0, (view.contentHeight * view.scale * fraction).toInt()) }
			}
		}

		override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
			super.onReceivedError(view, request, error)
			if (request.isForMainFrame) {
				errorView?.isVisible = true
			}
		}

		override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
			super.doUpdateVisitedHistory(view, url, isReload)
			updateBack(view)
			if (url != null && !isReload && isWebUrl(url)) {
				callback.onSiteUrlChanged(url)
			}
		}
	}

	companion object {

		fun isWebUrl(url: String): Boolean =
			url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)
	}
}
