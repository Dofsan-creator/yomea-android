package org.koitharu.kotatsu.backups.ui.restore

import org.koitharu.kotatsu.backups.domain.BackupSection

/** Favourites depend on categories, including the initial selection. */
internal fun MutableMap<BackupSection, BackupSectionModel>.validateRestoreSelection() {
    val favourites = this[BackupSection.FAVOURITES] ?: return
    val categoriesSelected = this[BackupSection.CATEGORIES]?.isChecked == true
    this[BackupSection.FAVOURITES] = favourites.copy(
        isEnabled = categoriesSelected,
        isChecked = categoriesSelected && favourites.isChecked,
    )
}
