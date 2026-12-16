package org.koitharu.kotatsu.core.prefs

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SourceDomainMigrationTest {
	@Test fun onlyOldDefaultsForTheMatchingSourceAreReset() {
		for ((source, host) in mapOf(
			"MANGA_SCANTRAD" to "manga-scantrad.io",
			"MANGASORIGINES" to "mangas-origines.fr",
			"RIMUSCANS" to "rimuscan.fr",
			"LELSCANVF" to "lelscanfr.com",
			"EPSILONSCAN" to "beta.epsilonscan.to",
			"EPSILONSOFT" to "beta.epsilonsoft.to",
		)) {
			assertTrue(isRetiredSourceDomain(source, " ${host.uppercase()} "))
			assertFalse(isRetiredSourceDomain(source, null))
			assertFalse(isRetiredSourceDomain(source, "custom.$host"))
			assertFalse(isRetiredSourceDomain("OTHER", host))
		}
	}
}
