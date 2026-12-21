package org.koitharu.kotatsu.core.cache

import java.io.File
import java.net.URI
import java.util.Locale

internal class CoverIndexStore(
    directory: File,
    maxBytes: Long = 10L * 1024 * 1024,
    ttlMillis: Long = 30L * 24 * 60 * 60 * 1000,
    clock: () -> Long = System::currentTimeMillis,
) {

    private val store = CatalogueDiskStore(
        directory = directory,
        maxBytes = maxBytes,
        ttlMillis = ttlMillis,
        clock = clock,
    )

    data class Cover(
        val url: String,
        val largeUrl: String?,
    )

    fun put(
        source: String,
        domain: String,
        mangaId: Long,
        coverUrl: String,
        largeCoverUrl: String?,
        allowedHosts: Set<String>,
    ): Boolean {
        if (!isAllowed(coverUrl, allowedHosts)) {
            return false
        }

        val large = largeCoverUrl
            ?.takeIf { isAllowed(it, allowedHosts) }

        val key = key(source, domain, mangaId)

        store.put(
            key,
            coverUrl + "\n" + large.orEmpty(),
        )

        return store.get(key)?.payload ==
            coverUrl + "\n" + large.orEmpty()
    }

    fun get(
        source: String,
        domain: String,
        mangaId: Long,
        allowedHosts: Set<String>,
    ): Cover? {
        val key = key(source, domain, mangaId)
        val entry = store.get(key) ?: return null

        if (!entry.isFresh) {
            store.remove(key)
            return null
        }

        val parts = entry.payload.split(
            '\n',
            limit = 2,
        )

        if (parts.size != 2 ||
            !isAllowed(parts[0], allowedHosts)
        ) {
            store.remove(key)
            return null
        }

        return Cover(
            url = parts[0],
            largeUrl = parts[1]
                .takeIf { it.isNotEmpty() }
                ?.takeIf {
                    isAllowed(it, allowedHosts)
                },
        )
    }

    fun remove(
        source: String,
        domain: String,
        mangaId: Long,
    ) {
        store.remove(key(source, domain, mangaId))
    }

    fun clear() {
        store.clear()
    }

    fun resize(maxBytes: Long): Long =
        store.resize(maxBytes)

    fun capacityBytes(): Long =
        store.capacityBytes()

    fun trimToCapacity(): Long =
        store.trimToCapacity()

    fun sizeBytes(): Long = store.sizeBytes()

    private fun key(
        source: String,
        domain: String,
        mangaId: Long,
    ): String {
        require(source.isNotBlank())
        require(domain.isNotBlank())

        return listOf(
            "cover-v1",
            source,
            domain.lowercase(Locale.ROOT),
            mangaId.toString(),
        ).joinToString("") {
            "${it.length}:$it"
        }
    }

    private fun isAllowed(
        value: String,
        allowedHosts: Set<String>,
    ): Boolean {
        if (value.length !in 1..4096 ||
            value.any { it.isWhitespace() ||
                it.isISOControl() }
        ) {
            return false
        }

        val uri = try {
            URI(value)
        } catch (_: Exception) {
            return false
        }

        val host = uri.host
            ?.lowercase(Locale.ROOT)
            ?: return false

        return uri.scheme.equals(
            "https",
            ignoreCase = true,
        ) &&
            uri.rawUserInfo == null &&
            uri.rawQuery == null &&
            uri.rawFragment == null &&
            (uri.port == -1 || uri.port == 443) &&
            !uri.rawPath.isNullOrBlank() &&
            allowedHosts.any {
                it.equals(host, ignoreCase = true)
            }
    }
}
