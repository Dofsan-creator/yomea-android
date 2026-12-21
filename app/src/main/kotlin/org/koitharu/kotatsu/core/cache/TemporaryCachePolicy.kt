package org.koitharu.kotatsu.core.cache

import android.content.Context
import java.io.File

internal object TemporaryCachePolicy {

    fun budget(
        context: Context,
        directory: File,
    ): CatalogueCacheBudget.Budget {
        val preferences = context.applicationContext
            .getSharedPreferences(
                "yomea_cache_budget",
                Context.MODE_PRIVATE,
            )

        val configured = preferences.getInt(
            "capacity_mib",
            CatalogueCacheBudget.DEFAULT_MIB,
        )

        val probe = if (directory.exists()) {
            directory
        } else {
            directory.parentFile ?: context.cacheDir
        }

        val available = minOf(
            context.cacheDir.usableSpace,
            probe.usableSpace,
        ).coerceAtLeast(0L)

        return CatalogueCacheBudget.calculate(
            configured,
            available,
        )
    }
}
