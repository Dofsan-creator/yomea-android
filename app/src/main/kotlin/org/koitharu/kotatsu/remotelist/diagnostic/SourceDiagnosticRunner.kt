package org.koitharu.kotatsu.remotelist.diagnostic

import android.os.Build
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Authenticator
import okhttp3.ConnectionPool
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.koitharu.kotatsu.BuildConfig
import org.koitharu.kotatsu.core.network.BaseHttpClient
import org.koitharu.kotatsu.core.network.MangaHttpClient
import org.koitharu.kotatsu.core.network.imageproxy.ImageProxyInterceptor
import org.koitharu.kotatsu.core.network.proxy.ProxyProvider
import org.koitharu.kotatsu.core.parser.bundle.ActiveParsers
import org.koitharu.kotatsu.core.prefs.SourceSettings
import org.koitharu.kotatsu.parsers.MangaLoaderContext
import org.koitharu.kotatsu.parsers.model.MangaListFilter
import org.koitharu.kotatsu.parsers.model.MangaSource
import org.koitharu.kotatsu.parsers.util.await
import org.koitharu.kotatsu.reader.domain.PageLoader
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** User-initiated, sampled check of the currently active parser. No automatic mirror switching,
 * bundle updates, consent changes, or calls to the UI exception/CAPTCHA resolver.
 */
@Singleton
class SourceDiagnosticRunner @Inject constructor(
    private val loaderContext: MangaLoaderContext,
    @BaseHttpClient private val baseClient: OkHttpClient,
    @MangaHttpClient private val mangaClient: OkHttpClient,
    private val proxyProvider: ProxyProvider,
    private val imageProxy: ImageProxyInterceptor,
) {
    private val running = Mutex()

    suspend fun run(sourceName: String, onProgress: (String) -> Unit): String {
        val report = SourceDiagnosticReport(
            sourceName, BuildConfig.VERSION_NAME, "${Build.VERSION.RELEASE} API ${Build.VERSION.SDK_INT}",
        )
        if (!running.tryLock()) {
            report.record(DiagnosticStage.PARSER, "BUSY_OTHER_DIAGNOSTIC")
            report.finish("COMPLETE")
            return report.render()
        }
        try {
            val result = withTimeoutOrNull(GLOBAL_TIMEOUT) {
                inspect(sourceName, report, onProgress)
            }
            report.finish(result ?: "GLOBAL_TIMEOUT")
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            report.finish("INTERNAL_ERROR")
        } catch (_: LinkageError) {
            report.finish("INTERNAL_ERROR")
        } finally {
            running.unlock()
        }
        return report.render()
    }

    private suspend fun inspect(
        sourceName: String, report: SourceDiagnosticReport, onProgress: (String) -> Unit,
    ): String {
        val snapshot = withContext(Dispatchers.IO) { ActiveParsers.snapshot() }
        val bundle = snapshot.bundle
        report.bundleVersion = bundle.version
        report.bundleRevision = bundle.revision

        suspend fun <T : Any> stage(
            stage: DiagnosticStage, describe: (T) -> String, action: suspend () -> T,
        ): T? {
            if (ActiveParsers.generation != snapshot.number) return null
            report.record(stage, "RUNNING")
            onProgress(report.render())
            val result = try {
                val value = withTimeoutOrNull(STEP_TIMEOUT) { withContext(Dispatchers.IO) { action() } }
                report.record(stage, value?.let(describe) ?: "STEP_TIMEOUT")
                value
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                report.record(stage, diagnosticError(e))
                null
            } catch (e: LinkageError) {
                report.record(stage, diagnosticError(e))
                null
            }
            onProgress(report.render())
            return result
        }
        fun finish() = if (ActiveParsers.generation == snapshot.number) "COMPLETE" else "BUNDLE_CHANGED"

        val parser = stage(DiagnosticStage.PARSER, { "OK" }) {
            val source = requireNotNull(bundle.findSource(sourceName))
            // New instance: do not mutate the catalogue's paginator or invoke LiveMangaParser retries.
            bundle.newParser(source, loaderContext)
        } ?: return finish()

        val configuredHost = try {
            withContext(Dispatchers.IO) { diagnosticHost(parser.domain) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        report.host = configuredHost
        if (configuredHost == null) {
            report.record(DiagnosticStage.HTTPS, "INVALID_OR_UNAVAILABLE_DOMAIN")
        } else {
            stage(DiagnosticStage.HTTPS, { it }) {
                val url = HttpUrl.Builder().scheme("https").host(configuredHost).build()
                probeHttps(url)
            }
        }
        // HTTPS failures still need a native catalogue test (for example an API elsewhere).
        if (ActiveParsers.generation != snapshot.number) return finish()
        onProgress(report.render())

        val order = stage(DiagnosticStage.CATALOGUE, { result ->
            if (result.second.isEmpty()) "EMPTY COUNT=0" else "OK COUNT=${result.second.size}"
        }) {
            val sort = (parser.config as? SourceSettings)?.defaultSortOrder
                ?.takeIf { it in parser.availableSortOrders }
                ?: parser.availableSortOrders.first()
            sort to parser.getList(0, sort, MangaListFilter.EMPTY)
        } ?: return finish()
        val first = order.second
        val sort = order.first
        val sample = first.firstOrNull { it.source.name == sourceName && it.title.isNotBlank() }
        if (first.isNotEmpty()) {
            stage(DiagnosticStage.PAGINATION, { next ->
                paginationOutcome(first.map { it.id }, next.map { it.id })
            }) { parser.getList(first.size, sort, MangaListFilter.EMPTY) }
        }

        if (sample != null) {
            stage(DiagnosticStage.SEARCH, { hits ->
                if (hits.isEmpty()) "EMPTY COUNT=0"
                else "OK COUNT=${hits.size} SAMPLE_MATCH=${if (hits.any { it.id == sample.id }) 1 else 0}"
            }) {
                if (!parser.filterCapabilities.isSearchSupported) throw UnsupportedOperationException()
                parser.getList(0, sort, MangaListFilter(query = sample.title.take(100)))
            }
        }
        val options = stage(DiagnosticStage.FILTER_OPTIONS, {
            "OK TAGS=${it.availableTags.size} STATES=${it.availableStates.size} LOCALES=${it.availableLocales.size}"
        }) { parser.getFilterOptions() }

        val tag = options?.availableTags?.firstOrNull()
        val state = options?.availableStates?.firstOrNull()
        if (tag != null || state != null) {
            val filter = if (tag != null) MangaListFilter(tags = setOf(tag)) else MangaListFilter(states = setOf(requireNotNull(state)))
            stage(DiagnosticStage.FILTER_SAMPLE, {
                if (it.isEmpty()) "EMPTY COUNT=0" else "OK COUNT=${it.size}"
            }) { parser.getList(0, sort, filter) }
        }

        if (sample == null) return finish()
        val details = stage(DiagnosticStage.DETAILS, {
            if (it.id != sample.id || it.source.name != sourceName || it.title.isBlank()) "INVALID_SAMPLE"
            else "OK TAGS=${it.tags.size} AUTHORS=${it.authors.size} DESCRIPTION=${if (it.description.isNullOrBlank()) 0 else 1}"
        }) { parser.getDetails(sample) } ?: return finish()
        if (details.id != sample.id || details.source.name != sourceName || details.title.isBlank()) return finish()
        val chapters = details.chapters.orEmpty()
        report.record(DiagnosticStage.CHAPTERS, if (chapters.isEmpty()) "EMPTY COUNT=0" else "OK COUNT=${chapters.size}")
        onProgress(report.render())
        val chapter = chapters.firstOrNull { it.source.name == sourceName } ?: return finish()
        val pages = stage(DiagnosticStage.PAGES, {
            if (it.isEmpty()) "EMPTY COUNT=0" else "OK COUNT=${it.size}"
        }) { parser.getPages(chapter) } ?: return finish()
        val page = pages.firstOrNull { it.source.name == sourceName } ?: return finish()
        val pageUrl = stage(DiagnosticStage.PAGE_URL, {
            when {
                it.isBlank() -> "EMPTY"
                it.toHttpUrlOrNull() == null -> "NON_HTTP_PAGE"
                else -> "OK HTTP_ADDRESS"
            }
        }) { parser.getPageUrl(page) } ?: return finish()
        val url = pageUrl.toHttpUrlOrNull() ?: return finish()
        // Same request builder and image proxy selection as the reader. Only inspect a small prefix;
        // report no URL, response headers, bytes or decoded image.
        stage(DiagnosticStage.IMAGE, { it }) {
            probeImage(url.toString(), page.source)
        }
        return finish()
    }

    private suspend fun probeHttps(url: HttpUrl): String {
        // Same strict trust, hostname verifier, DNS and configured proxy as the base client.
        // Anonymous origin request, no cache, no automatic redirects, no TLS exception interceptor.
        val client = baseClient.newBuilder().apply {
            interceptors().clear()
            networkInterceptors().clear()
            addInterceptor(proxyProvider.configInterceptor)
            cookieJar(CookieJar.NO_COOKIES)
            authenticator(Authenticator.NONE)
            cache(null)
            connectionPool(ConnectionPool())
            followRedirects(false)
            followSslRedirects(false)
            retryOnConnectionFailure(false)
            callTimeout(15, TimeUnit.SECONDS)
        }.build()
        return try {
            client.newCall(Request.Builder().url(url).get().build()).await().use { response ->
                val cfChallenge = response.header("cf-mitigated").equals("challenge", true)
                val tls = if (response.handshake != null) "TLS_OK" else "TLS_UNKNOWN"
                "$tls HTTP=${response.code} CF_CHALLENGE=${if (cfChallenge) 1 else 0}"
            }
        } finally {
            client.connectionPool.evictAll()
        }
    }

    private suspend fun probeImage(url: String, source: MangaSource): String {
        val client = mangaClient.newBuilder().callTimeout(15, TimeUnit.SECONDS).build()
        val request = PageLoader.createPageRequest(url, source)
        return imageProxy.interceptPageRequest(request, client).use { response ->
            if (!response.isSuccessful) return@use "HTTP_${response.code}"
            val mime = response.body?.contentType()
            if (mime?.type.equals("text", true) || mime?.subtype.equals("html", true) ||
                mime?.subtype.equals("json", true) || mime?.subtype?.endsWith("+json", true) == true) {
                return@use "NON_IMAGE_RESPONSE"
            }
            val prefix = response.peekBody(64L).bytes()
            when {
                prefix.isEmpty() -> "EMPTY"
                looksLikeImage(prefix) -> "OK IMAGE_SIGNATURE HTTP=${response.code}"
                mime?.type.equals("image", true) -> "IMAGE_MIME_ONLY HTTP=${response.code}"
                else -> "UNVERIFIED_IMAGE HTTP=${response.code}"
            }
        }
    }

    private companion object {
        const val GLOBAL_TIMEOUT = 120_000L
        const val STEP_TIMEOUT = 20_000L
    }
}
