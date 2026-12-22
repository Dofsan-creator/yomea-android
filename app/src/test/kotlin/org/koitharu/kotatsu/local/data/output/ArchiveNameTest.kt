package org.koitharu.kotatsu.local.data.output

import org.junit.Assert.assertEquals
import org.junit.Test
import org.koitharu.kotatsu.core.cache.CatalogueTestFixture

class ArchiveNameTest {

	@Test
	fun usableTitlesKeepTheirName() {
		assertEquals("Dear_Missing_Star", LocalMangaOutput.archiveBaseName(CatalogueTestFixture.manga("Dear Missing Star")))
		// Unchanged, so archives saved by earlier versions are found again
		assertEquals("Title_", LocalMangaOutput.archiveBaseName(CatalogueTestFixture.manga("Title!")))
	}

	@Test
	fun aTitleWithNothingUsableIsNamedFromTheAddress() {
		assertEquals("123", LocalMangaOutput.archiveBaseName(CatalogueTestFixture.manga("")))
		assertEquals("123", LocalMangaOutput.archiveBaseName(CatalogueTestFixture.manga("!!!")))
	}
}
