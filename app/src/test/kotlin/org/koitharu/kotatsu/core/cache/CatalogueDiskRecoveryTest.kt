package org.koitharu.kotatsu.core.cache

import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CatalogueDiskRecoveryTest {

    @get:Rule
    val folder = TemporaryFolder()

    private fun store(directory: File) =
        CatalogueDiskStore(
            directory = directory,
            clock = { 1000L },
        )

    private fun target(directory: File): File =
        directory.listFiles()!!.single {
            it.extension == "catalogue"
        }

    @Test
    fun restoresBackupWhenTargetIsMissing() {
        val directory = folder.newFolder()
        assertTrue(store(directory).put("key", "original"))

        val target = target(directory)
        val backup = File(directory, "${target.name}.bak")

        assertTrue(target.renameTo(backup))

        val recovered = store(directory)

        assertEquals("original", recovered.get("key")?.payload)
        assertFalse(backup.exists())
    }

    @Test
    fun keepsCommittedTargetOverOldBackup() {
        val directory = folder.newFolder()
        val initial = store(directory)

        assertTrue(initial.put("key", "new"))

        val target = target(directory)
        val backup = File(directory, "${target.name}.bak")
        backup.writeText("1000\nold")

        val recovered = store(directory)

        assertEquals("new", recovered.get("key")?.payload)
        assertFalse(backup.exists())
    }

    @Test
    fun removesAbandonedTemporaryFiles() {
        val directory = folder.newFolder()

        val temporary = File.createTempFile(
            "catalogue-", ".tmp", directory
        )

        temporary.writeText("unfinished")

        store(directory)

        assertFalse(temporary.exists())
    }

    @Test
    fun preservesUnrelatedFiles() {
        val directory = folder.newFolder()

        val unrelated = File(directory, "unrelated.bak")
        unrelated.writeText("keep")

        store(directory).clear()

        assertTrue(unrelated.exists())
        assertEquals("keep", unrelated.readText())
    }

    @Test
    fun removedEntryCannotReturnFromBackup() {
        val directory = folder.newFolder()
        val initial = store(directory)

        assertTrue(initial.put("key", "original"))

        val target = target(directory)
        val backup = File(directory, "${target.name}.bak")

        target.copyTo(backup)

        initial.remove("key")

        assertNull(store(directory).get("key"))
        assertFalse(backup.exists())
    }
}