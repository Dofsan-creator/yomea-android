package org.koitharu.kotatsu.details.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScanlatorsTest {

	@Test
	fun noTeamNamedGivesNothing() {
		assertNull(scanlatorsOf(emptyList()))
		assertNull(scanlatorsOf(listOf("", "  ")))
	}

	@Test
	fun teamsAreListedOnceMostFrequentFirst() {
		assertEquals(
			"Japan-Shin, Scantrad Union",
			scanlatorsOf(listOf("Scantrad Union", "Japan-Shin", "japan-shin ", "Japan-Shin")),
		)
	}

	@Test
	fun longListsAreCut() {
		assertEquals("A, B, C…", scanlatorsOf(listOf("A", "B", "C", "D")))
	}
}
