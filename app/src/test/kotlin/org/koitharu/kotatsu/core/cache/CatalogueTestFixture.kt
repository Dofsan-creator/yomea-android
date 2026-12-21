package org.koitharu.kotatsu.core.cache

import org.koitharu.kotatsu.core.model.MangaSource
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.parsers.model.MangaTag

internal object CatalogueTestFixture {

    const val SOURCE = "MANGADEX"

    fun manga(title: String = "Test Manga"): Manga {
        val source = MangaSource(SOURCE)
        return Manga(
            id = 123L,
            title = title,
            altTitles = setOf("Alternative title"),
            url = "/manga/123",
            publicUrl = "https://example.org/manga/123",
            rating = 4.5f,
            contentRating = null,
            coverUrl = "https://example.org/cover.jpg",
            largeCoverUrl = "https://example.org/large.jpg",
            tags = setOf(
                MangaTag("Action", "action", source)
            ),
            state = null,
            authors = setOf("Test Author"),
            source = source,
        )
    }
}
