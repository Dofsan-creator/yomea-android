package org.koitharu.kotatsu.local.data

import org.koitharu.kotatsu.local.data.output.DownloadPageStore
import java.io.File
import java.io.FileFilter

class TempFileFilter : FileFilter {

	override fun accept(file: File): Boolean {
		return file.name.endsWith(".tmp", ignoreCase = true) || DownloadPageStore.expired(file)
	}
}
