package org.koitharu.kotatsu.core.cache

import org.junit.Assert.*
import org.junit.Test
import org.junit.Rule
import org.junit.rules.TemporaryFolder

class UniversalCoverPolicyTest {

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun acceptsMultipleLanguages() {
        val sources = mapOf(
            "SOURCE_FR" to "example.fr",
            "SOURCE_EN" to "example.org",
            "SOURCE_JP" to "example.jp",
        )

        for ((source, domain) in sources) {
            val url = "https://$domain/images/123.webp"

            assertEquals(
                url,
                CoverIndexPolicy.publicCover(
                    source, domain, url,
                ),
            )
        }
    }

    @Test
    fun rejectsUnsafeUrls() {
        val invalid = listOf(
            "http://example.org/a.jpg",
            "https://example.org/a.jpg?token=secret",
            "https://example.org/a.jpg#private",
            "https://user@example.org/a.jpg",
            "https://example.org:8080/a.jpg",
            "https://example.org.evil.org/a.jpg",
            "https://example.org/../a.jpg",
            "https://example.org/a.exe",
            "https://127.0.0.1/a.jpg",
            "file:///data/a.jpg",
        )

        for (url in invalid) {
            assertNull(
                CoverIndexPolicy.publicCover(
                    "SOURCE_A", "example.org", url,
                ),
            )
        }
    }

    @Test
    fun acceptsCoversOnTheSiteSubDomains() {
        for (url in listOf(
            "https://cdn2.mangakawaii.fr/uploads/manga/witchriv/cover/cover_250x350.jpg",
            "https://www.mangakawaii.fr/uploads/cover.webp",
            "https://mangakawaii.fr/uploads/cover.webp",
        )) {
            assertEquals(
                url,
                CoverIndexPolicy.publicCover(
                    "MANGAKAWAII", "www.mangakawaii.fr", url,
                ),
            )
        }
        for (url in listOf(
            "https://mangakawaii.fr.evil.org/a.jpg",
            "https://evilmangakawaii.fr/a.jpg",
            "https://cdn.other-site.fr/a.jpg",
        )) {
            assertNull(
                CoverIndexPolicy.publicCover(
                    "MANGAKAWAII", "www.mangakawaii.fr", url,
                ),
            )
        }
    }

    @Test
    fun storeKeepsSubDomainCovers() {
        val store = CoverIndexStore(folder.newFolder())
        val hosts = CoverIndexPolicy.allowedHosts("SOURCE_A", "www.example.org")
        val url = "https://cdn.example.org/covers/1.jpg"
        assertTrue(store.put("SOURCE_A", "www.example.org", 1L, url, null, hosts))
        assertEquals(url, store.get("SOURCE_A", "www.example.org", 1L, hosts)?.url)
    }

    @Test
    fun rejectsLocalHosts() {
        for (domain in listOf(
            "127.0.0.1",
            "localhost",
            "server.local",
            "server.internal",
        )) {
            assertTrue(
                CoverIndexPolicy.allowedHosts(
                    "SOURCE_A", domain,
                ).isEmpty(),
            )
        }
    }

    @Test
    fun preservesMangaDexCompatibility() {
        val url =
            "https://uploads.mangadex.org/covers/" +
            "12345678-1234-1234-1234-123456789abc/" +
            "abcdef12-1234-1234-1234-123456789abc.jpg"

        assertEquals(
            url,
            CoverIndexPolicy.publicCover(
                "MANGADEX", "mangadex.org", url,
            ),
        )
    }

    @Test
    fun rejectsUnsafeLargeCover() {
        val url = "https://example.org/a.jpg"

        val result = CoverIndexPolicy.publicEntry(
            "SOURCE_A",
            "example.org",
            CoverIndexStore.Cover(
                url,
                "$url?token=secret",
            ),
        )

        assertEquals(url, result?.url)
        assertNull(result?.largeUrl)
    }

    @Test
    fun persistentIndexIsolatesSources() {
        val store = CoverIndexStore(folder.newFolder())
        val domain = "example.org"
        val url = "https://example.org/a.jpg"

        val hosts = CoverIndexPolicy.allowedHosts(
            "SOURCE_A", domain,
        )

        assertTrue(
            store.put(
                "SOURCE_A", domain, 123L,
                url, null, hosts,
            ),
        )

        assertEquals(
            url,
            store.get(
                "SOURCE_A", domain, 123L, hosts,
            )?.url,
        )

        assertNull(
            store.get(
                "SOURCE_B", domain, 123L, hosts,
            ),
        )
    }
}
