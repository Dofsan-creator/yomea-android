package org.koitharu.kotatsu.core.cache

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogueUrlPrivacyTest {

    @Test
    fun acceptsPublicAbsoluteUrls() {
        assertTrue(CatalogueCodec.isSafePersistentUrl(
            "https://example.org/manga/title"
        ))
        assertTrue(CatalogueCodec.isSafePersistentUrl(
            "https://cdn.example.org/covers/title.webp"
        ))
    }

    @Test
    fun acceptsRelativeParserUrls() {
        assertTrue(CatalogueCodec.isSafePersistentUrl(
            "/manga/title"
        ))
        assertTrue(CatalogueCodec.isSafePersistentUrl(
            "manga/title"
        ))
    }

    @Test
    fun rejectsQueryParameters() {
        assertFalse(CatalogueCodec.isSafePersistentUrl(
            "https://example.org/manga?token=example"
        ))
        assertFalse(CatalogueCodec.isSafePersistentUrl(
            "/manga?session=example"
        ))
    }

    @Test
    fun rejectsCredentialsAndFragments() {
        assertFalse(CatalogueCodec.isSafePersistentUrl(
            "https://user:secret@example.org/manga"
        ))
        assertFalse(CatalogueCodec.isSafePersistentUrl(
            "https://example.org/manga#private"
        ))
    }

    @Test
    fun rejectsUnsupportedSchemes() {
        assertFalse(CatalogueCodec.isSafePersistentUrl(
            "file:///private/file"
        ))
        assertFalse(CatalogueCodec.isSafePersistentUrl(
            "javascript:alert(1)"
        ))
    }

    @Test
    fun rejectsLocalAndAmbiguousAddresses() {
        assertFalse(CatalogueCodec.isSafePersistentUrl(
            "http://127.0.0.1/manga"
        ))
        assertFalse(CatalogueCodec.isSafePersistentUrl(
            "https://server.local/manga"
        ))
        assertFalse(CatalogueCodec.isSafePersistentUrl(
            "//example.org/manga"
        ))
    }

    @Test
    fun rejectsTraversalAndBlankUrls() {
        assertFalse(CatalogueCodec.isSafePersistentUrl(
            "/manga/../private"
        ))
        assertFalse(CatalogueCodec.isSafePersistentUrl(""))
    }
}