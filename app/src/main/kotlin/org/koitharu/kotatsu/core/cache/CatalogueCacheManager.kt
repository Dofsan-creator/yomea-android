package org.koitharu.kotatsu.core.cache

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.koitharu.kotatsu.parsers.model.Manga

internal class CatalogueCacheManager(
    private val store: CatalogueDiskStore,
) {

    private val locks = Array(64) { Mutex() }

    private companion object {
        const val MAX_RETENTION_MILLIS =
            7L * 24 * 60 * 60 * 1000

        const val DETAILS_RETENTION_MILLIS =
            30L * 24 * 60 * 60 * 1000
    }

    /** Keeps a title with its chapters. It shares the space and the clearing of the catalogues. */
    suspend fun saveDetails(manga: Manga): Boolean = withContext(Dispatchers.IO) {
        val payload = runCatching { CatalogueCodec.encodeDetails(manga) }.getOrNull()
        val source = manga.source.name
        if (payload == null) {
            CatalogueCacheAudit.event(source, "DETAILS_REJECTED")
            return@withContext false
        }
        store.put(detailsKey(source, manga.id), payload).also {
            if (it) CatalogueCacheAudit.event(source, "DETAILS_WRITTEN")
        }
    }

    suspend fun loadDetails(source: String, mangaId: Long): Manga? = withContext(Dispatchers.IO) {
        store.get(detailsKey(source, mangaId), DETAILS_RETENTION_MILLIS)?.let {
            CatalogueCodec.decodeDetails(it.payload, source, mangaId)
        }
    }

    private fun detailsKey(source: String, mangaId: Long) = "details-v1:$source:$mangaId"

    suspend fun load(
        key: String,
        source: String,
        forceRefresh: Boolean = false,
        allowOfflineFallback: Boolean = false,
        isOffline: () -> Boolean = { false },
        isCurrent: () -> Boolean,
        onOfflineCache: () -> Unit = {},
        fetch: suspend () -> List<Manga>,
    ): List<Manga> = withContext(Dispatchers.IO) {

        val index = (key.hashCode() and Int.MAX_VALUE) % locks.size

        locks[index].withLock {

            if (!isCurrent()) {
                return@withLock fetch()
            }

            val entry = store.get(key, MAX_RETENTION_MILLIS)

            val cached = entry?.let {
                CatalogueCodec.decode(it.payload, source)
            }

            if (entry != null && cached == null) {
                store.remove(key)
            }

            if (!forceRefresh &&
                cached != null &&
                isOffline() &&
                isCurrent()
            ) {
                CatalogueCacheAudit.event(source, "OFFLINE_HIT")
                onOfflineCache()
                return@withLock cached
            }

            if (!forceRefresh &&
                entry?.isFresh == true &&
                cached != null &&
                isCurrent()
            ) {
                return@withLock cached
            }

            try {
                val result = fetch()

                if (isCurrent()) {
                    if (result.isEmpty()) {
                        store.remove(key)
                    } else if (
                        result.all { it.source.name == source }
                    ) {
                        val payload = runCatching {
                            CatalogueCodec.encode(result)
                        }.getOrNull()

                        if (isCurrent()) {
                            if (payload != null) {
                                store.put(key, payload)
                                CatalogueCacheAudit.event(source, "CATALOGUE_WRITE_ATTEMPT")
                            } else {
                                CatalogueCacheAudit.event(source, "URL_OR_CODEC_REJECTED")
                                store.remove(key)
                            }
                        }
                    }
                } else {
                    CatalogueCacheAudit.event(source, "SESSION_OR_SCOPE_CHANGED")
                }

                result

            } catch (error: java.io.IOException) {

                if (isNetworkUnreachable(error, isOffline) &&
                    !forceRefresh &&
                    (allowOfflineFallback || isOffline()) &&
                    cached != null &&
                    store.get(key, MAX_RETENTION_MILLIS)?.savedAt == entry?.savedAt &&
                    isCurrent()
                ) {
                    onOfflineCache()
                    cached
                } else {
                    throw error
                }
            }
        }
    }

    suspend fun remove(key: String) =
        withContext(Dispatchers.IO) {
            val index =
                (key.hashCode() and Int.MAX_VALUE) % locks.size

            locks[index].withLock {
                store.remove(key)
            }
        }

    suspend fun resize(maxBytes: Long): Long =
        withContext(Dispatchers.IO) {
            store.resize(maxBytes)
        }

    suspend fun capacityBytes(): Long =
        withContext(Dispatchers.IO) {
            store.capacityBytes()
        }

    suspend fun trimToCapacity(): Long =
        withContext(Dispatchers.IO) {
            store.trimToCapacity()
        }

    suspend fun clear(): Long =
        withContext(Dispatchers.IO) {
            store.clear()
            store.sizeBytes()
        }

    suspend fun sizeBytes(): Long =
        withContext(Dispatchers.IO) {
            store.sizeBytes()
        }
}

/**
 * Failures that mean "no way to reach the site", for which the saved catalogue may be shown.
 * An unknown host always counts. A timeout or a refused connection counts only when the device has no
 * validated network: on a working network they come from the site, and the error must stay visible.
 * TLS and HTTP errors never count.
 */
internal fun isNetworkUnreachable(error: java.io.IOException, isOffline: () -> Boolean): Boolean = when (error) {
    is java.net.UnknownHostException -> true
    is java.net.SocketTimeoutException,
    is java.net.ConnectException,
    is java.net.NoRouteToHostException -> isOffline()
    else -> false
}
