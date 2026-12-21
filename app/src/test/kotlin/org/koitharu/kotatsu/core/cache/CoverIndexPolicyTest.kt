package org.koitharu.kotatsu.core.cache

import org.junit.Assert.*
import org.junit.Test

class CoverIndexPolicyTest {

    private val host = "https://uploads.mangadex.org"

    private val path =
        "/covers/12345678-1234-1234-1234-123456789abc/" +
        "abcdef12-1234-1234-1234-123456789abc.jpg"

    private val cover = host + path

    @Test
    fun acceptsOriginalCover() {
        assertEquals(
            cover,
            CoverIndexPolicy.mangaDexCover(cover),
        )
    }

    @Test
    fun acceptsThumbnail256() {
        val url = "$cover.256.jpg"
        assertEquals(url, CoverIndexPolicy.mangaDexCover(url))
    }

    @Test
    fun acceptsThumbnail512() {
        val url = "$cover.512.jpg"
        assertEquals(url, CoverIndexPolicy.mangaDexCover(url))
    }

    @Test
    fun rejectsHttp() {
        assertNull(
            CoverIndexPolicy.mangaDexCover(
                cover.replace("https:", "http:"),
            ),
        )
    }

    @Test
    fun rejectsForeignHosts() {
        for (domain in listOf(
            "example.com",
            "uploads.mangadex.org.example.com",
            "api.mangadex.org",
            "cdn.uploads.mangadex.org",
            "127.0.0.1",
        )) {
            assertNull(
                CoverIndexPolicy.mangaDexCover(
                    "https://$domain$path",
                ),
            )
        }
    }

    @Test
    fun rejectsQueryParameters() {
        assertNull(
            CoverIndexPolicy.mangaDexCover("$cover?token=test"),
        )
    }

    @Test
    fun rejectsUserInfo() {
        assertNull(
            CoverIndexPolicy.mangaDexCover(
                "https://user:pass@uploads.mangadex.org$path",
            ),
        )
    }

    @Test
    fun rejectsFragment() {
        assertNull(
            CoverIndexPolicy.mangaDexCover("$cover#fragment"),
        )
    }

    @Test
    fun rejectsUnexpectedPort() {
        assertNull(
            CoverIndexPolicy.mangaDexCover(
                "$host:8443$path",
            ),
        )
    }

    @Test
    fun rejectsInvalidPaths() {
        for (url in listOf(
            "$host/account/private.jpg",
            "$host/covers/test.jpg",
            "$host/../$path",
            "$host%2F$path",
            "$cover.exe",
            "$cover.1024.jpg",
        )) {
            assertNull(CoverIndexPolicy.mangaDexCover(url))
        }
    }

    @Test
    fun rejectsBlankAndMalformedUrls() {
        for (url in listOf(
            null,
            "",
            " ",
            "not-a-url",
            "$cover\n",
            "$cover ",
        )) {
            assertNull(CoverIndexPolicy.mangaDexCover(url))
        }
    }

    @Test
    fun validatesBothStoredCoverUrls() {
        val invalid = "$cover?token=test"

        assertNull(
            CoverIndexPolicy.mangaDexEntry(
                CoverIndexStore.Cover(invalid, cover),
            ),
        )

        val result = CoverIndexPolicy.mangaDexEntry(
            CoverIndexStore.Cover(cover, invalid),
        )

        assertEquals(cover, result?.url)
        assertNull(result?.largeUrl)

        val valid = CoverIndexPolicy.mangaDexEntry(
            CoverIndexStore.Cover(cover, "$cover.512.jpg"),
        )

        assertEquals("$cover.512.jpg", valid?.largeUrl)
    }
}