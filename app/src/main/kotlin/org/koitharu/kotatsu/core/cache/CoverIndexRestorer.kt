package org.koitharu.kotatsu.core.cache

internal object CoverIndexRestorer {

    data class Result(
        val url: String,
        val largeUrl: String?,
    )

    fun restore(
        source: String,
        expectedSource: String,
        currentCover: String?,
        currentLargeCover: String?,
        lookup: () -> CoverIndexStore.Cover?,
    ): Result? {
        if (source != expectedSource ||
            !currentCover.isNullOrBlank()
        ) {
            return null
        }

        val cached = lookup() ?: return null

        if (cached.url.isBlank()) {
            return null
        }

        return Result(
            url = cached.url,
            largeUrl = currentLargeCover
                ?.takeIf { it.isNotBlank() }
                ?: cached.largeUrl,
        )
    }
}