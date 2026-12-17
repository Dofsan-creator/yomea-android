package org.koitharu.kotatsu.backups.ui.restore

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.koitharu.kotatsu.backups.domain.BackupSection

class RestoreUiSelectionTest {
    private fun entry(section: BackupSection, selected: Boolean = true) =
        BackupSectionModel(section, selected, true)

    @Test fun missingCategoriesDisablesFavouritesFromStart() {
        val selection = mutableMapOf(BackupSection.FAVOURITES to entry(BackupSection.FAVOURITES))
        selection.validateRestoreSelection()
        assertFalse(selection.getValue(BackupSection.FAVOURITES).isEnabled)
        assertFalse(selection.getValue(BackupSection.FAVOURITES).isChecked)
    }

    @Test fun changingCategoriesCannotSilentlyReenableImport() {
        val selection = mutableMapOf(
            BackupSection.FAVOURITES to entry(BackupSection.FAVOURITES),
            BackupSection.CATEGORIES to entry(BackupSection.CATEGORIES),
        )
        selection.validateRestoreSelection()
        assertTrue(selection.getValue(BackupSection.FAVOURITES).isChecked)
        selection[BackupSection.CATEGORIES] = entry(BackupSection.CATEGORIES, false)
        selection.validateRestoreSelection()
        assertFalse(selection.getValue(BackupSection.FAVOURITES).isChecked)
        selection[BackupSection.CATEGORIES] = entry(BackupSection.CATEGORIES)
        selection.validateRestoreSelection()
        assertTrue(selection.getValue(BackupSection.FAVOURITES).isEnabled)
        assertFalse(selection.getValue(BackupSection.FAVOURITES).isChecked)
    }
}
