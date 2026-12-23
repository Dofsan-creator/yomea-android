package org.koitharu.kotatsu.core.exceptions.resolve

import android.content.Context
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.koitharu.kotatsu.core.exceptions.CloudFlareProtectedException
import org.koitharu.kotatsu.core.model.UnknownMangaSource
import org.koitharu.kotatsu.core.network.webview.WebViewExecutor
import org.koitharu.kotatsu.core.prefs.SourceSettings
import org.koitharu.kotatsu.core.ui.util.ForegroundActivityHolder
import org.koitharu.kotatsu.core.util.ext.processLifecycleScope
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 0.2.8: opens the page of a source blocked by Cloudflare under the current screen, for the checks a site passes a
 * browser through by itself. Its own scripts run and its cookies are kept, as in any browser.
 *
 * No box is ticked and no captcha is answered here: a page that asks for the reader ends with `false`, and the
 * reader is offered to open it. One source at a time, and at most once every half hour for each.
 */
@Singleton
class BackgroundVerifier @Inject constructor(
	@ApplicationContext private val context: Context,
	private val webViewExecutor: WebViewExecutor,
	private val captchaHandler: CaptchaHandler,
	private val coordinator: CaptchaAutoResolveCoordinator,
	private val foregroundActivityHolder: ForegroundActivityHolder,
) {

	private val mutex = Mutex()
	private val schedule = VerificationSchedule()

	/** @return `true` if the source may be asked again, `false` if it waits for the reader */
	suspend fun verify(exception: CloudFlareProtectedException): Boolean {
		val source = exception.source
		if (source == UnknownMangaSource || SourceSettings(context, source).isCaptchaAutoResolveDisabled) {
			return false
		}
		return mutex.withLock {
			schedule.recentResult(source.name)?.let { return@withLock it }
			// The verification the reader is looking at goes first; without a screen there is no page to lay out
			if (coordinator.isResolveActive(source) || foregroundActivityHolder.current == null) {
				return@withLock false
			}
			val isPassed = webViewExecutor.tryResolveCaptcha(exception, TIMEOUT_MS, isInBackground = true)
			schedule.record(source.name, isPassed)
			Log.i(TAG, "Background check of ${source.name}: ${if (isPassed) "passed" else "needs the reader"}")
			if (isPassed) {
				captchaHandler.discard(source)
			}
			isPassed
		}
	}

	/** For whoever does not wait: the source answers the next time it is asked. */
	fun verifyLater(exception: CloudFlareProtectedException) {
		processLifecycleScope.launch(Dispatchers.Default) { verify(exception) }
	}

	private companion object {

		const val TAG = "BackgroundVerifier"
		const val TIMEOUT_MS = 20_000L
	}
}
