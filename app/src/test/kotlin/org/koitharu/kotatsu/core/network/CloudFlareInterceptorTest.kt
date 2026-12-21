package org.koitharu.kotatsu.core.network

import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.Assert.assertEquals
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
}
