package org.koitharu.kotatsu.core.cache

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException

class CatalogueOfflineTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val source = CatalogueTestFixture.SOURCE
    private val day = 24L * 60 * 60 * 1000
    private var now = 1000L

    private fun manager() = CatalogueCacheManager(
        CatalogueDiskStore(
            directory = folder.newFolder(),
            clock = { now },
        )
    )

    private suspend fun seed(manager: CatalogueCacheManager) {
        manager.load("key", source, isCurrent = { true }) {
            listOf(CatalogueTestFixture.manga())
        }
    }

    @Test
    fun offlineReturnsStaleCatalogueWithoutNetwork() {
        runBlocking {
            val manager = manager()
            seed(manager)
            now += day

            var calls = 0

            val result = manager.load(
                "key",
                source,
                isOffline = { true },
                isCurrent = { true },
            ) {
                calls++
                throw UnknownHostException("Offline")
            }

            assertEquals(0, calls)
            assertEquals("Test Manga", result.single().title)
        }
    }

    @Test
    fun onlineRefreshesStaleCatalogue() {
        runBlocking {
            val manager = manager()
            seed(manager)
            now += day

            var calls = 0

            manager.load(
                "key",
                source,
                isOffline = { false },
                isCurrent = { true },
            ) {
                calls++
                listOf(CatalogueTestFixture.manga())
            }

            assertEquals(1, calls)
        }
    }

    @Test
    fun offlineCannotReturnExpiredCatalogue() {
        runBlocking {
            val manager = manager()
            seed(manager)
            now += 7 * day

            try {
                manager.load(
                    "key",
                    source,
                    isOffline = { true },
                    isCurrent = { true },
                ) {
                    throw UnknownHostException("Offline")
                }

                fail("Expired catalogue returned")
            } catch (_: UnknownHostException) {
                // Expected
            }
        }
    }

    @Test
    fun forcedRefreshDoesNotUseStaleCatalogue() {
        runBlocking {
            val manager = manager()
            seed(manager)
            now += day

            try {
                manager.load(
                    "key",
                    source,
                    forceRefresh = true,
                    isOffline = { true },
                    isCurrent = { true },
                ) {
                    throw UnknownHostException("Offline")
                }

                fail("Forced refresh returned stale catalogue")
            } catch (_: UnknownHostException) {
                // Expected
            }
        }
    }

    @Test
    fun networkLossDuringRequestAllowsFallback() {
        runBlocking {
            val manager = manager()
            seed(manager)
            now += day

            var offline = false

            val result = manager.load(
                "key",
                source,
                isOffline = { offline },
                isCurrent = { true },
            ) {
                offline = true
                throw UnknownHostException("Network lost")
            }

            assertEquals("Test Manga", result.single().title)
        }
    }

    @Test
    fun onlineDnsFailureIsNotHidden() {
        runBlocking {
            val manager = manager()
            seed(manager)
            now += day

            try {
                manager.load(
                    "key",
                    source,
                    isOffline = { false },
                    isCurrent = { true },
                ) {
                    throw UnknownHostException("DNS failure")
                }

                fail("DNS failure was hidden")
            } catch (_: UnknownHostException) {
                // Expected
            }
        }
    }

    @Test
    fun tlsFailureIsNotHidden() {
        runBlocking {
            val manager = manager()
            seed(manager)
            now += day

            var offline = false

            try {
                manager.load(
                    "key",
                    source,
                    isOffline = { offline },
                    isCurrent = { true },
                ) {
                    offline = true
                    throw SSLHandshakeException("TLS failure")
                }

                fail("TLS failure was hidden")
            } catch (_: SSLHandshakeException) {
                // Expected
            }
        }
    }

    @Test
    fun invalidSessionCannotReuseCatalogue() {
        runBlocking {
            val manager = manager()
            seed(manager)
            now += day

            try {
                manager.load(
                    "key",
                    source,
                    isOffline = { true },
                    isCurrent = { false },
                ) {
                    throw UnknownHostException("Offline")
                }

                fail("Invalid session reused catalogue")
            } catch (_: UnknownHostException) {
                // Expected
            }
        }
    }
}
