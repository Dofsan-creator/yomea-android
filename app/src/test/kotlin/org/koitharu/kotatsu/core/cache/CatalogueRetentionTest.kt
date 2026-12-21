package org.koitharu.kotatsu.core.cache

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.net.UnknownHostException

class CatalogueRetentionTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val day = 24L * 60 * 60 * 1000
    private val source = CatalogueTestFixture.SOURCE
    private var now = 1000L

    private fun store() = CatalogueDiskStore(
        directory = folder.newFolder(),
        clock = { now },
    )

    @Test
    fun staleCatalogueRemainsAvailableBeforeSevenDays() {
        runBlocking {
            val manager = CatalogueCacheManager(store())

            manager.load("key", source, isCurrent = { true }) {
                listOf(CatalogueTestFixture.manga())
            }

            now += 7 * day - 1

            val result = manager.load(
                "key",
                source,
                allowOfflineFallback = true,
                isCurrent = { true },
            ) {
                throw UnknownHostException("Offline")
            }

            assertEquals("Test Manga", result.single().title)
        }
    }

    @Test
    fun catalogueExpiresAtSevenDays() {
        runBlocking {
            val disk = store()
            val manager = CatalogueCacheManager(disk)

            manager.load("key", source, isCurrent = { true }) {
                listOf(CatalogueTestFixture.manga())
            }

            now += 7 * day

            try {
                manager.load(
                    "key",
                    source,
                    allowOfflineFallback = true,
                    isCurrent = { true },
                ) {
                    throw UnknownHostException("Offline")
                }

                fail("Expired catalogue must not be returned")
            } catch (_: UnknownHostException) {
                assertNull(disk.get("key"))
            }
        }
    }

    @Test
    fun readingDoesNotExtendRetention() {
        val disk = store()

        assertTrue(disk.put("key", "payload"))

        now += 6 * day

        assertNotNull(disk.get("key", 7 * day))

        now += day

        assertNull(disk.get("key", 7 * day))
    }

    @Test
    fun defaultStoreRetentionIsUnchanged() {
        val disk = store()

        assertTrue(disk.put("key", "payload"))

        now += 8 * day

        val entry = disk.get("key")

        assertNotNull(entry)
        assertFalse(entry!!.isFresh)
    }
}
