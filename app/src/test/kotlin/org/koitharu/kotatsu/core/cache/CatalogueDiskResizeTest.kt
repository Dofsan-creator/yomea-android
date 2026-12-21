package org.koitharu.kotatsu.core.cache

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CatalogueDiskResizeTest {

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun reducingCapacityEvictsOldestEntry() {
        var now = 1000L
        val store = CatalogueDiskStore(
            directory = folder.root,
            maxBytes = 1000L,
            clock = { now },
        )

        assertTrue(store.put("old", "a".repeat(100)))
        now += 1000L
        assertTrue(store.put("new", "b".repeat(100)))

        assertTrue(store.resize(150L) <= 150L)
        assertNull(store.get("old"))
        assertNotNull(store.get("new"))
    }

    @Test
    fun increasingCapacityPreservesEntries() {
        val store = CatalogueDiskStore(
            directory = folder.root,
            maxBytes = 200L,
        )

        assertTrue(store.put("entry", "payload"))
        store.resize(1000L)

        assertEquals(1000L, store.capacityBytes())
        assertEquals("payload", store.get("entry")?.payload)
    }

    @Test
    fun newWritesRespectReducedCapacity() {
        val store = CatalogueDiskStore(
            directory = folder.root,
            maxBytes = 1000L,
        )

        store.resize(100L)

        assertFalse(store.put("large", "x".repeat(200)))
        assertTrue(store.sizeBytes() <= 100L)
    }

    @Test
    fun unrelatedFilesAreNeverTrimmed() {
        val unrelated = folder.newFile("personal.catalogue")
        unrelated.writeText("keep".repeat(100))

        val store = CatalogueDiskStore(
            directory = folder.root,
            maxBytes = 1000L,
        )

        assertTrue(store.put("entry", "payload"))
        store.resize(1L)
        store.clear()

        assertTrue(unrelated.exists())
        assertEquals("keep".repeat(100), unrelated.readText())
    }

    @Test
    fun resizingBothStoresPreservesSiblingDownloadAcrossReopen() {
        val download = folder.newFolder("downloads").resolve("chapter.cbz")
        val bytes = ByteArray(4096) { it.toByte() }
        download.writeBytes(bytes)
        val catalogueDir = folder.newFolder("catalogues-v1")
        val indexDir = folder.newFolder("cover-index-v1")
        val catalogues = CatalogueDiskStore(catalogueDir)
        val covers = CoverIndexStore(indexDir)
        assertTrue(catalogues.put("page", "catalogue"))
        assertTrue(covers.put("scope", "example.org", 1L, "https://cdn.example.org/cover.jpg",
            null, setOf("cdn.example.org")))
        val budget = CatalogueCacheBudget.calculate(100, 0)
        assertEquals(0L, catalogues.resize(budget.catalogues) + covers.resize(budget.coverIndex))
        assertNull(CatalogueDiskStore(catalogueDir).get("page"))
        assertEquals(0L, CoverIndexStore(indexDir).sizeBytes())
        assertArrayEquals(bytes, download.readBytes())
    }

    @Test(expected = IllegalArgumentException::class)
    fun invalidCapacityIsRejected() {
        val store = CatalogueDiskStore(folder.root)
        store.resize(-1L)
    }

    @Test
    fun readingUpdatesEvictionPriority() {
        var now = 1000L

        val store = CatalogueDiskStore(
            directory = folder.root,
            maxBytes = 1000L,
            clock = { now },
        )

        assertTrue(store.put("first", "a".repeat(100)))
        now += 1000L
        assertTrue(store.put("second", "b".repeat(100)))
        now += 1000L

        assertNotNull(store.get("first"))
        store.resize(150L)

        assertNotNull(store.get("first"))
        assertNull(store.get("second"))
    }
}
