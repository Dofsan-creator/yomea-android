package org.koitharu.kotatsu.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URI

class MangaLinksTest {

	private val host = "dofsan-creator.github.io"

	@Test
	fun `a shared link gives back what it was made from`() {
		val title = "Pepper&Carrot #1 : 100 % été + 漫画"
		val url = "/fr/webcomic/ep01?a=1&b=2#top"
		val link = URI(MangaLinks.build(host, "PEPPER_CARROT_FR", title, url))
		assertEquals(host, link.host)
		assertEquals(MangaLinks.PAGE_PATH, link.path)
		assertEquals(
			mapOf("source" to "PEPPER_CARROT_FR", "name" to title, "url" to url),
			MangaLinks.parameters(link.rawQuery, link.rawFragment),
		)
	}

	@Test
	fun `what is shared is never sent to the site`() {
		assertEquals(null, URI(MangaLinks.build(host, "A", "Titre", "/x")).rawQuery)
	}

	@Test
	fun `links from Yomea and Kotatsu are recognised`() {
		assertTrue(MangaLinks.isAppLink("yomea", "manga", "", host))
		assertTrue(MangaLinks.isAppLink("kotatsu", "manga", "", host))
		assertTrue(MangaLinks.isAppLink("https", "kotatsu.app", "/manga", host))
		assertTrue(MangaLinks.isAppLink("https", host, MangaLinks.PAGE_PATH, host))
		assertTrue(MangaLinks.hasAppScheme("yomea://manga?id=1"))
		assertTrue(MangaLinks.hasAppScheme("KOTATSU://manga?id=1"))
	}

	@Test
	fun `other links are left to the sources`() {
		assertFalse(MangaLinks.isAppLink("https", host, "/yomea-android/", host))
		assertFalse(MangaLinks.isAppLink("https", "www.peppercarrot.com", "/manga", host))
		assertFalse(MangaLinks.hasAppScheme("https://example.org"))
		assertFalse(MangaLinks.hasAppScheme("yomea"))
	}

	@Test
	fun `an old link with a query is read`() {
		val old = URI("https://kotatsu.app/manga?source=MANGADEX&name=A%20B&url=c+d")
		assertEquals(
			mapOf("source" to "MANGADEX", "name" to "A B", "url" to "c d"),
			MangaLinks.parameters(old.rawQuery, old.rawFragment),
		)
	}
}
