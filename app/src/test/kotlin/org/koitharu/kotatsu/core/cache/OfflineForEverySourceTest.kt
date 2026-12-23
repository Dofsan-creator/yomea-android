package org.koitharu.kotatsu.core.cache

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.koitharu.kotatsu.parsers.model.MangaChapter

/** 0.2.8: catalogues and titles are kept for every source nobody is logged in on. */
class OfflineForEverySourceTest {

	@get:Rule
	val folder = TemporaryFolder()

	private val source = CatalogueTestFixture.SOURCE
	private val manga = CatalogueTestFixture.manga()

	private fun chapter(id: Long, url: String = "/chapter/$id") = MangaChapter(
		id = id, title = "Chapter $id", number = id.toFloat(), volume = 1, url = url,
		scanlator = "Team", uploadDate = 42L, branch = "FR", source = manga.source,
	)

	private fun manager(clock: () -> Long = { 1000L }) =
		CatalogueCacheManager(CatalogueDiskStore(directory = folder.newFolder(), clock = clock))

	@Test
	fun cookiesOfALoginSourceArePublicOnlyWhenNobodyIsLoggedIn() {
		assertFalse(CatalogueEligibility.cookiesMakeSessionPrivate(true, true, isConfirmedAnonymous = true))
		assertTrue(CatalogueEligibility.cookiesMakeSessionPrivate(true, true, isConfirmedAnonymous = false))
	}

	@Test
	fun headersThatOnlyDescribeTheRequestAreAccepted() {
		assertTrue(CatalogueEligibility.publicSession(false, false, setOf("X-Requested-With", "Sec-Fetch-Mode")))
		assertFalse(CatalogueEligibility.publicSession(false, false, setOf("Cookie")))
		assertFalse(CatalogueEligibility.publicSession(false, false, setOf("X-App-Secret")))
	}

	@Test
	fun aTitleToldByAParameterIsKeptAndAPrivateOneIsNot() {
		assertTrue(CatalogueCodec.isSafePersistentUrl("https://example.org/list?title_no=12&page=2"))
		for (name in listOf("access_token", "PHPSESSID", "sig", "X-Amz-Signature", "expires", "api_key")) {
			assertFalse(name, CatalogueCodec.isSafePersistentUrl("https://example.org/a?id=1&$name=x"))
		}
	}

	@Test
	fun oneUnusualAddressDoesNotCostTheOthersTheirCopy() {
		val payload = CatalogueCodec.encode(listOf(manga, manga.copy(id = 2L, url = "/a?token=x")))
		assertEquals(listOf(manga.id), CatalogueCodec.decode(payload, source)?.map { it.id })
	}

	@Test
	fun aCoverMarkedForItsParserIsKept() {
		val marked = manga.copy(coverUrl = "https://example.org/cover.jpg#cover")
		val decoded = CatalogueCodec.decode(CatalogueCodec.encode(listOf(marked)), source)
		assertEquals(marked.coverUrl, decoded?.single()?.coverUrl)
	}

	@Test
	fun aTitleComesBackWithItsDescriptionAndChapters() = runBlocking {
		val manager = manager()
		val details = manga.copy(description = "Text", chapters = listOf(chapter(1), chapter(2)))
		assertTrue(manager.saveDetails(details))
		val saved = manager.loadDetails(source, manga.id)
		assertEquals("Text", saved?.description)
		assertEquals(details.chapters, saved?.chapters)
		assertNull(manager.loadDetails("OTHER", manga.id))
		assertNull(manager.loadDetails(source, 999L))
	}

	@Test
	fun aTitleWithoutChaptersOrWithAPrivateAddressIsNotKept() = runBlocking {
		val manager = manager()
		assertFalse(manager.saveDetails(manga))
		assertFalse(manager.saveDetails(manga.copy(chapters = listOf(chapter(1), chapter(2, "/c?session=x")))))
		assertNull(manager.loadDetails(source, manga.id))
	}

	@Test
	fun aTitleIsKeptThirtyDays() = runBlocking {
		var now = 1000L
		val manager = manager { now }
		manager.saveDetails(manga.copy(chapters = listOf(chapter(1))))
		now += 29L * 24 * 60 * 60 * 1000
		assertNotNull(manager.loadDetails(source, manga.id))
		now += 2L * 24 * 60 * 60 * 1000
		assertNull(manager.loadDetails(source, manga.id))
	}

	@Test
	fun clearingTheCataloguesClearsTheTitles() = runBlocking {
		val manager = manager()
		manager.saveDetails(manga.copy(chapters = listOf(chapter(1))))
		manager.clear()
		assertNull(manager.loadDetails(source, manga.id))
	}
}
