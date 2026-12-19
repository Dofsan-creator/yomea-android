package org.koitharu.kotatsu.remotelist.diagnostic

import org.jsoup.HttpStatusException
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException
import java.net.UnknownHostException
import java.net.SocketTimeoutException
import java.security.cert.CertificateExpiredException
import javax.net.ssl.SSLHandshakeException

class SourceDiagnosticReportTest {
    @Test
    fun hostAcceptsPublicDomainOnlyAsAnAddress() {
        assertEquals("www.scan-manga.com", diagnosticHost(" WWW.Scan-Manga.COM "))
        assertNull(diagnosticHost("https://site.example/path?token=private"))
        assertNull(diagnosticHost("user:password@site.example"))
        assertNull(diagnosticHost("site.example\nCOOKIE"))
    }

    @Test
    fun sourceAndBundleFieldsDoNotExposeArbitraryText() {
        val report = SourceDiagnosticReport("source?secret=abc", "0.2.7")
        report.host = "private@site.example"
        report.bundleRevision = "https://example.org/token"
        val output = report.render()
        assertTrue(output.contains("SOURCE=REDACTED"))
        assertTrue(output.contains("HOST=UNKNOWN"))
        assertTrue(output.contains("PARSERS_REVISION=UNKNOWN"))
        assertFalse(output.contains("secret"))
        assertFalse(output.contains("token"))
    }

    @Test
    fun failureMessagesAreNeverCopied() {
        val error = IOException("Authorization: Bearer secret", HttpStatusException("cookie=secret", 403, "https://example.org/?token=secret"))
        val report = SourceDiagnosticReport("SCANMANGA", "0.2.7")
        report.record(DiagnosticStage.CATALOGUE, diagnosticError(error))
        assertTrue(report.render().contains("HTTP_403"))
        assertFalse(report.render().contains("secret"))
        assertFalse(report.render().contains("https://"))
    }

    @Test
    fun rejectsRawUrlAsOutcome() {
        val report = SourceDiagnosticReport("SCANMANGA", "0.2.7")
        report.record(DiagnosticStage.PAGE_URL, "https://example.org/?token=secret")
        assertTrue(report.render().contains("PAGE_URL: REDACTED"))
    }

    @Test
    fun classifiesTlsExpiryThroughWrapper() {
        val ssl = SSLHandshakeException("private").apply { initCause(CertificateExpiredException("private")) }
        assertEquals("TLS_EXPIRED", diagnosticError(IOException("private", ssl)))
    }

    @Test
    fun doesNotLabelEveryTlsRejectionAsExpiry() {
        assertEquals("TLS_REJECTED", diagnosticError(SSLHandshakeException("other TLS error")))
    }

    @Test
    fun classifiesDnsTimeoutAndGenericIo() {
        assertEquals("DNS_OR_PROXY_HOST_FAILURE", diagnosticError(IOException(UnknownHostException("private"))))
        assertEquals("NETWORK_TIMEOUT", diagnosticError(SocketTimeoutException("private")))
        assertEquals("IO_ERROR", diagnosticError(IOException("private")))
    }

    @Test
    fun paginationDistinguishesNewRepeatedAndEnd() {
        assertEquals("OK COUNT=3 NEW=1", paginationOutcome(listOf(1, 2), listOf(2, 3, 3)))
        assertEquals("REPEATED_PAGE COUNT=2", paginationOutcome(listOf(1, 2), listOf(2, 1)))
        assertEquals("EMPTY_OR_END COUNT=0", paginationOutcome(listOf(1), emptyList()))
    }

    @Test
    fun imagePrefixCheckRejectsHtmlAndAcceptsCommonFormats() {
        assertFalse(looksLikeImage("<html>challenge".toByteArray()))
        assertFalse(looksLikeImage(byteArrayOf()))
        assertTrue(looksLikeImage("GIF89a".toByteArray()))
        assertTrue(looksLikeImage("RIFF0000WEBP".toByteArray()))
        assertTrue(looksLikeImage(byteArrayOf(0xff.toByte(), 0xd8.toByte(), 0xff.toByte())))
    }

    @Test
    fun incompleteStagesAreNotReportedAsSuccess() {
        val report = SourceDiagnosticReport("SCANMANGA", "0.2.7")
        report.record(DiagnosticStage.CATALOGUE, "RUNNING")
        report.finish("GLOBAL_TIMEOUT")
        assertTrue(report.render().contains("STATUS=GLOBAL_TIMEOUT"))
        assertTrue(report.render().contains("CATALOGUE: NOT_COMPLETED"))
        assertTrue(report.render().contains("IMAGE: NOT_TESTED"))
    }
}
