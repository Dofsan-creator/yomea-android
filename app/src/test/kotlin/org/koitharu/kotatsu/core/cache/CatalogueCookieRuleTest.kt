package org.koitharu.kotatsu.core.cache

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Decision of 22/12/2026: cookies only block the cache for sources that have a login. */
class CatalogueCookieRuleTest {

	@Test
	fun cookiesOfASourceWithoutLoginDoNotBlockTheCache() {
		val private = CatalogueEligibility.cookiesMakeSessionPrivate(hasLoginProvider = false, hasCookies = true)
		assertFalse(private)
		assertTrue(CatalogueEligibility.publicSession(false, private, setOf("User-Agent", "Referer")))
	}

	@Test
	fun cookiesOfASourceWithLoginStillBlockTheCache() {
		val private = CatalogueEligibility.cookiesMakeSessionPrivate(hasLoginProvider = true, hasCookies = true)
		assertTrue(private)
		assertFalse(CatalogueEligibility.publicSession(false, private, emptySet()))
	}

	@Test
	fun privateHeadersStillBlockTheCacheWithoutLogin() {
		val private = CatalogueEligibility.cookiesMakeSessionPrivate(hasLoginProvider = false, hasCookies = true)
		assertFalse(CatalogueEligibility.publicSession(false, private, setOf("Authorization")))
	}
}
