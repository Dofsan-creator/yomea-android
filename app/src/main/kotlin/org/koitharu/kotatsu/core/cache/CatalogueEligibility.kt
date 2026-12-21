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
