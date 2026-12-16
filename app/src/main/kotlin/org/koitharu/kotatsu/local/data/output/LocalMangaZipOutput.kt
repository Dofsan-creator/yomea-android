package org.koitharu.kotatsu.local.data.output

import androidx.annotation.WorkerThread
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.internal.closeQuietly
import org.koitharu.kotatsu.core.model.isLocal
import org.koitharu.kotatsu.core.util.MimeTypes
import org.koitharu.kotatsu.core.util.ext.MimeType
import org.koitharu.kotatsu.core.util.ext.deleteAwait
import org.koitharu.kotatsu.core.util.ext.readText
import org.koitharu.kotatsu.core.zip.ZipOutput
import org.koitharu.kotatsu.local.data.MangaIndex
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.parsers.model.MangaChapter
import java.io.File
import java.util.zip.ZipFile

class LocalMangaZipOutput(
	rootFile: File,
	manga: Manga,
) : LocalMangaOutput(rootFile) {

	private val output = ZipOutput(File(rootFile.path + ".tmp"), java.util.zip.Deflater.BEST_SPEED)
	private val reserved = HashSet<String>()
	private val existing = HashSet<Long>()
	private val slots = HashMap<Long, Int>()
	private var previousCover: String? = null
	private var coverReplaced = false
	private val index = MangaIndex(null)
	private val mutex = Mutex()

	init {
		if (!manga.isLocal) {
			if (rootFile.isFile) {
				ZipFile(rootFile).use { zip ->
					val entry = zip.getEntry(ENTRY_NAME_INDEX) ?: throw java.io.IOException("Missing index")
					index.setFrom(MangaIndex(zip.readText(entry)))
				}
				val original = index.getMangaInfo()
				if (original?.id != manga.id) throw java.io.IOException("Invalid manga index")
				previousCover = index.getCoverEntry()
				for (chapter in original.chapters.orEmpty()) {
					existing.add(chapter.id)
					reserved.add(index.getChapterNamesPattern(chapter).pattern)
				}
			}
			index.setMangaInfo(manga)
		}
	}

	override suspend fun mergeWithExisting() = mutex.withLock {
		if (rootFile.exists()) {
			runInterruptible(Dispatchers.IO) {
				mergeWith(rootFile)
			}
		}
	}

	override suspend fun addCover(file: File, type: MimeType?) = mutex.withLock {
		val name = buildString {
			append(FILENAME_PATTERN.format(0, 0, 0))
			MimeTypes.getExtension(type)?.let { ext ->
				append('.')
				append(ext)
			}
		}
		runInterruptible(Dispatchers.IO) {
			output.put(name, file)
		}
		index.setCoverEntry(name)
		coverReplaced = true
	}

	override suspend fun addPage(chapter: IndexedValue<MangaChapter>, file: File, pageNumber: Int, type: MimeType?) =
		mutex.withLock {
			val name = buildString {
				val slot = slots.getOrPut(chapter.value.id) {
					if (chapter.value.id in existing) throw java.io.IOException("Chapter already archived")
					var candidate = chapter.index
					while (!reserved.add("%08d_%04d\\d{4}".format(chapter.value.branch.hashCode(), candidate + 1))) candidate++
					candidate
				}
				append(FILENAME_PATTERN.format(chapter.value.branch.hashCode(), slot + 1, pageNumber))
				MimeTypes.getExtension(type)?.let { ext ->
					append('.')
					append(ext)
				}
			}
			runInterruptible(Dispatchers.IO) {
				if (!output.put(name, file)) throw java.io.IOException("Duplicate page $name")
			}
			index.addChapter(IndexedValue(slots.getValue(chapter.value.id), chapter.value), null)
		}

	override suspend fun flushChapter(chapter: MangaChapter): Boolean = false

	override suspend fun discardChapter(chapter: MangaChapter) = Unit

	override suspend fun finish() = mutex.withLock {
		runInterruptible(Dispatchers.IO) {
			output.use { output ->
				output.put(ENTRY_NAME_INDEX, index.toString())
				output.finish()
			}
			DownloadIntegrity.verifyZipArchive(
				file = output.file,
				minEntries = 1,
				requireEntry = ENTRY_NAME_INDEX,
			)
			DownloadIntegrity.replaceFileAtomically(output.file, rootFile)
		}
		Unit
	}

	override suspend fun cleanup() = mutex.withLock {
		output.file.deleteAwait()
		Unit
	}

	override fun close() {
		output.close()
	}

	@WorkerThread
	private fun mergeWith(other: File) {
		// The original index already contains the exact filenames, including gaps in the selection.
		ZipFile(other).use { zip ->
			for (entry in zip.entries()) {
				if (entry.name == ENTRY_NAME_INDEX || (coverReplaced && entry.name == previousCover)) continue
				if (!output.copyEntryFrom(zip, entry)) throw java.io.IOException("Duplicate entry: ${entry.name}")
			}
		}
	}

	companion object {

		private const val FILENAME_PATTERN = "%08d_%04d%04d"

		suspend fun filterChapters(file: File, manga: Manga, idsToRemove: Set<Long>) =
			runInterruptible(Dispatchers.IO) {
				val subject = LocalMangaZipOutput(file, manga)
				try {
					ZipFile(subject.rootFile).use { zip ->
						val index = MangaIndex(zip.readText(zip.getEntry(ENTRY_NAME_INDEX)))
						idsToRemove.forEach { id -> index.removeChapter(id) }
						val patterns = requireNotNull(index.getMangaInfo()?.chapters).map {
							index.getChapterNamesPattern(it)
						}
						val coverEntryName = index.getCoverEntry()
						for (entry in zip.entries()) {
							when {
								entry.name == ENTRY_NAME_INDEX -> {
									subject.output.put(ENTRY_NAME_INDEX, index.toString())
								}

								entry.isDirectory -> {
									subject.output.addDirectory(entry.name)
								}

								entry.name == coverEntryName -> {
									subject.output.copyEntryFrom(zip, entry)
								}

								else -> {
									val name = entry.name.substringBefore('.')
									if (patterns.any { it.matches(name) }) {
										subject.output.copyEntryFrom(zip, entry)
									}
								}
							}
						}
						subject.output.finish()
						subject.output.close()
					}
					DownloadIntegrity.verifyZipArchive(
						file = subject.output.file,
						minEntries = 1,
						requireEntry = ENTRY_NAME_INDEX,
					)
					DownloadIntegrity.replaceFileAtomically(subject.output.file, subject.rootFile)
				} catch (e: Throwable) {
					subject.closeQuietly()
					try {
						subject.output.file.delete()
					} catch (e2: Throwable) {
						e.addSuppressed(e2)
					}
					throw e
				}
			}
	}
}
