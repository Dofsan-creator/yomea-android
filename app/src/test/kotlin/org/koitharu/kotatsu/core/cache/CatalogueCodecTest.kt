package org.koitharu.kotatsu.core.cache

import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test

class CatalogueCodecTest {

    @Test
    fun rejectsMalformedJson() {
        assertNull(
            CatalogueCodec.decode("{invalid", "UNKNOWN")
        )
    }

    @Test
    fun rejectsEmptyPayload() {
        assertNull(
            CatalogueCodec.decode("", "UNKNOWN")
        )
    }

    @Test
    fun rejectsEmptyCatalogue() {
        assertNull(
            CatalogueCodec.decode(
                """{"schema":1,"manga":[]}""",
                "UNKNOWN",
            )
        )
    }

    @Test
    fun rejectsUnsupportedSchema() {
        assertNull(
            CatalogueCodec.decode(
                """{"schema":999,"manga":[]}""",
                "UNKNOWN",
            )
        )
    }

    @Test
    fun rejectsMissingSchema() {
        assertNull(
            CatalogueCodec.decode(
                """{"manga":[]}""",
                "UNKNOWN",
            )
        )
    }

    @Test
    fun rejectsInvalidMangaRecord() {
        assertNull(
            CatalogueCodec.decode(
                """{"schema":1,"manga":[{}]}""",
                "UNKNOWN",
            )
        )
    }

    @Test
    fun refusesEncodingEmptyCatalogue() {
        try {
            CatalogueCodec.encode(emptyList())
            fail("Empty catalogue must be rejected")
        } catch (_: IllegalArgumentException) {
            // Expected.
        }
    }
}