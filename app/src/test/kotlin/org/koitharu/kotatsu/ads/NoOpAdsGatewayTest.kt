package org.koitharu.kotatsu.ads

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class NoOpAdsGatewayTest {

	@Test
	fun nothingIsEverAvailable() {
		for (placement in AdPlacement.entries) {
			assertFalse(NoOpAdsGateway.isAvailable(placement))
		}
		assertFalse(EditionCapabilities.CURRENT.hasAds)
		assertTrue(EditionCapabilities.CURRENT.hasMangaDex)
	}

	@Test
	fun theAppHasNoAdvertisingLibraryNorPermission() {
		val module = File("").absoluteFile.let { if (File(it, "src/main").isDirectory) it else File(it, "app") }
		val text = File(module, "build.gradle").readText() + File(module, "src/main/AndroidManifest.xml").readText()
		for (name in listOf("play-services-ads", "startapp", "adsterra", "applovin", "unity-ads", "permission.AD_ID")) {
			assertFalse(name, text.contains(name, ignoreCase = true))
		}
	}
}
