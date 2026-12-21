package org.koitharu.kotatsu.core.cache

import java.io.File
import java.security.MessageDigest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CatalogueSaturationTest {

    @get:Rule
    val temporary = TemporaryFolder()

    private fun store(
        directory: File,
        capacity: Long,
    ) = CatalogueDiskStore(
        directory,
        maxBytes = capacity,
        ttlMillis = 600_000L,
    )

    private fun key(index: Int): String =
        MessageDigest.getInstance("SHA-256")
            .digest("saturation-$index".toByteArray())
            .joinToString("") {
                "%02x".format(it.toInt() and 255)
            }

    private fun payload(size: Int): String =
        "x".repeat(size)

    private fun bytes(directory: File): Long =
        directory.walkTopDown()
            .filter { it.isFile }
            .sumOf { it.length() }

    @Test
    fun repeatedWritesRemainWithinCapacity() {
        val directory = temporary.newFolder("bounded")
        val cache = store(directory, 32_768L)

        for (index in 0 until 200) {
            assertTrue(
                cache.put(key(index), payload(2048))
            )

            assertTrue(
                "Capacity exceeded at write $index",
                bytes(directory) <= 32_768L,
            )
        }

        assertNotNull(cache.get(key(199)))
    }

    @Test
    fun oversizedEntryDoesNotExceedCapacity() {
        val directory = temporary.newFolder("oversized")
        val cache = store(directory, 4096L)

        assertFalse(
            cache.put(key(1), payload(16_384))
        )

        assertTrue(bytes(directory) <= 4096L)
        assertNull(cache.get(key(1)))
    }

    @Test
    fun reducingCapacityEvictsEntries() {
        val directory = temporary.newFolder("resize")
        val cache = store(directory, 65_536L)

        for (index in 0 until 20) {
            assertTrue(
                cache.put(key(index), payload(2048))
            )
        }

        assertTrue(bytes(directory) > 8192L)

        cache.resize(8192L)

        assertEquals(8192L, cache.capacityBytes())
        assertTrue(bytes(directory) <= 8192L)
    }

    @Test
    fun zeroCapacityDisablesPersistentStorage() {
        val directory = temporary.newFolder("zero")
        val cache = store(directory, 16_384L)

        assertTrue(
            cache.put(key(1), payload(1024))
        )

        cache.resize(0L)

        assertEquals(0L, cache.capacityBytes())

        assertFalse(
            cache.put(key(2), payload(1024))
        )

        assertNull(cache.get(key(1)))
        assertNull(cache.get(key(2)))
        assertEquals(0L, bytes(directory))
    }

    @Test
    fun cacheResizePreservesUnrelatedFiles() {
        val parent = temporary.newFolder("isolation")

        val directory = File(parent, "cache").apply {
            mkdirs()
        }

        val protectedFile = File(parent, "download.cbz")
        protectedFile.writeText("protected-download")

        val cache = store(directory, 16_384L)

        for (index in 0 until 20) {
            assertTrue(
                cache.put(key(index), payload(1024))
            )
        }

        cache.resize(0L)

        assertTrue(protectedFile.exists())

        assertEquals(
            "protected-download",
            protectedFile.readText(),
        )
    }

    @Test
    fun reopeningStorePreservesRecentEntry() {
        val directory = temporary.newFolder("reopen")
        val cache = store(directory, 32_768L)

        assertTrue(
            cache.put(key(1), payload(1024))
        )

        val reopened = store(directory, 32_768L)

        assertNotNull(reopened.get(key(1)))
        assertTrue(bytes(directory) <= 32_768L)
    }
}
