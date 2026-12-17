package org.koitharu.kotatsu.core.github

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateAlertsTest {
	@Test fun `only a newer and not yet notified version is eligible`() {
		assertTrue(isNewUpdateAlert(9, 8, 0))
		assertFalse(isNewUpdateAlert(8, 8, 0))
		assertFalse(isNewUpdateAlert(7, 8, 0))
		assertFalse(isNewUpdateAlert(9, 8, 9))
		assertTrue(isNewUpdateAlert(10, 8, 9))
	}
}
