package org.koitharu.kotatsu.core.cache

import org.junit.Assert.*
import org.junit.Test
import org.junit.Rule
import org.junit.rules.TemporaryFolder

class CoverIndexRestorerTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val source = "MANGADEX"
    private val domain = "mangadex.org"
    private val hosts = setOf("uploads.mangadex.org")

    private val cover =
        "https://uploads.mangadex.org/covers/test.jpg"

    private val large =
        "https://uploads.mangadex.org/covers/test-large.jpg"

    @Test
    fun restoresMissingCover() {
        val result = CoverIndexRestorer.restore(
            source, source, "", null,
        ) {
            CoverIndexStore.Cover(cover, large)
        }

        assertEquals(cover, result?.url)
        assertEquals(large, result?.largeUrl)
    }

    @Test
    fun preservesExistingCover() {
        val result = CoverIndexRestorer.restore(
            source, source, cover, null,
        ) {
            error("Existing cover must not trigger lookup")
        }

        assertNull(result)
    }

    @Test
    fun rejectsDifferentSource() {
        val result = CoverIndexRestorer.restore(
            "OTHER", source, "", null,
        ) {
            error("Different source must not trigger lookup")
        }

        assertNull(result)
    }

    @Test
    fun missingEntryDoesNotChangeManga() {
        val result = CoverIndexRestorer.restore(
            source, source, "", null,
        ) {
            null
        }

        assertNull(result)
    }

    @Test
    fun preservesExistingLargeCover() {
        val result = CoverIndexRestorer.restore(
            source, source, "", large,
        ) {
            CoverIndexStore.Cover(cover, null)
        }

        assertEquals(cover, result?.url)
        assertEquals(large, result?.largeUrl)
    }

    @Test
    fun restoresFromPersistentIndex() {
        val directory = folder.newFolder("index")

        val writer = CoverIndexStore(directory)

        assertTrue(
            writer.put(
                source,
                domain,
                123L,
                cover,
                large,
                hosts,
            )
        )

        val reader = CoverIndexStore(directory)

        val result = CoverIndexRestorer.restore(
            source, source, "", null,
        ) {
            reader.get(
                source,
                domain,
                123L,
                hosts,
            )
        }

        assertEquals(cover, result?.url)
        assertEquals(large, result?.largeUrl)
    }
}