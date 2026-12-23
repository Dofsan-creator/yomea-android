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

	@Test
	fun certificateOfThePageBlocksVerification() {
		assertTrue(isCertificateErrorBlocking("https://site.example/logo.png", listOf("https://site.example/")))
	}

	@Test
	fun certificateOfARedirectedPageBlocksVerification() {
		assertTrue(isCertificateErrorBlocking("https://new.example/", listOf("https://old.example/", "https://new.example/a", null)))
	}

	@Test
	fun certificateOfTheChallengeBlocksVerification() {
		assertTrue(isCertificateErrorBlocking("https://challenges.cloudflare.com/turnstile", listOf("https://site.example/")))
	}

	@Test
	fun certificateOfAThirdPartyElementDoesNot() {
		assertFalse(isCertificateErrorBlocking("https://ads.example/a.js", listOf("https://site.example/", null)))
		assertFalse(isCertificateErrorBlocking("https://site.example.ads.example/a.js", listOf("https://site.example/")))
	}

	@Test
	fun unreadableAddressBlocksVerification() {
		assertTrue(isCertificateErrorBlocking(null, listOf("https://site.example/")))
		assertTrue(isCertificateErrorBlocking("about:blank", listOf("https://site.example/")))
	}
}
