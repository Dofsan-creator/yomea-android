package org.koitharu.kotatsu.remotelist.diagnostic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SourceDiagnosticIssueTest {

	private fun report(fill: SourceDiagnosticReport.() -> Unit = {}) =
		SourceDiagnosticReport("SCANMANGA", "0.2.9", "14 API 34").apply {
			host = "www.scan-manga.com"
			fill()
			finish("COMPLETE")
		}.render()

	@Test
	fun opensTheFormOfTheProjectWithTheReport() {
		val text = report { record(DiagnosticStage.CATALOGUE, "OK COUNT=20") }
		val url = diagnosticIssueUrl(text)
		assertEquals("https", url.scheme)
		assertEquals("github.com", url.host)
		assertEquals("/Dofsan-creator/yomea-android/issues/new", url.encodedPath)
		assertEquals("[Source] SCANMANGA (www.scan-manga.com)", url.queryParameter("title"))
		assertTrue(url.queryParameter("body")!!.contains("CATALOGUE: OK COUNT=20"))
		assertTrue(url.toString().length < 8_000)
	}

	@Test
	fun tellsTheEditionAndTheVersions() {
		val text = report()
		assertTrue(text.contains("EDITION=YOMEA"))
		assertTrue(text.contains("APP=0.2.9"))
		assertTrue(text.contains("ANDROID=14 API 34"))
	}

	@Test
	fun tellsSuccessFailureEmptyAndNotTestedApart() {
		val text = report {
			record(DiagnosticStage.PARSER, "OK")
			record(DiagnosticStage.HTTPS, "TLS_OK HTTP=403 CF_CHALLENGE=1")
			record(DiagnosticStage.CATALOGUE, "EMPTY COUNT=0")
			record(DiagnosticStage.SEARCH, "UNSUPPORTED")
		}
		assertTrue(text.contains("SUCCESS: PARSER\n"))
		assertTrue(text.contains("FAILURE: HTTPS\n"))
		assertTrue(text.contains("EMPTY: CATALOGUE\n"))
		assertTrue(text.contains("NOT_TESTED: PAGINATION SEARCH"))
	}

	@Test
	fun networkErrorIsAFailure() {
		assertEquals(DiagnosticResult.FAILURE, diagnosticResult("DNS_OR_PROXY_HOST_FAILURE"))
		assertEquals(DiagnosticResult.FAILURE, diagnosticResult("STEP_TIMEOUT"))
		assertEquals(DiagnosticResult.SUCCESS, diagnosticResult("TLS_OK HTTP=301 CF_CHALLENGE=0"))
		assertEquals(DiagnosticResult.NOT_TESTED, diagnosticResult(null))
		assertEquals(DiagnosticResult.NOT_TESTED, diagnosticResult("NON_HTTP_PAGE"))
	}

	@Test
	fun unexpectedTextNeverReachesTheForm() {
		val text = report {
			host = "user:password@site.example"
			record(DiagnosticStage.PAGE_URL, "https://example.org/?token=secret")
		}
		val url = diagnosticIssueUrl(text).toString()
		assertFalse(url.contains("password"))
		assertFalse(url.contains("secret"))
		assertFalse(url.contains("example.org"))
	}
}
