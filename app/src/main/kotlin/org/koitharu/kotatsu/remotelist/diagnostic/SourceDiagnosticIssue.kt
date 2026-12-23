package org.koitharu.kotatsu.remotelist.diagnostic

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl

private const val NEW_ISSUE_URL = "https://github.com/Dofsan-creator/yomea-android/issues/new"

/** GitHub refuses addresses past about 8 KB. The report is far below; the reader has it copied in any case. */
private const val MAX_BODY_LENGTH = 4_000

/**
 * The form of a new issue with the report filled in. Nothing is sent: the reader reads it on GitHub, and is the one
 * who publishes it.
 *
 * @param report what [SourceDiagnosticReport.render] wrote, which carries only codes, counts and a host
 */
internal fun diagnosticIssueUrl(report: String): HttpUrl {
	val source = report.lineSequence().firstOrNull { it.startsWith("SOURCE=") }?.removePrefix("SOURCE=") ?: "UNKNOWN"
	val host = report.lineSequence().firstOrNull { it.startsWith("HOST=") }?.removePrefix("HOST=") ?: "UNKNOWN"
	return NEW_ISSUE_URL.toHttpUrl().newBuilder()
		.addQueryParameter("title", "[Source] $source ($host)")
		.addQueryParameter("body", "```text\n" + report.trim().take(MAX_BODY_LENGTH) + "\n```\n")
		.build()
}
