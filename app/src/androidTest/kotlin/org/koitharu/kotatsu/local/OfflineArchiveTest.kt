package org.koitharu.kotatsu.local

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.koitharu.kotatsu.core.model.UnknownMangaSource
import org.koitharu.kotatsu.core.prefs.DownloadFormat
import org.koitharu.kotatsu.core.util.ext.MimeType
import org.koitharu.kotatsu.local.data.input.LocalMangaParser
import org.koitharu.kotatsu.local.data.output.LocalMangaOutput
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.parsers.model.MangaChapter
import java.io.File
import java.util.zip.ZipFile
import kotlin.io.path.createTempDirectory

class OfflineArchiveTest {
	@Test fun appendSparseChaptersAfterReordering() = runBlocking<Unit> {
		val cache = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
		val root = createTempDirectory(cache.toPath(), "offline-append-").toFile()
		try {
			val chapters = (1..5).map {
				MangaChapter(it.toLong(), "Part $it", it.toFloat(), 0, "/$it", null, 0L, null, UnknownMangaSource)
			}
			val book = Manga(82L, "Sparse", emptySet(), "/fixture", "/fixture", 0f, null, null,
				emptySet(), null, emptySet(), chapters = chapters, source = UnknownMangaSource)
			val file = File(root, "image.png")
			for ((number, slot) in listOf(5 to 4, 1 to 0, 3 to 4)) {
				val bitmap = Bitmap.createBitmap(20 + number, 20, Bitmap.Config.ARGB_8888)
				file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
				bitmap.recycle()
				LocalMangaOutput.getOrCreate(root, book, DownloadFormat.SINGLE_CBZ).use { output ->
					if (number == 5) output.addCover(file, MimeType("image/png"))
					output.addPage(IndexedValue(slot, chapters[number - 1]), file, 0, MimeType("image/png"))
					output.mergeWithExisting()
					output.finish()
				}
			}
			val archive = root.listFiles()!!.single { it.extension == "cbz" }
			val reader = LocalMangaParser(archive)
			val actual = reader.getManga(withDetails = true).manga.chapters.orEmpty()
			assertEquals(listOf(1L, 3L, 5L), actual.map { it.id })
			ZipFile(archive).use { zip ->
				val index = org.koitharu.kotatsu.local.data.MangaIndex(
					zip.getInputStream(zip.getEntry("index.json")).bufferedReader().use { it.readText() })
				check(zip.getEntry(requireNotNull(index.getCoverEntry())) != null)
				for (chapter in actual) {
					assertEquals(1, reader.getPages(chapter).size)
					val pattern = index.getChapterNamesPattern(chapter)
					val entry = zip.entries().asSequence().single { it.name.substringBefore('.').matches(pattern) }
					assertEquals(20 + chapter.id.toInt(), zip.getInputStream(entry).use { BitmapFactory.decodeStream(it).width })
				}
			}
		} finally {
			root.deleteRecursively()
		}
	}
	@Test fun singleArchive() = verify(DownloadFormat.SINGLE_CBZ, 1)
	@Test fun multipleArchives() = verify(DownloadFormat.MULTIPLE_CBZ, 3)

	private fun verify(format: DownloadFormat, count: Int) = runBlocking<Unit> {
		val cache = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
		val root = createTempDirectory(cache.toPath(), "offline-test-").toFile()
		try {
			val chapters = (1..count).map {
				MangaChapter(it.toLong(), "Part $it", it.toFloat(), 0, "/$it", null, 0L, null, UnknownMangaSource)
			}
			val book = Manga(81L, "Fixture", emptySet(), "/fixture", "/fixture", 0f, null, null,
				emptySet(), null, emptySet(), chapters = chapters, source = UnknownMangaSource)
			val output = LocalMangaOutput.getOrCreate(root, book, format)
			val image = File(root, "temp.png")
			output.use {
				for (chapter in chapters.withIndex()) {
					for (page in 0..1) {
						val bitmap = Bitmap.createBitmap(24 + page, 32, Bitmap.Config.ARGB_8888)
						image.outputStream().use { stream -> check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) }
						bitmap.recycle()
						output.addPage(chapter, image, page, MimeType("image/png"))
					}
					output.flushChapter(chapter.value)
				}
				output.finish()
			}
			check(image.delete())
			val reader = LocalMangaParser(output.rootFile)
			val restored = requireNotNull(reader.getManga(withDetails = true).manga.chapters)
			assertEquals(count, restored.size)
			for (chapter in restored) {
				val pages = reader.getPages(chapter)
				assertEquals(2, pages.map { it.url }.distinct().size)
				assertTrue(pages.none { it.url.startsWith("http") })
			}
			val archives = root.walkTopDown().filter { it.extension == "cbz" }.toList()
			assertEquals(count, archives.size)
			for (file in archives) ZipFile(file).use { zip ->
				val widths = zip.entries().asSequence().filter { it.name.endsWith(".png") }.map { entry ->
					zip.getInputStream(entry).use { BitmapFactory.decodeStream(it).width }
				}.toList()
				assertEquals(listOf(24, 25), widths)
			}
		} finally {
			root.deleteRecursively()
		}
	}
}
