package org.koitharu.kotatsu.backups.data

import org.junit.Assert.assertThrows
import org.junit.Test
import org.koitharu.kotatsu.backups.domain.BackupSection
import org.koitharu.kotatsu.core.exceptions.BadBackupFormatException
import java.util.zip.ZipEntry

class RestoreSelectionTest {
	private val sections = setOf(BackupSection.HISTORY, BackupSection.FAVOURITES)

	@Test
	fun repeatedImportsAllowRepackedSectionsInEitherOrder() {
		repeat(2) {
			val selection = RestoreSelection(sections)
			selection.accept(requireNotNull(BackupSection.of(ZipEntry("redo/favourites.json"))))
			selection.accept(requireNotNull(BackupSection.of(ZipEntry("history"))))
			selection.finish()
		}
	}

	@Test
	fun missingOrRepeatedSectionsFail() {
		val selection = RestoreSelection(sections)
		selection.accept(BackupSection.HISTORY)
		assertThrows(BadBackupFormatException::class.java) { selection.finish() }
		assertThrows(BadBackupFormatException::class.java) { selection.accept(BackupSection.HISTORY) }
	}
}
