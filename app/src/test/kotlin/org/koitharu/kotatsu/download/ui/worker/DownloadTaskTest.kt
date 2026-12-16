package org.koitharu.kotatsu.download.ui.worker

import org.junit.Assert.assertEquals
import org.junit.Test
import org.koitharu.kotatsu.core.prefs.DownloadFormat
import java.io.File

class DownloadTaskTest {
	@Test fun largeSelectionsAreBoundedAndPreserveNetworkPolicy() {
		fun task(ids: LongArray?) = DownloadTask(42, true, false, ids, File("é".repeat(240)), DownloadFormat.SINGLE_CBZ, false)
		val ids = LongArray(3500) { it.toLong() }
		val parts = task(ids + ids).batches()
		assertEquals(ids.toList(), parts.flatMap { batch ->
			val decoded = DownloadTask(batch.toData())
			assertEquals(batch, decoded)
			decoded.chaptersIds!!.toList()
		})
		assertEquals(emptyList<DownloadTask>(), task(longArrayOf()).batches())
		assertEquals(listOf(task(null)), task(null).batches())
	}

	@Test fun languageAndDownloadPolicy() {
		assertEquals(true, org.koitharu.kotatsu.settings.sources.catalog.matchesLanguage("fr-CA", "fr"))
		assertEquals(false, org.koitharu.kotatsu.settings.sources.catalog.matchesLanguage("en", "fr"))
		assertEquals(false, permitsDownload("TOOMICSFR"))
		assertEquals(true, permitsDownload("PEPPER_CARROT_FR"))
	}
	@Test
	fun networkChangePreservesQueuedSelectionAndDestination() {
		fun task(metered: Boolean) = DownloadTask(
			mangaId = 92L,
			isPaused = true,
			isSilent = true,
			chaptersIds = longArrayOf(11, 18, 29),
			destination = File("library"),
			format = DownloadFormat.MULTIPLE_CBZ,
			allowMeteredNetwork = metered,
		)
		val original = task(false).toData()
		assertEquals(task(false), DownloadTask(original))
		val enabled = DownloadTask.updateNetworkPolicy(original, true)
		assertEquals(task(true), DownloadTask(enabled))
		assertEquals(task(false), DownloadTask(DownloadTask.updateNetworkPolicy(enabled, false)))
	}
}
