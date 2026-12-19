package org.koitharu.kotatsu.core.github

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assume.assumeFalse
import org.junit.Test

class AppUpdateStartupTest {
	private val repository = AppUpdateRepository { error("HTTP client initialized during startup") }

	@Test fun schedulerAndHomeCanReadUpdateStateWithoutCreatingHttpClient() {
		repository.isUpdateSupported()
		assertFalse(repository.isUpdateAvailable)
		assertNull(repository.observeAvailableUpdate().value)
	}

	@Test fun unsupportedBuildSkipsHttpInitializationDuringCheck() = runBlocking {
		assumeFalse(repository.isUpdateSupported())
		assertNull(repository.checkForUpdate())
	}
}
