package org.koitharu.kotatsu.core.cache

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

internal object CatalogueOfflineState {

    fun isOffline(context: Context): Boolean {
        return try {
            val manager = context.getSystemService(
                Context.CONNECTIVITY_SERVICE
            ) as? ConnectivityManager ?: return false

            val network = manager.activeNetwork ?: return true

            val capabilities =
                manager.getNetworkCapabilities(network)
                    ?: return false

            !capabilities.hasCapability(
                NetworkCapabilities.NET_CAPABILITY_INTERNET
            )
        } catch (_: SecurityException) {
            false
        }
    }
}
