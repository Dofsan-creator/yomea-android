package org.koitharu.kotatsu.core.cache

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogueEligibilityIsolationTest {

    private val publicHeaders = setOf<String>()

    @Test
    fun publicSourceWithoutCookiesIsEligible() {
        assertTrue(
            CatalogueEligibility.publicSession(
                hasAuthProvider = false,
                hasCookies = false,
                headers = emptySet()
            )
        )
    }

    @Test
    fun sourceWithItsOwnCookiesIsNotEligible() {
        assertFalse(
            CatalogueEligibility.publicSession(
                hasAuthProvider = false,
                hasCookies = true,
                headers = emptySet()
            )
        )
    }

    @Test
    fun authenticatedSourceIsNotEligible() {
        assertFalse(
            CatalogueEligibility.publicSession(
                hasAuthProvider = true,
                hasCookies = false,
                headers = emptySet()
            )
        )
    }
}
