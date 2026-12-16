package org.koitharu.kotatsu.backups.data

import org.koitharu.kotatsu.backups.domain.BackupSection
import org.koitharu.kotatsu.core.exceptions.BadBackupFormatException

internal class RestoreSelection(selected: Set<BackupSection>) {
	private val pending = selected.toMutableSet()

	fun accept(section: BackupSection) {
		if (!pending.remove(section)) throw BadBackupFormatException(null)
	}

	fun finish() {
		if (pending.isNotEmpty()) throw BadBackupFormatException(null)
	}
}
