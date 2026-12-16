package org.koitharu.kotatsu.local.data.output

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DownloadPageStoreTest {
	@get:Rule val folder = TemporaryFolder()
	private val url = "https://example.org/secret.jpg?token=sensitive"
	private val jpeg = byteArrayOf(-1, -40, -1, -32, 0, 16, 74, 70, 73, 70, -1, -39)

	@Test fun restartReusesOnlyThePreviouslyVerifiedPage() {
		val first = DownloadPageStore(folder.root, 15)
		val file = folder.newFile().apply { writeBytes(jpeg) }
		DownloadIntegrity.verifyImageFile(file)
		val saved = first.keepVerified(file, first.target(8, 1, url))
		assertFalse(file.exists())
		assertFalse(saved.name.contains("secret"))
		val second = DownloadPageStore(folder.root, 15)
		assertEquals(saved, second.find(second.target(8, 1, url)))
		assertNull(second.find(second.target(8, 2, url)))
		assertNull(second.find(second.target(9, 1, url)))
		assertNull(second.find(second.target(8, 1, "$url-2")))
		assertNull(second.find(DownloadPageStore(folder.root, 16).target(8, 1, url)))
		saved.writeBytes(jpeg.copyOf(8))
		assertNull(second.find(saved))
		assertFalse(saved.exists())
	}

	@Test fun cleanupOnlyExpiresOwnedCheckpoints() {
		val store = DownloadPageStore(folder.root, 15)
		val file = store.target(8, 1, url).apply { writeBytes(jpeg) }
		assertFalse(DownloadPageStore.expired(file))
		assertTrue(file.setLastModified(1000))
		assertTrue(DownloadPageStore.expired(file))
		assertNull(store.find(file))
		val other = File(folder.root, "personal.page").apply { writeBytes(jpeg); setLastModified(1000) }
		assertFalse(DownloadPageStore.expired(other))
	}
}
