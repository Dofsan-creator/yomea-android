package org.koitharu.kotatsu.core.cache

import org.junit.Assert.*
import org.junit.Test
import org.koitharu.kotatsu.parsers.model.MangaListFilter
import org.koitharu.kotatsu.parsers.model.SortOrder

class CatalogueCacheKeyTest {

    private fun key(
        source: String = "MANGADEX",
        revision: String = "revision1",
        domain: String = "example.org",
        config: String = "config1",
        offset: Int = 0,
        order: SortOrder = SortOrder.ALPHABETICAL,
        filter: MangaListFilter = MangaListFilter(),
    ): String = CatalogueCacheKey.create(
        source = source,
        parserRevision = revision,
        domain = domain,
        configurationFingerprint = config,
        offset = offset,
        order = order,
        filter = filter,
    )

    @Test
    fun identicalRequestsProduceIdenticalKeys() {
        assertEquals(key(), key())
        assertTrue(key().matches(Regex("[0-9a-f]{64}")))
    }

    @Test
    fun isolatesSources() {
        assertNotEquals(key(), key(source = "OTHER"))
    }

    @Test
    fun isolatesParserRevisions() {
        assertNotEquals(key(), key(revision = "revision2"))
    }

    @Test
    fun isolatesDomains() {
        assertNotEquals(key(), key(domain = "other.example.org"))
    }

    @Test
    fun isolatesConfigurations() {
        assertNotEquals(key(), key(config = "config2"))
    }

    @Test
    fun isolatesPagination() {
        assertNotEquals(key(), key(offset = 30))
    }

    @Test
    fun isolatesPublicFilters() {
        assertNotEquals(key(), key(filter = MangaListFilter(year = 2024)))
    }

    @Test
    fun isolatesSortOrders() {
        assertNotEquals(
            key(),
            key(order = SortOrder.UPDATED),
        )
    }
}
