package org.koitharu.kotatsu.reader.ui.site

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
}
