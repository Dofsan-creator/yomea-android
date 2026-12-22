package org.koitharu.kotatsu.core.network

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudFlareInterceptorTest {

	@Test
	fun getRequestResolvesOnItsOwnUrl() {
		val request = Request.Builder().url("https://hentaizone.xyz/manga/test/").build()
		assertEquals("https://hentaizone.xyz/manga/test/", CloudFlareInterceptor.resolvableUrl(request))
	}

	@Test
	fun challengedPostResolvesOnSameHostReferer() {
		val request = Request.Builder()
			.url("https://hentaizone.xyz/manga/test/ajax/chapters/")
			.header("Referer", "https://hentaizone.xyz/manga/test/")
			.post(ByteArray(0).toRequestBody())
			.build()
		assertEquals("https://hentaizone.xyz/manga/test/", CloudFlareInterceptor.resolvableUrl(request))
	}

	@Test
	fun challengedPostWithoutUsableRefererResolvesOnSiteRoot() {
		val foreign = Request.Builder()
			.url("https://hentaizone.xyz/wp-admin/admin-ajax.php?x=1")
			.header("Referer", "https://elsewhere.example/page")
			.post(ByteArray(0).toRequestBody())
			.build()
		assertEquals("https://hentaizone.xyz/", CloudFlareInterceptor.resolvableUrl(foreign))
		val bare = foreign.newBuilder().removeHeader("Referer").build()
		assertEquals("https://hentaizone.xyz/", CloudFlareInterceptor.resolvableUrl(bare))
	}

	@Test
	fun challengedApiCallResolvesOnAPageOfTheSite() {
		val api = Request.Builder().url("https://mangamoins.com/api/v1/mangas?page=1").build()
		assertEquals("https://mangamoins.com/", CloudFlareInterceptor.resolvableUrl(api))
		val fromPage = api.newBuilder().header("Referer", "https://mangamoins.com/manga/one_piece").build()
		assertEquals("https://mangamoins.com/manga/one_piece", CloudFlareInterceptor.resolvableUrl(fromPage))
		val title = Request.Builder().url("https://example.com/manga/api").build()
		assertEquals("https://example.com/manga/api", CloudFlareInterceptor.resolvableUrl(title))
	}

	private fun response(code: Int, body: String, vararg headers: Pair<String, String>): Response {
		val builder = Response.Builder()
			.request(Request.Builder().url("https://toomics.com/fr").build())
			.protocol(Protocol.HTTP_2)
			.code(code)
			.message("")
			.body(body.toResponseBody("text/html; charset=UTF-8".toMediaType()))
		headers.forEach { (k, v) -> builder.header(k, v) }
		return builder.build()
	}

	@Test
	fun challengeMarkedByCloudflareIsRecognisedWhateverTheStatus() {
		assertTrue(CloudFlareInterceptor.isChallengeServedAsPage(response(200, "", "cf-mitigated" to "challenge")))
	}

	@Test
	fun challengePageServedWithOkIsRecognised() {
		val page = "<html><head><title>Just a moment...</title></head><body>" +
			"<script src=\"/cdn-cgi/challenge-platform/h/b/orchestrate/chl_page/v1\"></script></body></html>"
		assertTrue(
			CloudFlareInterceptor.isChallengeServedAsPage(
				response(200, page, "Server" to "cloudflare", "Content-Type" to "text/html; charset=UTF-8"),
			),
		)
	}

	@Test
	fun ordinaryPagesAreNotChallenges() {
		val page = "<html><head><title>Just a moment...</title></head><body>A story title</body></html>"
		assertFalse(
			CloudFlareInterceptor.isChallengeServedAsPage(
				response(200, page, "Server" to "cloudflare", "Content-Type" to "text/html"),
			),
		)
		assertFalse(
			CloudFlareInterceptor.isChallengeServedAsPage(
				response(200, "<html>catalogue</html>", "Server" to "nginx", "Content-Type" to "text/html"),
			),
		)
	}
}
