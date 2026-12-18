package org.koitharu.kotatsu.core.network

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import java.util.Locale

/** Parser identity plus its exact, configured host, not a registrable domain or wildcard. */
internal data class SourceRequestOrigin(val sourceName: String, val host: String)

internal fun sourceRequestOrigin(sourceName: String, configuredDomain: String): SourceRequestOrigin? {
	val url = "http://${configuredDomain}/".toHttpUrlOrNull() ?: return null
	if (url.port != 80 || url.username.isNotEmpty() || url.password.isNotEmpty() ||
		url.encodedPath != "/" || url.query != null || url.fragment != null
	) return null
	return SourceRequestOrigin(sourceName, url.host)
}

internal enum class CleartextDecision { SECURE, ALLOWED, CONSENT_REQUIRED, BLOCKED }

internal fun evaluateCleartextRequest(
	request: Request,
	origin: SourceRequestOrigin?,
	approvedHost: String?,
): CleartextDecision {
	if (request.url.isHttps) return CleartextDecision.SECURE
	if (origin == null || request.url.host != origin.host || request.url.port != 80 ||
		request.url.username.isNotEmpty() || request.url.password.isNotEmpty() ||
		request.body != null || request.method !in setOf("GET", "HEAD") ||
		request.header("Proxy-Authorization") != null ||
		request.url.queryParameterNames.any { it.lowercase(Locale.ROOT) in PRIVATE_QUERY_KEYS }
	) return CleartextDecision.BLOCKED
	return if (approvedHost == origin.host) CleartextDecision.ALLOWED else CleartextDecision.CONSENT_REQUIRED
}

/** Anonymous public reading only. Discard parser-provided credential and custom headers. */
internal fun anonymousCleartextRequest(request: Request): Request {
	val builder = request.newBuilder()
	for (name in request.headers.names()) {
		if (name.lowercase(Locale.ROOT) !in PUBLIC_HEADERS) builder.removeHeader(name)
	}
	return builder
		.header("Host", request.url.host)
		.header("Cache-Control", "no-cache, no-store")
		.build()
}

private val PRIVATE_QUERY_KEYS = setOf(
	"password", "passwd", "pass", "pwd", "token", "access_token", "refresh_token",
	"auth", "authorization", "api_key", "apikey", "session", "sessionid", "secret",
)

private val PUBLIC_HEADERS = setOf(
	"accept", "accept-language", "accept-encoding", "user-agent", "range", "connection", "host",
)
