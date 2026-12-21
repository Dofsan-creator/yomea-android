package org.koitharu.kotatsu.core.cache

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal class CatalogueCacheController(
    context: Context,
    private val catalogues: CatalogueCacheManager,
    private val covers: CoverIndexStore,
) {
    private val appContext = context.applicationContext
    private val mutex = Mutex()

    private val preferences by lazy {
        appContext.getSharedPreferences(
            "yomea_cache_budget",
            Context.MODE_PRIVATE,
        )
    }

    data class State(
        val configuredMiB: Int,
        val availableBytes: Long,
        val catalogueBytes: Long,
        val coverIndexBytes: Long,
        val catalogueLimit: Long,
        val coverIndexLimit: Long,
    )

    fun configuredMiB(): Int =
        CatalogueCacheBudget.normalize(
            preferences.getInt("capacity_mib", CatalogueCacheBudget.DEFAULT_MIB)
        )

    suspend fun applyBudget(): State = withContext(Dispatchers.IO) {
        mutex.withLock { applyLocked(configuredMiB()) }
    }

    suspend fun setCapacity(value: Int): State = withContext(Dispatchers.IO) {
        mutex.withLock {
            require(value in CatalogueCacheBudget.supportedSizes)
            check(preferences.edit().putInt("capacity_mib", value).commit())
            applyLocked(value)
        }
    }

    private suspend fun applyLocked(value: Int): State {
        val available = appContext.cacheDir.usableSpace.coerceAtLeast(0L)
        val budget = CatalogueCacheBudget.calculate(value, available)
        val catalogueLimit = budget.catalogues
        val coverLimit = budget.coverIndex

        val catalogueBytes =
            catalogues.resize(catalogueLimit)

        val coverBytes =
            covers.resize(coverLimit)

        return State(
            configuredMiB = value,
            availableBytes = available,
            catalogueBytes = catalogueBytes,
            coverIndexBytes = coverBytes,
            catalogueLimit = catalogueLimit,
            coverIndexLimit = coverLimit,
        )
    }
}
