package org.koitharu.kotatsu.core.cache

import org.junit.Assert.*
import org.junit.Test

class CatalogueCodecRoundTripTest {

    @Test
    fun restoresCatalogueMetadata() {
        val original = CatalogueTestFixture.manga()

        val restored = CatalogueCodec.decode(
            CatalogueCodec.encode(listOf(original)),
            CatalogueTestFixture.SOURCE,
        )!!.single()

        assertEquals(original.id, restored.id)
        assertEquals(original.title, restored.title)
        assertEquals(original.altTitles, restored.altTitles)
        assertEquals(original.url, restored.url)
        assertEquals(original.publicUrl, restored.publicUrl)
        assertEquals(original.rating, restored.rating, 0.001f)
        assertEquals(original.coverUrl, restored.coverUrl)
        assertEquals(original.largeCoverUrl, restored.largeCoverUrl)
        assertEquals(original.authors, restored.authors)
        assertEquals(original.contentRating, restored.contentRating)
        assertEquals(original.state, restored.state)
        assertEquals(original.source.name, restored.source.name)
        assertEquals(original.tags, restored.tags)
    }

    @Test
    fun rejectsDifferentSource() {
        val payload = CatalogueCodec.encode(
            listOf(CatalogueTestFixture.manga())
        )

        assertNull(
            CatalogueCodec.decode(payload, "OTHER_SOURCE")
        )
    }
}
