package org.koitharu.kotatsu.local.data.output

import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ArchivePayloadTest {
	@get:Rule
	val tmp = TemporaryFolder()

	@Test
	fun onlyCompleteBatchesSucceed() {
		DownloadIntegrity.verifyBatch(1, 1)
		DownloadIntegrity.verifyBatch(3, 3)
		assertThrows(java.io.IOException::class.java) { DownloadIntegrity.verifyBatch(0, 1) }
		assertThrows(java.io.IOException::class.java) { DownloadIntegrity.verifyBatch(2, 3) }
	}

	@Test
	fun completeChapterSurvivesReopenAndEmptyPageFails() {
		val archive = tmp.newFile("chapter.cbz")
		val page = ByteArray(75000) { it.toByte() }
		fun write(second: ByteArray) {
			ZipOutputStream(archive.outputStream()).use { zip ->
				listOf(page, second).forEachIndexed { index, data ->
					zip.putNextEntry(ZipEntry("$index.jpg"))
					zip.write(data)
					zip.closeEntry()
				}
			}
		}
		write(page)
		DownloadIntegrity.verifyZipArchive(archive, minEntries = 2)
		java.util.zip.ZipFile(archive).use { zip ->
			for (index in 0..1) {
				zip.getInputStream(zip.getEntry("$index.jpg")).use {
					org.junit.Assert.assertArrayEquals(page, it.readBytes())
				}
			}
		}
		write(byteArrayOf())
		assertThrows(java.io.IOException::class.java) { DownloadIntegrity.verifyZipArchive(archive, 2) }
	}

	@Test
	fun `archive with intact directory but corrupted page is rejected`() {
		val archive = tmp.newFile("damaged.cbz")
		val page = byteArrayOf(1, 2, 3, 4)
		ZipOutputStream(archive.outputStream()).use { zip ->
			zip.putNextEntry(ZipEntry("1.jpg").apply {
				method = ZipEntry.STORED
				size = page.size.toLong()
				crc = java.util.zip.CRC32().apply { update(page) }.value
			})
			zip.write(page)
			zip.closeEntry()
		}
		DownloadIntegrity.verifyZipArchive(archive)
		val bytes = archive.readBytes()
		bytes[35] = 0 // First byte after the 30-byte local header and five-byte name.
		archive.writeBytes(bytes)
		assertThrows(java.io.IOException::class.java) { DownloadIntegrity.verifyZipArchive(archive) }
	}
}
