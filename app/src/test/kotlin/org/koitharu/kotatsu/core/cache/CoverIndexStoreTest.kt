package org.koitharu.kotatsu.core.cache

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CoverIndexStoreTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val hosts = setOf("covers.example.org")

    private val url =
        "https://covers.example.org/manga/123.jpg"

    private val large =
        "https://covers.example.org/manga/123-large.jpg"

    @Test
    fun persistsAcrossInstances() {
        val dir = folder.newFolder()

        val first = CoverIndexStore(dir)

        assertTrue(first.put(
            "SOURCE_A", "example.org", 123L,
            url, large, hosts,
        ))

        val second = CoverIndexStore(dir)

        val result = second.get(
            "SOURCE_A", "example.org", 123L, hosts,
        )

        assertEquals(url, result?.url)
        assertEquals(large, result?.largeUrl)
    }

    @Test
    fun isolatesSources() {
        val store = CoverIndexStore(folder.newFolder())

        store.put(
            "SOURCE_A", "example.org", 123L,
            url, null, hosts,
        )

        assertNull(store.get(
            "SOURCE_B", "example.org", 123L, hosts,
        ))
    }

    @Test
    fun isolatesDomains() {
        val store = CoverIndexStore(folder.newFolder())

        store.put(
            "SOURCE_A", "example.org", 123L,
            url, null, hosts,
        )

        assertNull(store.get(
            "SOURCE_A", "other.org", 123L, hosts,
        ))
    }

    @Test
    fun isolatesMangaIds() {
        val store = CoverIndexStore(folder.newFolder())

        store.put(
            "SOURCE_A", "example.org", 123L,
            url, null, hosts,
        )

        assertNull(store.get(
            "SOURCE_A", "example.org", 456L, hosts,
        ))
    }

    @Test
    fun replacesOldCover() {
        val store = CoverIndexStore(folder.newFolder())

        store.put(
            "SOURCE_A", "example.org", 123L,
            url, null, hosts,
        )

        store.put(
            "SOURCE_A", "example.org", 123L,
            large, null, hosts,
        )

        assertEquals(
            large,
            store.get(
                "SOURCE_A", "example.org", 123L, hosts,
            )?.url,
        )
    }

    @Test
    fun rejectsUnsafeUrls() {
        val store = CoverIndexStore(folder.newFolder())

        val invalid = listOf(
            "",
            "http://covers.example.org/a.jpg",
            "file:///data/private.jpg",
            "content://media/image",
            "https://user@covers.example.org/a.jpg",
            "https://covers.example.org/a.jpg?token=secret",
            "https://covers.example.org/a.jpg#private",
            "https://covers.example.org:8080/a.jpg",
            "https://unknown.example.org/a.jpg",
            "https://covers.example.org.evil.org/a.jpg",
        )

        for (value in invalid) {
            assertFalse(store.put(
                "SOURCE_A", "example.org", 123L,
                value, null, hosts,
            ))
        }

        assertNull(store.get(
            "SOURCE_A", "example.org", 123L, hosts,
        ))
    }

    @Test
    fun discardsUnsafeLargeCover() {
        val store = CoverIndexStore(folder.newFolder())

        assertTrue(store.put(
            "SOURCE_A", "example.org", 123L,
            url, "$large?token=secret", hosts,
        ))

        val result = store.get(
            "SOURCE_A", "example.org", 123L, hosts,
        )

        assertEquals(url, result?.url)
        assertNull(result?.largeUrl)
    }

    @Test
    fun expiresOldEntries() {
        var now = 100000L

        val store = CoverIndexStore(
            directory = folder.newFolder(),
            ttlMillis = 1000L,
            clock = { now },
        )

        store.put(
            "SOURCE_A", "example.org", 123L,
            url, null, hosts,
        )

        now += 2000L

        assertNull(store.get(
            "SOURCE_A", "example.org", 123L, hosts,
        ))
    }

    @Test
    fun respectsChangedHostPolicy() {
        val store = CoverIndexStore(folder.newFolder())

        store.put(
            "SOURCE_A", "example.org", 123L,
            url, null, hosts,
        )

        assertNull(store.get(
            "SOURCE_A", "example.org", 123L,
            emptySet(),
        ))
    }

    @Test
    fun removesEntry() {
        val store = CoverIndexStore(folder.newFolder())

        store.put(
            "SOURCE_A", "example.org", 123L,
            url, null, hosts,
        )

        store.remove(
            "SOURCE_A", "example.org", 123L,
        )

        assertNull(store.get(
            "SOURCE_A", "example.org", 123L, hosts,
        ))
    }

    @Test
    fun clearsIndex() {
        val store = CoverIndexStore(folder.newFolder())

        store.put(
            "SOURCE_A", "example.org", 123L,
            url, null, hosts,
        )

        store.clear()

        assertNull(store.get(
            "SOURCE_A", "example.org", 123L, hosts,
        ))

        assertEquals(0L, store.sizeBytes())
    }
}