package org.koitharu.kotatsu.reader.ui.site

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderSiteFilterTest {

	@Test
	fun adNetworksAndTheirSubdomainsAreBlocked() {
		assertTrue(ReaderSiteFilter.isAdHost("googleads.g.doubleclick.net"))
		assertTrue(ReaderSiteFilter.isAdHost("pagead2.googlesyndication.com"))
		assertTrue(ReaderSiteFilter.isAdHost("a.exosrv.com"))
		assertTrue(ReaderSiteFilter.isAdHost("POPADS.NET"))
	}

	@Test
	fun siteImagesAndLookalikesAreNotBlocked() {
		assertFalse(ReaderSiteFilter.isAdHost("cdn2.mangakawaii.fr"))
		assertFalse(ReaderSiteFilter.isAdHost("scantrad-union.com"))
		assertFalse(ReaderSiteFilter.isAdHost("notdoubleclick.net"))
		assertFalse(ReaderSiteFilter.isAdHost(null))
	}

	@Test
	fun navigationStaysOnTheChaptersSite() {
		assertTrue(ReaderSiteFilter.isSameSite("www.mangakawaii.fr", "mangakawaii.fr"))
		assertTrue(ReaderSiteFilter.isSameSite("mangafire.to", "static.mangafire.to"))
		assertTrue(ReaderSiteFilter.isSameSite("www.example.co.uk", "read.example.co.uk"))
		assertFalse(ReaderSiteFilter.isSameSite("www.mangakawaii.fr", "casino-bonus.example"))
		assertFalse(ReaderSiteFilter.isSameSite("www.example.co.uk", "other.co.uk"))
		assertFalse(ReaderSiteFilter.isSameSite(null, "mangafire.to"))
	}

	@Test
	fun registrableDomainIsApproximated() {
		assertEquals("mangafire.to", ReaderSiteFilter.siteOf("a.b.mangafire.to"))
		assertEquals("example.co.uk", ReaderSiteFilter.siteOf("www.example.co.uk"))
		assertEquals("localhost", ReaderSiteFilter.siteOf("localhost"))
	}

	@Test
	fun blocksTrackersButNotChecksOrTheSite() {
		assertTrue(ReaderSiteFilter.isBlockedHost("www.googletagmanager.com"))
		assertTrue(ReaderSiteFilter.isBlockedHost("static.cloudflareinsights.com"))
		assertFalse(ReaderSiteFilter.isBlockedHost("challenges.cloudflare.com"))
		assertFalse(ReaderSiteFilter.isBlockedHost("cdn2.mangakawaii.fr"))
		assertFalse(ReaderSiteFilter.isBlockedHost("fonts.googleapis.com"))
	}

	@Test
	fun findsTheChapterOfASitePage() {
		val chapters = listOf(
			1L to "/read/giant-killing/chapter-1.00/",
			2L to "https://scantrad-union.com/read/giant-killing/chapter-2.00/",
			4L to "/manga/witchriv/4",
			42L to "/manga/witchriv/42",
		)
		assertEquals(2L, ReaderSiteFilter.chapterOf("https://scantrad-union.com/read/giant-killing/chapter-2.00/page-1/", chapters))
		assertEquals(1L, ReaderSiteFilter.chapterOf("https://scantrad-union.com/read/giant-killing/chapter-1.00/", chapters))
		assertEquals(42L, ReaderSiteFilter.chapterOf("https://www.mangakawaii.fr/manga/witchriv/42?x=1#top", chapters))
		assertEquals(4L, ReaderSiteFilter.chapterOf("https://www.mangakawaii.fr/manga/witchriv/4", chapters))
		assertNull(ReaderSiteFilter.chapterOf("https://www.mangakawaii.fr/manga/witchriv", chapters))
		assertNull(ReaderSiteFilter.chapterOf("https://www.mangakawaii.fr/", chapters))
		// Chapters named by their first page, as ScantradUnion lists them
		val paged = listOf(3L to "https://scantrad-union.com/read/giant-killing/chapter-3.00/page-1/")
		assertEquals(3L, ReaderSiteFilter.chapterOf("https://scantrad-union.com/read/giant-killing/chapter-3.00/page-7/", paged))
		assertEquals(3L, ReaderSiteFilter.chapterOf("https://scantrad-union.com/read/giant-killing/chapter-3.00/", paged))
	}
}
