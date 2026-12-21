package org.koitharu.kotatsu.core.cache

import java.io.IOException
import java.net.UnknownHostException
import java.net.SocketTimeoutException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.koitharu.kotatsu.parsers.model.MangaListFilter
import org.koitharu.kotatsu.parsers.model.MangaTag
import org.koitharu.kotatsu.parsers.model.SortOrder

class CatalogueIsolationTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val source = CatalogueTestFixture.SOURCE
    private var now = 1000L

    private fun store() = CatalogueDiskStore(
        directory = folder.newFolder(),
        ttlMillis = 500L,
        clock = { now },
    )

    private fun key(
        filter: MangaListFilter = MangaListFilter(),
    ) = CatalogueCacheKey.create(
        source = source,
        parserRevision = "revision1",
        domain = "example.org",
        configurationFingerprint = "anonymous",
        offset = 0,
        order = SortOrder.ALPHABETICAL,
        filter = filter,
    )

    private fun tag(title: String, id: String) =
        MangaTag(
            title,
            id,
            CatalogueTestFixture.manga().source,
        )

    @Test
    fun isolatesSearchQueries() {
        assertNotEquals(
            key(MangaListFilter(query = "One Piece")),
            key(MangaListFilter(query = "Naruto")),
        )
    }

    @Test
    fun isolatesSearchFromUnfilteredCatalogue() {
        assertNotEquals(
            key(),
            key(MangaListFilter(query = "One Piece")),
        )
    }

    @Test
    fun isolatesDifferentGenres() {
        assertNotEquals(
            key(MangaListFilter(
                tags = setOf(tag("Action", "action"))
            )),
            key(MangaListFilter(
                tags = setOf(tag("Romance", "romance"))
            )),
        )
    }

    @Test
    fun tagOrderDoesNotChangeKey() {
        val action = tag("Action", "action")
        val romance = tag("Romance", "romance")

        assertEquals(
            key(MangaListFilter(
                tags = linkedSetOf(action, romance)
            )),
            key(MangaListFilter(
                tags = linkedSetOf(romance, action)
            )),
        )
    }

    @Test
    fun includedAndExcludedTagsAreIsolated() {
        val action = tag("Action", "action")

        assertNotEquals(
            key(MangaListFilter(
                tags = setOf(action)
            )),
            key(MangaListFilter(
                tagsExclude = setOf(action)
            )),
        )
    }

    @Test
    fun isolatesCombinedFilters() {
        val action = tag("Action", "action")

        assertNotEquals(
            key(MangaListFilter(
                query = "One Piece",
                tags = setOf(action),
            )),
            key(MangaListFilter(
                query = "Naruto",
                tags = setOf(action),
            )),
        )
    }

    @Test
    fun isolatesYearFilters() {
        assertNotEquals(
            key(MangaListFilter(year = 2025)),
            key(MangaListFilter(year = 2026)),
        )
    }

    @Test
    fun isolatesAuthorFilters() {
        assertNotEquals(
            key(MangaListFilter(author = "Author A")),
            key(MangaListFilter(author = "Author B")),
        )
    }

    @Test
    fun forcedRefreshDoesNotHideDnsFailure() {
        runBlocking {
            val disk = store()
            val manager = CatalogueCacheManager(disk)

            manager.load("key", source, isCurrent = { true }) {
                listOf(CatalogueTestFixture.manga())
            }

            try {
                manager.load(
                    "key", source,
                    forceRefresh = true,
                    allowOfflineFallback = true,
                    isCurrent = { true },
                ) {
                    throw UnknownHostException("Offline")
                }

                fail("Forced refresh must propagate DNS failure")
            } catch (_: UnknownHostException) {
                // Expected.
            }

            assertNotNull(disk.get("key"))
        }
    }

    @Test
    fun timeoutIsNotHiddenByStaleCache() {
        runBlocking {
            val manager = CatalogueCacheManager(store())

            manager.load("key", source, isCurrent = { true }) {
                listOf(CatalogueTestFixture.manga())
            }

            now += 500L

            try {
                manager.load(
                    "key", source,
                    allowOfflineFallback = true,
                    isCurrent = { true },
                ) {
                    throw SocketTimeoutException("Timeout")
                }

                fail("Timeout must propagate")
            } catch (_: SocketTimeoutException) {
                // Expected.
            }
        }
    }

    @Test
    fun networkErrorDoesNotCreateCacheEntry() {
        runBlocking {
            val disk = store()
            val manager = CatalogueCacheManager(disk)

            try {
                manager.load(
                    "key", source,
                    isCurrent = { true },
                ) {
                    throw IOException("Network failure")
                }

                fail("Network error must propagate")
            } catch (_: IOException) {
                // Expected.
            }

            assertNull(disk.get("key"))
        }
    }

    @Test
    fun invalidatedConfigurationCannotReuseCache() {
        runBlocking {
            val manager = CatalogueCacheManager(store())

            manager.load("key", source, isCurrent = { true }) {
                listOf(CatalogueTestFixture.manga("Old"))
            }

            val result = manager.load(
                "key", source,
                isCurrent = { false },
            ) {
                listOf(CatalogueTestFixture.manga("New"))
            }

            assertEquals("New", result.single().title)
        }
    }
}
