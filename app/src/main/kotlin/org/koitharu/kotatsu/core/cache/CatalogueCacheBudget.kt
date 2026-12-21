package org.koitharu.kotatsu.core.cache

internal object CatalogueCacheBudget {

    const val MIB = 1024L * 1024L
    const val DEFAULT_MIB = 250

    val supportedSizes = listOf(
        100, 250, 500, 1024, 2048
    )

    data class Budget(
        val catalogues: Long,
        val coverIndex: Long,
        val remaining: Long,
    ) {
        val total: Long
            get() = catalogues + coverIndex + remaining

        val http: Long
            get() = total * 15L / 100L

        val pages: Long
            get() = total * 15L / 100L

        val favicons: Long
            get() = total * 2L / 100L

        val text: Long
            get() = total * 8L / 100L

        val images: Long
            get() = remaining - http - pages - favicons - text
    }

    fun normalize(value: Int): Int =
        if (value in supportedSizes) value else DEFAULT_MIB

    fun calculate(
        configuredMiB: Int,
        availableBytes: Long,
    ): Budget {
        val requested = normalize(configuredMiB) * MIB

        val effective = minOf(
            requested,
            availableBytes.coerceAtLeast(0L) / 10L,
        )

        val catalogues = minOf(
            50L * MIB,
            effective / 5L,
        )

        val coverIndex = minOf(
            10L * MIB,
            effective / 25L,
        )

        return Budget(
            catalogues = catalogues,
            coverIndex = coverIndex,
            remaining = effective - catalogues - coverIndex,
        )
    }
}
