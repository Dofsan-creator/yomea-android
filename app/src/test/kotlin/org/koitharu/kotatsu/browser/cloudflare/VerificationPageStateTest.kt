package org.koitharu.kotatsu.browser.cloudflare

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VerificationPageStateTest {
	@Test
	fun unfinishedPageCannotReportSuccess() {
		val state = VerificationPageState()
		state.startNavigation()
		assertFalse(state.canReportSuccess)
	}

	@Test
	fun finishedPageWithoutErrorCanReportSuccess() {
		val state = VerificationPageState()
		state.startNavigation()
		state.finishNavigation()
		assertTrue(state.canReportSuccess)
	}

	@Test
	fun failedNavigationCannotReportSuccessEvenAfterPageFinished() {
		val state = VerificationPageState()
		state.startNavigation()
		state.recordFailure()
		state.finishNavigation()
		assertFalse(state.canReportSuccess)
	}

	@Test
	fun failureAfterPageFinishedInvalidatesPage() {
		val state = VerificationPageState()
		state.startNavigation()
		state.finishNavigation()
		state.recordFailure()
		assertFalse(state.canReportSuccess)
	}

	@Test
	fun newNavigationClearsFailureButRequiresCompletion() {
		val state = VerificationPageState()
		state.startNavigation()
		state.recordFailure()
		state.finishNavigation()
		state.startNavigation()
		assertFalse(state.canReportSuccess)
		state.finishNavigation()
		assertTrue(state.canReportSuccess)
	}
}
