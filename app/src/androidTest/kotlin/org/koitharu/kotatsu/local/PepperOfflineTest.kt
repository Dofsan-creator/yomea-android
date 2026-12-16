package org.koitharu.kotatsu.local

import android.graphics.BitmapFactory
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import okhttp3.CookieJar
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.koitharu.kotatsu.core.parser.bundle.ActiveParsers
import org.koitharu.kotatsu.core.prefs.DownloadFormat
import org.koitharu.kotatsu.core.util.ext.MimeType
import org.koitharu.kotatsu.local.data.input.LocalMangaParser
import org.koitharu.kotatsu.local.data.output.DownloadIntegrity
import org.koitharu.kotatsu.local.data.output.DownloadPageStore
import org.koitharu.kotatsu.local.data.output.LocalMangaOutput
import org.koitharu.kotatsu.parsers.MangaLoaderContext
import org.koitharu.kotatsu.parsers.bitmap.Bitmap
import org.koitharu.kotatsu.parsers.config.ConfigKey
import org.koitharu.kotatsu.parsers.config.MangaSourceConfig
import org.koitharu.kotatsu.parsers.model.*
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.zip.ZipFile

/** Opt-in only. The read phase does not create a network client. */
class PepperOfflineTest {
	@Test fun episodes() = runBlocking<Unit> {
		val args = InstrumentationRegistry.getArguments()
		assumeTrue(args.getString("pepper") == "1")
		val id = UUID.fromString(args.getString("fixture"))
		val root = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "pepper-test-$id")
		val phase = args.getString("phase")
		val counts = File(root, "counts")
		if (phase == "read") {
			val expected = counts.readLines().map { it.toInt() }
			val archive = root.listFiles()!!.single { it.extension == "cbz" }
			val reader = LocalMangaParser(archive)
			val chapters = requireNotNull(reader.getManga(withDetails = true).manga.chapters)
			check(chapters.size == 2 && expected.size == 2)
			for ((i, chapter) in chapters.withIndex()) {
				val pages = reader.getPages(chapter)
				check(pages.size == expected[i] && pages.none { it.url.startsWith("http") })
			}
			ZipFile(archive).use { zip ->
				val entries = zip.entries().asSequence().filter { it.name != "index.json" }.toList()
				check(entries.size == expected.sum())
				for (entry in entries) zip.getInputStream(entry).use {
					requireNotNull(BitmapFactory.decodeStream(it)).recycle()
				}
			}
			android.util.Log.i("YomeaAudit", "Offline pages $expected")
			check(root.deleteRecursively())
			return@runBlocking
		}
		require(phase == "seed" || phase == "commit")
		if (phase == "seed") check(root.mkdir())
		val loader = Loader()
		val bundle = ActiveParsers.bundle
		val parser = bundle.newParser(requireNotNull(bundle.findSource("PEPPER_CARROT_FR")), loader)
		val item = parser.getList(0, SortOrder.UPDATED, MangaListFilter()).single()
		check(parser.getList(0, SortOrder.UPDATED, MangaListFilter(query = "David Revoy")).single().id == item.id)
		val book = parser.getDetails(item)
		val store = DownloadPageStore(root, book.id)
		val expected = mutableListOf<Int>()
		for ((i, chapter) in requireNotNull(book.chapters).take(2).withIndex()) {
			val pages = parser.getPages(chapter)
			check(pages.size > 1)
			expected.add(pages.size)
			val files = pages.mapIndexed { j, page ->
				val url = parser.getPageUrl(page)
				val target = store.target(chapter.id, page.id, url)
				val cached = store.find(target)
				if (phase == "commit" && i == 0 && j == 0) check(cached != null)
				val file = cached ?: loader.httpClient.newCall(Request.Builder().url(url).build()).execute().use { response ->
					check(response.isSuccessful) { "HTTP ${response.code}" }
					val body = requireNotNull(response.body)
					val temp = File.createTempFile("page", ".tmp", root)
					temp.outputStream().use { body.byteStream().copyTo(it) }
					DownloadIntegrity.verifyImageFile(temp, body.contentLength())
					store.keepVerified(temp, target)
				}
				if (phase == "seed") return@runBlocking
				file
			}
			LocalMangaOutput.getOrCreate(root, book, DownloadFormat.SINGLE_CBZ).use { output ->
				for ((j, file) in files.withIndex()) {
					val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
					BitmapFactory.decodeFile(file.path, options)
					output.addPage(IndexedValue(i, chapter), file, j, MimeType(requireNotNull(options.outMimeType)))
				}
				output.mergeWithExisting()
				output.finish()
			}
			files.forEach { it.delete() }
		}
		counts.writeText(expected.joinToString("\n"))
	}

	private class Loader : MangaLoaderContext() {
		override val httpClient = OkHttpClient.Builder().followRedirects(false)
			.connectTimeout(25, TimeUnit.SECONDS).readTimeout(45, TimeUnit.SECONDS)
			.addInterceptor { chain ->
				val request = chain.request()
				check(request.url.isHttps && request.url.host == "www.peppercarrot.com")
				chain.proceed(request.newBuilder().header("User-Agent", getDefaultUserAgent()).build())
			}.build()
		override val cookieJar = CookieJar.NO_COOKIES
		override val parsers get() = ActiveParsers.bundle
		override suspend fun evaluateJs(script: String): String? = null
		override suspend fun evaluateJs(baseUrl: String, script: String, timeout: Long): String? = null
		override fun getConfig(source: MangaSource): MangaSourceConfig = object : MangaSourceConfig {
			override fun <T> get(key: ConfigKey<T>): T = key.defaultValue
		}
		override fun getDefaultUserAgent() = "Yomea/0.1.2 (French reader test)"
		override fun redrawImageResponse(response: Response, redraw: (image: Bitmap) -> Bitmap) = response
		override fun createBitmap(width: Int, height: Int): Bitmap = error("Unexpected bitmap")
	}
}
