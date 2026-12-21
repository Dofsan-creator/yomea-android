package org.koitharu.kotatsu.core.cache

import java.io.File
import java.security.MessageDigest

/**
 * Bounded disk storage for reloadable catalogue data.
 * Keys must include the source and parser revision.
 */
internal class CatalogueDiskStore(
    private val directory: File,
    private var maxBytes: Long = 50L * 1024 * 1024,
    private val ttlMillis: Long = 6L * 60 * 60 * 1000,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    init {
        require(maxBytes > 0)
        require(ttlMillis > 0)
        recoverFiles()
    }

    data class Entry(
        val payload: String,
        val savedAt: Long,
        val isFresh: Boolean,
    )

    @Synchronized
    fun get(key: String, maxAgeMillis: Long? = null): Entry? {
        val file = fileOf(key)
        return try {
            if (!file.isFile) return null
            if (file.length() > maxBytes) {
                file.delete()
                return null
            }

            val raw = file.readText(Charsets.UTF_8)
            val separator = raw.indexOf('\n')
            require(separator > 0)

            val savedAt = raw.substring(0, separator).toLong()
            val now = clock()
            require(savedAt >= 0 && savedAt <= now)

            if (maxAgeMillis != null &&
                now - savedAt >= maxAgeMillis
            ) {
                remove(key)
                return null
            }

            val payload = raw.substring(separator + 1)
            require(payload.isNotBlank())

            file.setLastModified(now)

            Entry(
                payload = payload,
                savedAt = savedAt,
                isFresh = now - savedAt < ttlMillis,
            )
        } catch (_: Exception) {
            file.delete()
            null
        }
    }

    @Synchronized
    fun put(key: String, payload: String): Boolean {
        if (payload.isBlank()) return false

        val bytes = "${clock()}\n$payload"
            .toByteArray(Charsets.UTF_8)

        if (bytes.size.toLong() > maxBytes) return false

        return try {
            if (!directory.isDirectory && !directory.mkdirs()) {
                return false
            }

            val target = fileOf(key)
            val temporary = File.createTempFile(
                "catalogue-", ".tmp", directory
            )

            try {
                temporary.outputStream().use {
                    it.write(bytes)
                    it.fd.sync()
                }

                if (!replaceFile(temporary, target)) {
                    return false
                }

                target.setLastModified(clock())
                trim(target)
                target.isFile
            } finally {
                temporary.delete()
            }
        } catch (_: Exception) {
            false
        }
    }

    @Synchronized
    fun remove(key: String) {
        val target = fileOf(key)
        File(directory, "${target.name}.bak").delete()
        target.delete()
    }

    @Synchronized
    fun clear() {
        directory.listFiles()?.forEach { file ->
            if (file.isFile &&
                Regex("^[0-9a-f]{64}\\.catalogue(\\.bak)?$")
                    .matches(file.name)
            ) {
                file.delete()
            }
        }
    }

    @Synchronized
    fun sizeBytes(): Long = entries().sumOf { it.length() }

    @Synchronized
    fun resize(newMaxBytes: Long): Long {
        require(newMaxBytes >= 0)
        maxBytes = newMaxBytes
        trim(null)
        return sizeBytes()
    }

    @Synchronized
    fun capacityBytes(): Long = maxBytes

    @Synchronized
    fun trimToCapacity(): Long {
        trim(null)
        return sizeBytes()
    }

    private fun replaceFile(
        temporary: File,
        target: File,
    ): Boolean {
        val backup = File(directory, "${target.name}.bak")

        if (backup.exists()) return false

        if (temporary.renameTo(target)) return true
        if (!target.isFile) return false
        if (!target.renameTo(backup)) return false

        var replaced = false

        try {
            replaced = temporary.renameTo(target)
            return replaced
        } finally {
            if (replaced) {
                backup.delete()
            } else if (!target.exists()) {
                backup.renameTo(target)
            }
        }
    }

    private fun recoverFiles() {
        val backupPattern =
            Regex("^[0-9a-f]{64}\\.catalogue\\.bak$")

        val temporaryPattern =
            Regex("^catalogue-[0-9]+\\.tmp$")

        directory.listFiles()?.forEach { file ->
            if (!file.isFile) return@forEach

            when {
                backupPattern.matches(file.name) -> {
                    val target = File(
                        directory,
                        file.name.removeSuffix(".bak")
                    )

                    if (target.isFile) {
                        file.delete()
                    } else {
                        file.renameTo(target)
                    }
                }

                temporaryPattern.matches(file.name) -> {
                    file.delete()
                }
            }
        }
    }

    private fun trim(protectedFile: File?) {
        val files = entries().sortedBy { it.lastModified() }
        var size = files.sumOf { it.length() }

        for (file in files) {
            if (size <= maxBytes) break
            if (file == protectedFile) continue

            val length = file.length()
            if (file.delete()) size -= length
        }
    }

    private fun entries(): List<File> =
        directory.listFiles { file ->
            file.isFile && Regex("^[0-9a-f]{64}\\.catalogue$").matches(file.name)
        }?.toList().orEmpty()

    private fun fileOf(key: String): File {
        val hash = MessageDigest.getInstance("SHA-256")
            .digest(key.toByteArray(Charsets.UTF_8))
            .joinToString("") {
                "%02x".format(it.toInt() and 0xff)
            }

        return File(directory, "$hash.catalogue")
    }
}
