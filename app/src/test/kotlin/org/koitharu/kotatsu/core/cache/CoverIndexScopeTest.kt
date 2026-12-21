package org.koitharu.kotatsu.core.cache

import org.junit.Assert.*
import org.junit.Test
import org.junit.Rule
import org.junit.rules.TemporaryFolder

class CoverIndexScopeTest {

    @get:Rule
    val folder = TemporaryFolder()

    private fun key(
        source: String = "MANGADEX",
        version: String = "100",
        revision: String = "abc",
        config: List<String> = listOf("language=fr"),
    ): String = CoverIndexScope.create(
        source, version, revision, config,
    )

    @Test
    fun stableKey() {
        assertEquals(key(), key())
        assertEquals(64, key().length)
    }

    @Test
    fun isolatesSources() {
        assertNotEquals(key(), key(source = "OTHER"))
    }

    @Test
    fun isolatesVersions() {
        assertNotEquals(key(), key(version = "101"))
    }

    @Test
    fun isolatesRevisions() {
        assertNotEquals(key(), key(revision = "def"))
    }

    @Test
    fun isolatesConfigurations() {
        assertNotEquals(
            key(),
            key(config = listOf("language=en")),
        )
    }

    @Test
    fun configurationOrderDoesNotMatter() {
        assertEquals(
            key(config = listOf("a=1", "b=2")),
            key(config = listOf("b=2", "a=1")),
        )
    }

    @Test
    fun avoidsAmbiguousConcatenation() {
        assertNotEquals(
            key(config = listOf("ab", "c")),
            key(config = listOf("a", "bc")),
        )
    }

    @Test
    fun persistentIndexRespectsScope() {
        val directory = folder.newFolder("index")
        val hosts = setOf("uploads.mangadex.org")
        val domain = "mangadex.org"
        val cover =
            "https://uploads.mangadex.org/covers/test.jpg"

        val original = key()
        val updated = key(version = "101")

        val writer = CoverIndexStore(directory)

        assertTrue(
            writer.put(
                original, domain, 123L,
                cover, null, hosts,
            )
        )

        val reader = CoverIndexStore(directory)

        assertEquals(
            cover,
            reader.get(
                original, domain, 123L, hosts,
            )?.url,
        )

        assertNull(
            reader.get(
                updated, domain, 123L, hosts,
            ),
        )

        assertNull(
            reader.get(
                "MANGADEX", domain, 123L, hosts,
            ),
        )
    }
}