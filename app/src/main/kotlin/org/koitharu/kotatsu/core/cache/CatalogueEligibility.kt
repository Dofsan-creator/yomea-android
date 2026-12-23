package org.koitharu.kotatsu.core.cache

import org.koitharu.kotatsu.parsers.model.MangaListFilter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

internal object CatalogueEligibility {
    private val publicHeaders = setOf(
        "accept", "accept-language", "accept-encoding", "user-agent", "referer", "origin", "cache-control",
        // Say how a page is asked for, and nothing about who asks
        "x-requested-with", "content-type", "pragma", "dnt", "upgrade-insecure-requests",
        "sec-fetch-site", "sec-fetch-mode", "sec-fetch-dest", "sec-fetch-user",
    )

    fun publicFilter(filter: MangaListFilter): Boolean = filter.query == null && filter.author == null

    fun publicSession(hasAuthProvider: Boolean, hasCookies: Boolean, headers: Set<String>): Boolean =
        !hasAuthProvider && !hasCookies && headers.all { it.lowercase() in publicHeaders }

    /**
     * Whether the source's cookies can make its catalogue personal (decision of the maintainer,
     * 22/12/2026). A source without any login keeps the same public catalogue whatever cookies it
     * sets: anonymous PHP or Laravel sessions, locale, GDPR flags or Cloudflare clearance. Its cookies
     * are not a reason to skip the cache.
     *
     * Decision of 23/12/2026 (offline mode for every source): the same goes for a source with a login
     * when its parser confirms that nobody is logged in. Every Madara site has a login, so the
     * former rule left most sources out. While it is not confirmed, the cookies count as private.
     */
    fun cookiesMakeSessionPrivate(
        hasLoginProvider: Boolean,
        hasCookies: Boolean,
        isConfirmedAnonymous: Boolean = false,
    ): Boolean = hasLoginProvider && hasCookies && !isConfirmedAnonymous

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
