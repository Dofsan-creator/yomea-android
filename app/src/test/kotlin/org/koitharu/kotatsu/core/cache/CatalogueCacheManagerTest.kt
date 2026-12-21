package org.koitharu.kotatsu.core.cache

import java.io.File
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CatalogueCacheManagerTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val source = CatalogueTestFixture.SOURCE
    private var now = 1000L

    private fun store(
        directory: File = folder.newFolder(),
    ) = CatalogueDiskStore(
        directory = directory,
        ttlMillis = 500L,
        clock = { now },
    )

    @Test
    fun twoSourcesKeepSeparateEntries() = runBlocking {
        val manager = CatalogueCacheManager(store())
        val sources = org.koitharu.kotatsu.core.parser.bundle.ActiveParsers.sources.take(2)
        assertEquals(2, sources.size)
        sources.map { parserSource ->
            async {
                val name = parserSource.name
                val result = CatalogueTestFixture.manga(name).copy(source = parserSource)
                manager.load(name, name, isCurrent = { true }) { listOf(result) }
                val cached = manager.load(name, name, isCurrent = { true }) { error("cache miss") }
                assertEquals(name, cached.single().source.name)
                assertEquals(name, cached.single().title)
            }
        }.awaitAll()
        Unit
    }

    @Test
    fun privateSearchAndAuthenticatedSessionsBypassCache() {
        val empty = org.koitharu.kotatsu.parsers.model.MangaListFilter.EMPTY
        assertTrue(CatalogueEligibility.publicFilter(empty.copy(year = 2024)))
        assertFalse(CatalogueEligibility.publicFilter(empty.copy(query = "personal")))
        assertFalse(CatalogueEligibility.publicFilter(empty.copy(author = "personal")))
        assertTrue(CatalogueEligibility.publicSession(false, false, setOf("User-Agent")))
        assertFalse(CatalogueEligibility.publicSession(true, false, emptySet()))
        assertFalse(CatalogueEligibility.publicSession(false, true, emptySet()))
        assertFalse(CatalogueEligibility.publicSession(false, false, setOf("X-Api-Key")))
    }

    @Test
    fun reusesFreshCatalogue() {
        runBlocking {
            val manager = CatalogueCacheManager(store())
            var calls = 0

            repeat(2) {
                val result = manager.load(
                    "key", source, isCurrent = { true },
                ) {
                    calls++
                    listOf(CatalogueTestFixture.manga())
                }

                assertEquals("Test Manga", result.single().title)
            }

            assertEquals(1, calls)
        }
    }

    @Test
    fun persistsAcrossManagerInstances() {
        runBlocking {
            val dir = folder.newFolder()
            val first = CatalogueCacheManager(store(dir))

            first.load("key", source, isCurrent = { true }) {
                listOf(CatalogueTestFixture.manga())
            }

            val second = CatalogueCacheManager(store(dir))

            val restored = second.load(
                "key", source, isCurrent = { true },
            ) {
                error("Unexpected network request")
            }

            assertEquals("Test Manga", restored.single().title)
        }
    }

    @Test
    fun forcedRefreshReplacesCatalogue() {
        runBlocking {
            val manager = CatalogueCacheManager(store())

            manager.load("key", source, isCurrent = { true }) {
                listOf(CatalogueTestFixture.manga("Old"))
            }

            manager.load(
                "key", source,
                forceRefresh = true,
                isCurrent = { true },
            ) {
                listOf(CatalogueTestFixture.manga("New"))
            }

            val restored = manager.load(
                "key", source, isCurrent = { true },
            ) {
                error("Unexpected network request")
            }

            assertEquals("New", restored.single().title)
        }
    }

    @Test
    fun expiredCatalogueTriggersNetworkRequest() {
        runBlocking {
            val manager = CatalogueCacheManager(store())

            manager.load("key", source, isCurrent = { true }) {
                listOf(CatalogueTestFixture.manga("Old"))
            }

            now += 500L

            val result = manager.load(
                "key", source, isCurrent = { true },
            ) {
                listOf(CatalogueTestFixture.manga("New"))
            }

            assertEquals("New", result.single().title)
        }
    }

    @Test
    fun dnsFailureAllowsExplicitOfflineFallback() {
        runBlocking {
            val manager = CatalogueCacheManager(store())

            manager.load("key", source, isCurrent = { true }) {
                listOf(CatalogueTestFixture.manga())
            }

            now += 500L

            val result = manager.load(
                "key", source,
                allowOfflineFallback = true,
                isCurrent = { true },
            ) {
                throw UnknownHostException("Offline")
            }

            assertEquals("Test Manga", result.single().title)
        }
    }

    @Test
    fun tlsFailureIsNotHiddenByCache() {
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
                    throw SSLHandshakeException("TLS failure")
                }

                fail("TLS failure must propagate")
            } catch (_: SSLHandshakeException) {
                // Expected.
            }
        }
    }

    @Test
    fun changedConfigurationPreventsStorage() {
        runBlocking {
            val disk = store()
            val manager = CatalogueCacheManager(disk)
            var current = true

            manager.load(
                "key", source,
                isCurrent = { current },
            ) {
                current = false
                listOf(CatalogueTestFixture.manga())
            }

            assertNull(disk.get("key"))
        }
    }

    @Test
    fun emptyResultIsNotCached() {
        runBlocking {
            val disk = store()
            val manager = CatalogueCacheManager(disk)

            manager.load("key", source, isCurrent = { true }) {
                emptyList()
            }

            assertNull(disk.get("key"))
        }
    }

    @Test
    fun concurrentRequestsShareFreshResult() {
        runBlocking {
            val manager = CatalogueCacheManager(store())
            val calls = java.util.concurrent.atomic.AtomicInteger()

            val results = (1..16).map {
                async {
                    manager.load(
                        "key", source, isCurrent = { true },
                    ) {
                        calls.incrementAndGet()
                        delay(50)
                        listOf(CatalogueTestFixture.manga())
                    }
                }
            }.awaitAll()

            assertEquals(16, results.size)
            assertTrue(results.all { it.size == 1 })
            assertEquals(1, calls.get())
        }
    }

    @Test
    fun cancellationIsNotCached() {
        runBlocking {
            val disk = store()
            val manager = CatalogueCacheManager(disk)

            try {
                manager.load(
                    "key", source, isCurrent = { true },
                ) {
                    throw CancellationException("Cancelled")
                }

                fail("Cancellation must propagate")
            } catch (_: CancellationException) {
                // Expected.
            }

            assertNull(disk.get("key"))
        }
    }
}
