package org.koitharu.kotatsu.core.cache

import org.koitharu.kotatsu.parsers.model.MangaListFilter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

internal object CatalogueEligibility {
    private val publicHeaders = setOf(
        "accept", "accept-language", "accept-encoding", "user-agent", "referer", "origin", "cache-control",
    )

    fun publicFilter(filter: MangaListFilter): Boolean = filter.query == null && filter.author == null

    fun publicSession(hasAuthProvider: Boolean, hasCookies: Boolean, headers: Set<String>): Boolean =
        !hasAuthProvider && !hasCookies && headers.all { it.lowercase() in publicHeaders }

    /**
     * Whether the source's cookies can make its catalogue personal (decision of the maintainer,
     * 22/12/2026). A source without any login keeps the same public catalogue whatever cookies it
     * sets: anonymous PHP or Laravel sessions, locale, GDPR flags or Cloudflare clearance. Its cookies
     * are not a reason to skip the cache. A source with a login keeps the strict rule.
     */
    fun cookiesMakeSessionPrivate(hasLoginProvider: Boolean, hasCookies: Boolean): Boolean =
        hasLoginProvider && hasCookies

    // A login capability is not a login session. Fail closed on errors/timeouts.
    suspend fun confirmAnonymous(
        timeoutMillis: Long = 1500L,
        isAuthorized: suspend () -> Boolean,
    ): Boolean = try {
        withTimeoutOrNull(timeoutMillis) { !isAuthorized() } ?: false
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        false
    }
}
