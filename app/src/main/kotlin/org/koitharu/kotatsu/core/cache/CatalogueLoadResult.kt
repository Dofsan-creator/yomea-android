package org.koitharu.kotatsu.core.cache

import org.koitharu.kotatsu.parsers.model.Manga

internal data class CatalogueLoadResult(
    val items: List<Manga>,
    val offline: Boolean = false,
)
