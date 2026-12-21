package org.koitharu.kotatsu.core.cache

import okhttp3.Headers
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogueSessionGuardTest {
    @Test
    fun publicHeadersDoNotInvalidateOperation() {
        val start = CatalogueSessionGuard.snapshot()
        CatalogueSessionGuard.observe(Headers.Builder().add("Accept", "application/json").build())
        assertTrue(CatalogueSessionGuard.isUnchanged(start))
    }

    @Test
    fun actualCookieInvalidatesOperation() {
        val start = CatalogueSessionGuard.snapshot()
        CatalogueSessionGuard.observe(Headers.Builder().add("Cookie", "example=test").build())
        assertFalse(CatalogueSessionGuard.isUnchanged(start))
    }

    @Test
    fun authenticationHeaderInvalidatesOperation() {
        val start = CatalogueSessionGuard.snapshot()
        CatalogueSessionGuard.observe(Headers.Builder().add("Authorization", "example").build())
        assertFalse(CatalogueSessionGuard.isUnchanged(start))
    }

    @Test
    fun historicalCookieDoesNotDisableFuturePublicOperation() {
        CatalogueSessionGuard.markSensitiveRequest()
        val start = CatalogueSessionGuard.snapshot()
        assertTrue(CatalogueSessionGuard.isUnchanged(start))
    }
}
