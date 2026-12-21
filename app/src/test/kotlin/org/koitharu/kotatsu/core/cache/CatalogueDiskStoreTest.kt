package org.koitharu.kotatsu.core.cache

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CatalogueDiskStoreTest {

    @get:Rule
    val temporary = TemporaryFolder()

    @Test
    fun persistsAcrossInstances() {
        val dir = temporary.newFolder()
        val first = CatalogueDiskStore(dir)
        assertTrue(first.put("scanmanga", "One Piece"))

        val second = CatalogueDiskStore(dir)
        assertEquals("One Piece", second.get("scanmanga")?.payload)
    }

    @Test
    fun distinguishesFreshAndExpiredEntries() {
        var now = 1000L
        val store = CatalogueDiskStore(
            temporary.newFolder(),
            ttlMillis = 500L,
            clock = { now },
        )

        assertTrue(store.put("key", "data"))
        assertTrue(store.get("key")!!.isFresh)

        now += 500L
        val expired = store.get("key")!!
        assertFalse(expired.isFresh)
        assertEquals("data", expired.payload)
    }

    @Test
    fun isolatesKeys() {
        val store = CatalogueDiskStore(temporary.newFolder())

        assertTrue(store.put("source-A", "A"))
        assertTrue(store.put("source-B", "B"))

        assertEquals("A", store.get("source-A")?.payload)
        assertEquals("B", store.get("source-B")?.payload)
        assertNull(store.get("source-C"))
    }

    @Test
    fun rejectsOversizedPayload() {
        val store = CatalogueDiskStore(
            temporary.newFolder(),
            maxBytes = 128L,
        )

        assertFalse(store.put("key", "x".repeat(512)))
        assertNull(store.get("key"))
    }

    @Test
    fun removesCorruptedEntry() {
        val dir = temporary.newFolder()
        val store = CatalogueDiskStore(dir)

        assertTrue(store.put("key", "valid"))
        dir.listFiles()!!.single().writeText("broken")

        assertNull(store.get("key"))
        assertEquals(0L, store.sizeBytes())
    }

    @Test
    fun evictsOldEntriesWithinBudget() {
        var now = 1000L
        val store = CatalogueDiskStore(
            temporary.newFolder(),
            maxBytes = 128L,
            clock = { now },
        )

        assertTrue(store.put("old", "a".repeat(80)))
        now += 1000L
        assertTrue(store.put("new", "b".repeat(80)))

        assertNull(store.get("old"))
        assertNotNull(store.get("new"))
        assertTrue(store.sizeBytes() <= 128L)
    }

    @Test
    fun replacesExistingEntry() {
        val store = CatalogueDiskStore(temporary.newFolder())

        assertTrue(store.put("key", "old"))
        assertTrue(store.put("key", "new"))
        assertEquals("new", store.get("key")?.payload)
    }

    @Test
    fun clearsOnlyCatalogueFiles() {
        val dir = temporary.newFolder()
        val unrelated = dir.resolve("unrelated.txt")
        unrelated.writeText("keep")

        val store = CatalogueDiskStore(dir)
        assertTrue(store.put("key", "data"))
        store.clear()

        assertNull(store.get("key"))
        assertTrue(unrelated.exists())
        assertEquals(0L, store.sizeBytes())
    }
}