package org.koitharu.kotatsu.discover.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DiscoverMemoryCacheTest {
    @Test fun evictsLeastRecentlyUsedEntry() {
        val cache = DiscoverMemoryCache<String, Int>(2)
        cache["a"] = 1
        cache["b"] = 2
        assertEquals(1, cache["a"])
        cache["c"] = 3
        assertNull(cache["b"])
        assertEquals(1, cache["a"])
        assertEquals(3, cache["c"])
    }

    @Test fun replacingAnEntryDoesNotEvictAnother() {
        val cache = DiscoverMemoryCache<String, Int>(2)
        cache["a"] = 1
        cache["b"] = 2
        cache["a"] = 4
        assertEquals(4, cache["a"])
        assertEquals(2, cache["b"])
    }

    @Test fun remainsBoundedAfterManyKeys() {
        val cache = DiscoverMemoryCache<Int, Int>(8)
        repeat(200) { cache[it] = it }
        repeat(192) { assertNull(cache[it]) }
        for (i in 192..199) assertEquals(i, cache[i])
    }
}
