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

            // A network Android could not validate (Wi-Fi without Internet, captive portal) gives no
            // catalogue either: the saved one is offered, as when there is no network at all.
            !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) ||
                !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        } catch (_: SecurityException) {
            false
        }
    }
}
