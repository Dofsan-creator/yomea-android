package org.koitharu.kotatsu.local

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.koitharu.kotatsu.core.model.UnknownMangaSource
import org.koitharu.kotatsu.core.prefs.DownloadFormat
import org.koitharu.kotatsu.core.util.ext.MimeType
import org.koitharu.kotatsu.local.data.input.LocalMangaParser
import org.koitharu.kotatsu.local.data.output.DownloadIntegrity
import org.koitharu.kotatsu.local.data.output.DownloadPageStore
import org.koitharu.kotatsu.local.data.output.LocalMangaOutput
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.parsers.model.MangaChapter
import java.io.File
import java.util.UUID
import java.util.zip.ZipFile

/** Run seed, commit and read in three different app processes using the same test UUID. */
class OfflineResumeTest {
	@Test fun restart() = runBlocking<Unit> {
		val args = InstrumentationRegistry.getArguments()
		val key = args.getString("fixture")?.let { UUID.fromString(it) } ?: UUID.randomUUID()
		val phase = args.getString("phase") ?: "all"
		require(phase in setOf("all", "seed", "commit", "read"))
		val cache = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
		val root = File(cache, "yomea-resume-test-$key")
		val chapters = (1..2).map {
			MangaChapter(it.toLong(), "Part $it", it.toFloat(), 0, "/$it", null, 0L, null, UnknownMangaSource)
		}
		val book = Manga(91L, "ResumeFixture", emptySet(), "/resume", "/resume", 0f, null, null,
			emptySet(), null, emptySet(), chapters = chapters, source = UnknownMangaSource)
		val store = DownloadPageStore(root, book.id)
		fun target(number: Int) = store.target(1, number.toLong(), "https://example.invalid/$number")
		fun png(width: Int): File {
			val file = File.createTempFile("img", ".png", root)
			val bitmap = Bitmap.createBitmap(width, 18, Bitmap.Config.ARGB_8888)
			file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
			bitmap.recycle()
			DownloadIntegrity.verifyImageFile(file)
			return file
		}
		// Loopback only. Close the sender halfway through a page, like a lost connection.
		fun receive(width: Int, cut: Boolean = false): File {
			val source = png(width)
			val data = source.readBytes()
			check(source.delete())
			val tmp = File.createTempFile("network", ".png", root)
			val loopback = java.net.InetAddress.getLoopbackAddress()
			java.net.ServerSocket(0, 1, loopback).use { server ->
				server.soTimeout = 5000
				val sender = kotlin.concurrent.thread {
					server.accept().use { peer ->
						peer.getOutputStream().write(data, 0, if (cut) data.size / 2 else data.size)
					}
				}
				java.net.Socket(loopback, server.localPort).use { client ->
					client.soTimeout = 5000
					tmp.outputStream().use { client.getInputStream().copyTo(it) }
				}
				sender.join(5000)
				check(!sender.isAlive)
			}
			try {
				DownloadIntegrity.verifyImageFile(tmp, data.size.toLong())
			} catch (e: java.io.IOException) {
				tmp.delete()
				throw e
			}
			return tmp
		}
		try {
			if (phase == "seed" || phase == "all") {
				assertTrue(root.mkdir())
				assertEquals(target(1), store.keepVerified(receive(21), target(1)))
				val failure = runCatching { store.keepVerified(receive(22, cut = true), target(2)) }.exceptionOrNull()
				assertTrue(failure is java.io.IOException)
				assertFalse(target(2).exists())
				assertFalse(File(root, book.title).exists())
				target(2).writeBytes(byteArrayOf(0, 1))
			}
			if (phase == "commit" || phase == "all") {
				val recovered = requireNotNull(store.find(target(1)))
				assertNull(store.find(target(2)))
				LocalMangaOutput.getOrCreate(root, book, DownloadFormat.MULTIPLE_CBZ).use { output ->
					for (chapter in chapters.withIndex()) {
						for (i in 1..2) {
							val file = if (chapter.index == 0 && i == 1) recovered else receive(20 + i + 2 * chapter.index)
							output.addPage(chapter, file, i - 1, MimeType("image/png"))
							check(file.delete())
						}
						assertTrue(output.flushChapter(chapter.value))
					}
					output.finish()
				}
			}
			if (phase == "read" || phase == "all") {
				val reader = LocalMangaParser(File(root, book.title))
				val restored = requireNotNull(reader.getManga(withDetails = true).manga.chapters)
				assertEquals(2, restored.size)
				for (chapter in restored) {
					val pages = reader.getPages(chapter)
					assertEquals(2, pages.size)
					assertTrue(pages.none { it.url.startsWith("http") })
				}
				val widths = root.walk().filter { it.extension == "cbz" }.flatMap { file ->
					ZipFile(file).use { zip ->
						zip.entries().asSequence().filter { it.name.endsWith(".png") }.map { entry ->
							zip.getInputStream(entry).use { BitmapFactory.decodeStream(it).width }
						}.toList()
					}
				}.sorted().toList()
				assertEquals(listOf(21, 22, 23, 24), widths)
			}
		} finally {
			if (phase == "read" || phase == "all") root.deleteRecursively()
		}
	}
}
