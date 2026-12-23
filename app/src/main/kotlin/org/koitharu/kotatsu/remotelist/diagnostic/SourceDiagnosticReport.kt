package org.koitharu.kotatsu.remotelist.diagnostic

import android.os.Build
import coil3.network.HttpException
import org.jsoup.HttpStatusException
import org.koitharu.kotatsu.core.exceptions.CloudFlareBlockedException
import org.koitharu.kotatsu.core.exceptions.CloudFlareProtectedException
import org.koitharu.kotatsu.core.exceptions.InteractiveActionRequiredException
import org.koitharu.kotatsu.core.exceptions.ProxyConfigException
import org.koitharu.kotatsu.core.exceptions.SourceCleartextBlockedException
import org.koitharu.kotatsu.core.exceptions.SourceCleartextConsentException
import org.koitharu.kotatsu.core.exceptions.SourceExpiredTlsConsentException
import org.koitharu.kotatsu.core.exceptions.SourceExpiredTlsRejectedException
import org.koitharu.kotatsu.parsers.exception.AuthRequiredException
import org.koitharu.kotatsu.parsers.exception.ContentUnavailableException
import org.koitharu.kotatsu.parsers.exception.NotFoundException
import org.koitharu.kotatsu.parsers.exception.ParseException
import org.koitharu.kotatsu.parsers.exception.TooManyRequestExceptions
import java.io.IOException
import java.net.ConnectException
import java.net.IDN
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.cert.CertPathValidatorException
import java.security.cert.CertificateExpiredException
import java.security.cert.CertificateNotYetValidException
import javax.net.ssl.SSLException

internal enum class DiagnosticStage {
    PARSER, HTTPS, CATALOGUE, PAGINATION, SEARCH, FILTER_OPTIONS, FILTER_SAMPLE,
    DETAILS, CHAPTERS, PAGES, PAGE_URL, IMAGE
}

internal enum class DiagnosticResult { SUCCESS, FAILURE, EMPTY, NOT_TESTED }

/** What the code of a stage means for someone who does not know the codes. */
internal fun diagnosticResult(outcome: String?): DiagnosticResult = when {
    outcome == null || outcome == "RUNNING" || outcome == "NOT_COMPLETED" || outcome == "UNSUPPORTED" ||
        outcome == "NON_HTTP_PAGE" || // a page of text, or drawn by the app: there is no address to try
        outcome.startsWith("BUSY") -> DiagnosticResult.NOT_TESTED
    outcome.startsWith("EMPTY") -> DiagnosticResult.EMPTY
    outcome == "OK" || outcome.startsWith("OK ") || outcome.startsWith("IMAGE_MIME_ONLY") -> DiagnosticResult.SUCCESS
    outcome.startsWith("TLS_") && Regex(" HTTP=[23][0-9]{2} CF_CHALLENGE=0").containsMatchIn(outcome) ->
        DiagnosticResult.SUCCESS
    else -> DiagnosticResult.FAILURE
}

/** Only fixed diagnostic codes, counts, a validated host and bundle identity leave the runner.
 * Never serialize a Throwable, headers, query, manga title, response body or an arbitrary URL.
 */
internal class SourceDiagnosticReport(sourceName: String, version: String, android: String = "") {
    private val source = safeDiagnosticToken(sourceName)
    private val app = safeDiagnosticToken(version)
    private val system = android.takeIf { it.matches(Regex("[A-Za-z0-9_. -]{1,40}")) } ?: "UNKNOWN"
    var host: String? = null
        set(value) { field = value?.let(::diagnosticHost) }
    var bundleVersion: Long? = null
    var bundleRevision: String? = null
        set(value) { field = value?.takeIf { it.matches(Regex("[a-fA-F0-9]{7,64}")) } }
    private val lines = linkedMapOf<DiagnosticStage, String>()
    var finished = false
        private set
    private var end = "IN_PROGRESS"

    fun record(stage: DiagnosticStage, outcome: String) {
        // Only technical data assembled by this module; reject all unexpected punctuation.
        lines[stage] = outcome.takeIf { it.length <= 200 && it.matches(Regex("[A-Z0-9_ =;.-]+")) }
            ?: "REDACTED"
    }

    fun finish(reason: String) {
        end = when (reason) {
            "COMPLETE", "GLOBAL_TIMEOUT", "BUNDLE_CHANGED", "CANCELLED", "INTERNAL_ERROR" -> reason
            else -> "INTERNAL_ERROR"
        }
        finished = true
        for (stage in lines.keys.toList()) {
            if (lines[stage] == "RUNNING") lines[stage] = "NOT_COMPLETED"
        }
    }

    fun render(): String = buildString {
        appendLine("YOMEA SOURCE DIAGNOSTIC v1")
        appendLine("EDITION=YOMEA")
        appendLine("APP=$app")
        appendLine("ANDROID=$system")
        appendLine("SOURCE=$source")
        appendLine("HOST=${host ?: "UNKNOWN"}")
        appendLine("PARSERS_VERSION=${bundleVersion ?: "UNKNOWN"}")
        appendLine("PARSERS_REVISION=${bundleRevision ?: "UNKNOWN"}")
        appendLine("STATUS=$end")
        for (stage in DiagnosticStage.entries) {
            appendLine("${stage.name}: ${lines[stage] ?: if (finished) "NOT_TESTED" else "PENDING"}")
        }
        if (finished) {
            val results = DiagnosticStage.entries.groupBy { diagnosticResult(lines[it]) }
            for (result in DiagnosticResult.entries) {
                appendLine("$result: ${results[result]?.joinToString(" ") ?: "NONE"}")
            }
        }
        appendLine("SAMPLE_ONLY; NO FULL READER OR DECODE TEST")
        appendLine("PARSER_REQUESTS_USE_NORMAL_NETWORK_AND_MAY_BE_CACHED")
    }
}

private fun safeDiagnosticToken(value: String): String =
    value.takeIf { it.matches(Regex("[A-Za-z0-9_.-]{1,80}")) } ?: "REDACTED"

internal fun diagnosticHost(value: String): String? {
    val host = try { IDN.toASCII(value.trim()).lowercase(java.util.Locale.ROOT) }
    catch (_: IllegalArgumentException) { return null }
    return host.takeIf {
        it.length <= 253 && it.split('.').size >= 2 &&
            it.split('.').all { label ->
                label.matches(Regex("[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?"))
            }
    }
}

internal fun diagnosticError(error: Throwable): String {
    val chain = generateSequence(error) { it.cause?.takeIf { cause -> cause !== it } }.take(16).toList()
    // Specific typed errors outrank generic outer IOException wrappers.
    val known = chain.firstNotNullOfOrNull { e ->
        when (e) {
            is SourceExpiredTlsConsentException -> "TLS_EXPIRED_CONSENT_REQUIRED"
            is SourceExpiredTlsRejectedException -> "TLS_EXCEPTION_REJECTED"
            is SourceCleartextConsentException -> "HTTP_CONSENT_REQUIRED"
            is SourceCleartextBlockedException -> "HTTP_BLOCKED"
            is CloudFlareProtectedException -> "CLOUDFLARE_CHALLENGE"
            is CloudFlareBlockedException -> "CLOUDFLARE_BLOCKED"
            is InteractiveActionRequiredException -> "INTERACTIVE_ACTION_REQUIRED"
            is AuthRequiredException -> "AUTH_REQUIRED"
            is ProxyConfigException -> "PROXY_CONFIGURATION"
            is CertificateExpiredException -> "TLS_EXPIRED"
            is CertificateNotYetValidException -> "TLS_NOT_YET_VALID"
            is CertPathValidatorException -> if (Build.VERSION.SDK_INT < 24) "TLS_CERTIFICATE_REJECTED" else when (e.reason) {
                CertPathValidatorException.BasicReason.EXPIRED -> "TLS_EXPIRED"
                CertPathValidatorException.BasicReason.NOT_YET_VALID -> "TLS_NOT_YET_VALID"
                CertPathValidatorException.BasicReason.REVOKED -> "TLS_REVOKED"
                else -> "TLS_CERTIFICATE_REJECTED"
            }
            is HttpStatusException -> "HTTP_${e.statusCode}"
            is HttpException -> "HTTP_${e.response.code}"
            is NotFoundException -> "NOT_FOUND"
            is TooManyRequestExceptions -> "RATE_LIMIT"
            is ContentUnavailableException -> "CONTENT_UNAVAILABLE"
            is UnknownHostException -> "DNS_OR_PROXY_HOST_FAILURE"
            is SocketTimeoutException -> "NETWORK_TIMEOUT"
            is ConnectException, is NoRouteToHostException -> "CONNECTION_FAILED"
            is UnsupportedOperationException -> "UNSUPPORTED"
            is LinkageError -> "PARSER_LINKAGE_ERROR"
            else -> null
        }
    }
    return known ?: when {
        chain.any { it is SSLException } -> "TLS_REJECTED"
        chain.any { it is ParseException } -> "PARSE_ERROR"
        chain.any { it is IOException } -> "IO_ERROR"
        else -> "PARSER_OR_APP_ERROR"
    }
}

internal fun paginationOutcome(first: List<Long>, next: List<Long>): String {
    val distinct = next.toSet()
    val known = first.toHashSet()
    val fresh = distinct.count { it !in known }
    return when {
        next.isEmpty() -> "EMPTY_OR_END COUNT=0"
        fresh == 0 -> "REPEATED_PAGE COUNT=${next.size}"
        else -> "OK COUNT=${next.size} NEW=$fresh"
    }
}

internal fun looksLikeImage(bytes: ByteArray): Boolean {
    fun starts(vararg wanted: Int) = bytes.size >= wanted.size &&
        wanted.indices.all { (bytes[it].toInt() and 0xff) == wanted[it] }
    fun ascii(offset: Int, length: Int): String =
        if (bytes.size >= offset + length) String(bytes, offset, length, Charsets.US_ASCII) else ""
    return starts(0xff, 0xd8, 0xff) ||
        starts(0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a) ||
        ascii(0, 6) in setOf("GIF87a", "GIF89a") ||
        (ascii(0, 4) == "RIFF" && ascii(8, 4) == "WEBP") ||
        (ascii(4, 4) == "ftyp" && ascii(8, 4) in setOf("avif", "avis", "heic", "heix")) ||
        starts(0xff, 0x0a) || starts(0x00, 0x00, 0x00, 0x0c, 0x4a, 0x58, 0x4c, 0x20) ||
        ascii(0, 2) == "BM"
}
