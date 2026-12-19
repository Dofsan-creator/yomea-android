package org.koitharu.kotatsu.core.exceptions.resolve

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.activity.result.ActivityResultCaller
import androidx.annotation.StringRes
import androidx.collection.MutableScatterMap
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.async
import kotlinx.coroutines.suspendCancellableCoroutine
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.browser.BrowserActivity
import org.koitharu.kotatsu.browser.cloudflare.CloudFlareActivity
import org.koitharu.kotatsu.core.exceptions.CloudFlareProtectedException
import org.koitharu.kotatsu.core.exceptions.EmptyMangaException
import org.koitharu.kotatsu.core.exceptions.InteractiveActionRequiredException
import org.koitharu.kotatsu.core.exceptions.ProxyConfigException
import org.koitharu.kotatsu.core.exceptions.SourceCleartextConsentException
import org.koitharu.kotatsu.core.exceptions.findCleartextConsentException
import org.koitharu.kotatsu.core.exceptions.SourceExpiredTlsConsentException
import org.koitharu.kotatsu.core.exceptions.findExpiredTlsConsentException
import org.koitharu.kotatsu.core.network.ExpiredTlsAccess
import org.koitharu.kotatsu.core.network.SushiScanExpiredCertificate
import org.koitharu.kotatsu.core.model.MangaSource
import org.koitharu.kotatsu.core.exceptions.UnsupportedSourceException
import org.koitharu.kotatsu.core.nav.AppRouter
import org.koitharu.kotatsu.core.nav.router
import org.koitharu.kotatsu.core.prefs.AppSettings
import org.koitharu.kotatsu.core.prefs.SourceSettings
import org.koitharu.kotatsu.core.ui.dialog.buildAlertDialog
import org.koitharu.kotatsu.core.util.ext.isHttpUrl
import org.koitharu.kotatsu.details.ui.pager.EmptyMangaReason
import org.koitharu.kotatsu.parsers.exception.AuthRequiredException
import org.koitharu.kotatsu.parsers.exception.NotFoundException
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.parsers.model.MangaSource
import org.koitharu.kotatsu.parsers.model.ParserMangaSource
import org.koitharu.kotatsu.scrobbling.common.domain.ScrobblerAuthRequiredException
import org.koitharu.kotatsu.scrobbling.common.ui.ScrobblerAuthHelper
import org.koitharu.kotatsu.settings.sources.auth.SourceAuthActivity
import java.security.cert.CertPathValidatorException
import javax.inject.Inject
import javax.inject.Provider
import javax.net.ssl.SSLException
import kotlin.coroutines.Continuation
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

class ExceptionResolver private constructor(
    private val host: Host,
    private val settings: AppSettings,
    private val captchaHandler: CaptchaHandler,
    private val captchaCoordinator: CaptchaAutoResolveCoordinator,
    private val scrobblerAuthHelperProvider: Provider<ScrobblerAuthHelper>,
) {
    private val continuations = MutableScatterMap<String, Continuation<Boolean>>(1)

    private val browserActionContract = host.registerForActivityResult(BrowserActivity.Contract()) {
        handleActivityResult(BrowserActivity.TAG, true)
    }
    private val sourceAuthContract = host.registerForActivityResult(SourceAuthActivity.Contract()) {
        handleActivityResult(SourceAuthActivity.TAG, it)
    }
    private val cloudflareContract = host.registerForActivityResult(CloudFlareActivity.Contract()) {
        handleActivityResult(CloudFlareActivity.TAG, it)
    }

    fun showErrorDetails(e: Throwable, url: String? = null) {
        host.router.showErrorDialog(e, url)
    }

    suspend fun resolve(e: Throwable, tryAutoResolve: Boolean = true): Boolean = host.lifecycleScope.async {
        e.findExpiredTlsConsentException()?.let { return@async confirmExpiredTlsAccess(it) }
        e.findCleartextConsentException()?.let { return@async confirmCleartextAccess(it) }
        when (e) {
            is CloudFlareProtectedException -> resolveCF(e, tryAutoResolve)
            is AuthRequiredException -> resolveAuthException(e.source)
            is SSLException,
            is CertPathValidatorException -> {
                showSslErrorDialog()
                false
            }

            is InteractiveActionRequiredException -> resolveBrowserAction(e)

            is ProxyConfigException -> {
                host.router.openProxySettings()
                false
            }

            is NotFoundException -> {
                openInBrowser(e.url)
                false
            }

            is EmptyMangaException -> {
                when (e.reason) {
                    EmptyMangaReason.NO_CHAPTERS -> openAlternatives(e.manga)
                    EmptyMangaReason.LOADING_ERROR -> Unit
                    EmptyMangaReason.RESTRICTED -> host.router.openBrowser(e.manga)
                    else -> Unit
                }
                false
            }

            is UnsupportedSourceException -> {
                e.manga?.let { openAlternatives(it) }
                false
            }

            is ScrobblerAuthRequiredException -> {
                val authHelper = scrobblerAuthHelperProvider.get()
                if (authHelper.isAuthorized(e.scrobbler)) {
                    true
                } else {
                    host.withContext {
                        authHelper.startAuth(this, e.scrobbler).onFailure(::showErrorDetails)
                    }
                    false
                }
            }

            else -> false
        }
    }.await()

    private suspend fun resolveBrowserAction(
        e: InteractiveActionRequiredException
    ): Boolean = suspendCoroutine { cont ->
        continuations[BrowserActivity.TAG] = cont
        browserActionContract.launch(e)
    }

    private suspend fun resolveCF(e: CloudFlareProtectedException, tryAutoResolve: Boolean): Boolean {
        if (captchaCoordinator.isResolveActive(e.source)) {
            return captchaCoordinator.awaitActiveResolve(e.source) == true
        }
        if (tryAutoResolve) {
            // Delegated to the singleton coordinator: it owns the activity lifecycle (so the result is
            // delivered even if this Fragment / Activity dies while CloudFlareActivity is still
            // running) AND owns the user-facing toast (so duplicate calls that just await the
            // in-flight resolve don't pile new toasts on top of the loading state).
            return captchaCoordinator.resolveIfEnabled(e)
        }
        return suspendCoroutine { cont ->
            continuations[CloudFlareActivity.TAG] = cont
            cloudflareContract.launch(e)
        }
    }

    private suspend fun resolveAuthException(source: MangaSource): Boolean = suspendCoroutine { cont ->
        continuations[SourceAuthActivity.TAG] = cont
        sourceAuthContract.launch(source)
    }

    private fun openInBrowser(url: String) {
        host.router.openBrowser(url, null, null)
    }

    private fun openAlternatives(manga: Manga) {
        host.router.openAlternatives(manga)
    }

    private fun handleActivityResult(tag: String, result: Boolean) {
        continuations.remove(tag)?.resume(result)
    }

    private suspend fun confirmCleartextAccess(error: SourceCleartextConsentException): Boolean {
        val ctx = host.context ?: return false
        val source = MangaSource(error.sourceName) as? ParserMangaSource ?: return false
        return suspendCancellableCoroutine { cont ->
            val dialog = buildAlertDialog(ctx) {
                setTitle(R.string.cleartext_warning_title)
                setMessage(ctx.getString(R.string.cleartext_warning_message, source.title, error.host))
                setNegativeButton(android.R.string.cancel, null)
                setPositiveButton(R.string.cleartext_authorize) { _, _ ->
                    if (cont.isActive) {
                        SourceSettings(ctx, source).allowedCleartextHost = error.host
                        cont.resume(true)
                    }
                }
            }
            dialog.setOnDismissListener { if (cont.isActive) cont.resume(false) }
            cont.invokeOnCancellation { Handler(Looper.getMainLooper()).post { dialog.dismiss() } }
            dialog.show()
        }
    }

    private suspend fun confirmExpiredTlsAccess(error: SourceExpiredTlsConsentException): Boolean {
        val ctx = host.context ?: return false
        if (error.sourceName != SushiScanExpiredCertificate.SOURCE ||
            error.host != SushiScanExpiredCertificate.HOST ||
            error.fingerprint != SushiScanExpiredCertificate.FINGERPRINT
        ) return false
        return suspendCancellableCoroutine { cont ->
            val dialog = buildAlertDialog(ctx) {
                setTitle(R.string.yomea_expired_tls_title)
                setMessage(ctx.getString(R.string.yomea_expired_tls_message, error.host))
                setNegativeButton(android.R.string.cancel) { _, _ ->
                    ExpiredTlsAccess.grant.revoke()
                    if (cont.isActive) cont.resume(false)
                }
                setPositiveButton(R.string.yomea_expired_tls_continue) { _, _ ->
                    if (cont.isActive) {
                        ExpiredTlsAccess.grant.approve()
                        cont.resume(true)
                    }
                }
            }
            dialog.setOnDismissListener { if (cont.isActive) cont.resume(false) }
            cont.invokeOnCancellation { Handler(Looper.getMainLooper()).post { dialog.dismiss() } }
            dialog.show()
        }
    }

    private fun showSslErrorDialog() {
        val ctx = host.context ?: return
        buildAlertDialog(ctx) {
            setTitle(R.string.verification_certificate_title)
            setMessage(R.string.verification_certificate_message)
            setPositiveButton(android.R.string.ok, null)
        }.show()
    }

    class Factory @Inject constructor(
        private val settings: AppSettings,
        private val captchaHandler: CaptchaHandler,
        private val captchaCoordinator: CaptchaAutoResolveCoordinator,
        private val scrobblerAuthHelperProvider: Provider<ScrobblerAuthHelper>,
    ) {

        fun create(fragment: Fragment) = ExceptionResolver(
            host = Host.FragmentHost(fragment),
            settings = settings,
            captchaHandler = captchaHandler,
            captchaCoordinator = captchaCoordinator,
            scrobblerAuthHelperProvider = scrobblerAuthHelperProvider,
        )

        fun create(activity: FragmentActivity) = ExceptionResolver(
            host = Host.ActivityHost(activity),
            settings = settings,
            captchaHandler = captchaHandler,
            captchaCoordinator = captchaCoordinator,
            scrobblerAuthHelperProvider = scrobblerAuthHelperProvider,
        )
    }

    private sealed interface Host : ActivityResultCaller, LifecycleOwner {

        val context: Context?

        val router: AppRouter

        val fragmentManager: FragmentManager

        inline fun withContext(block: Context.() -> Unit) {
            context?.apply(block)
        }

        class ActivityHost(val activity: FragmentActivity) : Host,
            ActivityResultCaller by activity,
            LifecycleOwner by activity {

            override val context: Context
                get() = activity

            override val router: AppRouter
                get() = activity.router

            override val fragmentManager: FragmentManager
                get() = activity.supportFragmentManager
        }

        class FragmentHost(val fragment: Fragment) : Host,
            ActivityResultCaller by fragment {

            override val context: Context?
                get() = fragment.context

            override val router: AppRouter
                get() = fragment.router

            override val fragmentManager: FragmentManager
                get() = fragment.childFragmentManager

            override val lifecycle: Lifecycle
                get() = fragment.viewLifecycleOwner.lifecycle
        }
    }

    companion object {

        @StringRes
        fun getResolveStringId(e: Throwable): Int {
            if (e.findExpiredTlsConsentException() != null) return R.string.yomea_expired_tls_review
            if (e.findCleartextConsentException() != null) return R.string.cleartext_authorize
            return when (e) {
                    is CloudFlareProtectedException -> R.string.captcha_solve
                    is ScrobblerAuthRequiredException,
                    is AuthRequiredException -> R.string.sign_in

                    is NotFoundException -> if (e.url.isHttpUrl()) R.string.open_in_browser else 0
                    is UnsupportedSourceException -> if (e.manga != null) R.string.alternatives else 0
                    is SSLException,
                    is CertPathValidatorException -> R.string.fix

                    is ProxyConfigException -> R.string.settings

                    is InteractiveActionRequiredException -> R.string._continue

                    is EmptyMangaException -> when (e.reason) {
                        EmptyMangaReason.RESTRICTED -> if (e.manga.publicUrl.isHttpUrl()) R.string.open_in_browser else 0
                        EmptyMangaReason.NO_CHAPTERS -> R.string.alternatives
                else -> 0
                }

                else -> 0
            }
        }

        fun canResolve(e: Throwable) = getResolveStringId(e) != 0
    }
}
