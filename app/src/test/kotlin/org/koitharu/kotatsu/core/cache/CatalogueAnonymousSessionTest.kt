package org.koitharu.kotatsu.core.cache

import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogueAnonymousSessionTest {
    @Test
    fun loginCapabilityWithoutLoginIsAnonymous() = runBlocking {
        assertTrue(CatalogueEligibility.confirmAnonymous { false })
    }

    @Test
    fun loggedInSessionIsNotAnonymous() = runBlocking {
        assertFalse(CatalogueEligibility.confirmAnonymous { true })
    }

    @Test
    fun unknownSessionIsNotAnonymous() = runBlocking {
        assertFalse(CatalogueEligibility.confirmAnonymous { throw IOException("test") })
    }

    @Test
    fun timedOutSessionIsNotAnonymous() = runBlocking {
        assertFalse(CatalogueEligibility.confirmAnonymous(timeoutMillis = 30) {
            delay(5000)
            false
        })
    }

    @Test
    fun cancellationIsNotSwallowed() = runBlocking {
        var propagated = false
        try {
            CatalogueEligibility.confirmAnonymous { throw CancellationException("test") }
        } catch (_: CancellationException) {
            propagated = true
        }
        assertTrue(propagated)
    }

    @Test
    fun anonymousStateDoesNotOverrideCookiesOrPrivateHeaders() {
        assertFalse(CatalogueEligibility.publicSession(false, true, emptySet()))
        assertFalse(CatalogueEligibility.publicSession(false, false, setOf("Authorization")))
    }
}
