package org.koitharu.kotatsu.core.cache

import android.util.Log
import org.koitharu.kotatsu.BuildConfig

internal object CatalogueCacheAudit {
    private val identifier = Regex("[A-Za-z0-9_]{1,100}")

    fun event(source: String, reason: String) {
        if (!BuildConfig.DEBUG || !identifier.matches(source) || !identifier.matches(reason)) return
        // No titles, URLs, headers, cookies, account data or configuration values.
        runCatching { Log.d("YomeaCatalogue", "source=$source reason=$reason") }
    }
}
