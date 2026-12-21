package org.koitharu.kotatsu.core.cache

import okhttp3.Headers
import okhttp3.Interceptor
import okhttp3.Response
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

// Conservative request observation, without retaining cookie/header values.
internal object CatalogueSessionGuard {
    private val epoch = AtomicLong(0)

    fun snapshot(): Long = epoch.get()
    fun isUnchanged(value: Long): Boolean = epoch.get() == value
    fun markSensitiveRequest() {
        epoch.incrementAndGet()
    }

    fun observe(headers: Headers) {
        if (headers.names().any {
            val name = it.lowercase(Locale.ROOT)
            name == "cookie" || name == "cookie2" ||
                name == "authorization" || name == "proxy-authorization" ||
                name == "api-key" || name == "x-api-key" ||
                name.contains("auth-token") || name.endsWith("-token") ||
                name.endsWith("-session") || name.endsWith("-session-id")
        }) markSensitiveRequest()
    }
}

internal class CatalogueRequestPrivacyInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        CatalogueSessionGuard.observe(chain.request().headers)
        val response = chain.proceed(chain.request())
        var current: Response? = response
        while (current != null) {
            CatalogueSessionGuard.observe(current.request.headers)
            current.networkResponse?.let { CatalogueSessionGuard.observe(it.request.headers) }
            current.cacheResponse?.let { CatalogueSessionGuard.observe(it.request.headers) }
            current = current.priorResponse
        }
        return response
    }
}
