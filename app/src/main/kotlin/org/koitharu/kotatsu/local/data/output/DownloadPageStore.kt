package org.koitharu.kotatsu.local.data.output

import okio.ByteString.Companion.encodeUtf8
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Only complete image files are renamed. Raw URLs and tokens never appear in filenames. */
internal class DownloadPageStore(private val directory: File, private val mangaId: Long) {
	fun target(chapter: Long, page: Long, url: String): File {
		val key = "$mangaId/$chapter/$page/$url".encodeUtf8().sha256().hex()
		return File(directory, ".yomea-$key.page")
	}

	fun find(target: File): File? {
		if (!target.isFile) return null
		if (!expired(target)) {
			try {
				DownloadIntegrity.verifyImageFile(target)
				return target
			} catch (_: IOException) {
				// Drop damaged checkpoints, never a complete archive.
			}
		}
		target.delete()
		return null
	}

	/** The worker has checked image structure and Content-Length before calling this. */
	fun keepVerified(temp: File, target: File): File =
		if (temp.renameTo(target)) target else temp

	companion object {
		private val pattern = Regex("""\.yomea-[0-9a-f]{64}\.page""")
		private val lifetime = TimeUnit.DAYS.toMillis(2)

		fun expired(file: File): Boolean = pattern.matches(file.name) && file.isFile &&
			System.currentTimeMillis() - file.lastModified() > lifetime
	}
}
