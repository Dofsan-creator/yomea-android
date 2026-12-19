package org.koitharu.kotatsu.suggestions.domain

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RecommendationFeedTest {
	@Test fun updatesAfterInitiallyEmptyStorage() = runTest {
		val enabled = MutableStateFlow(true)
		val stored = MutableStateFlow(emptyList<String>())
		val seen = mutableListOf<List<String>>()
		backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
			observeEnabledRecommendations(enabled) { stored }.collect { seen.add(it) }
		}
		runCurrent()
		assertEquals(listOf(emptyList<String>()), seen)
		stored.value = listOf("First", "Second")
		runCurrent()
		assertEquals(listOf("First", "Second"), seen.last())
		stored.value = listOf("Third")
		runCurrent()
		assertEquals(listOf("Third"), seen.last())
	}

	@Test fun disabledFeedDoesNotReadStorageAndResumesOnEnable() = runTest {
		val enabled = MutableStateFlow(false)
		val stored = MutableStateFlow(listOf("First"))
		var subscriptions = 0
		val seen = mutableListOf<List<String>>()
		backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
			observeEnabledRecommendations(enabled) { subscriptions++; stored }.collect { seen.add(it) }
		}
		runCurrent()
		assertEquals(0, subscriptions)
		assertEquals(emptyList<String>(), seen.last())
		enabled.value = true
		runCurrent()
		assertEquals(1, subscriptions)
		assertEquals(listOf("First"), seen.last())
		enabled.value = false
		runCurrent()
		stored.value = listOf("Hidden")
		runCurrent()
		assertEquals(emptyList<String>(), seen.last())
		enabled.value = true
		runCurrent()
		assertEquals(listOf("Hidden"), seen.last())
		assertEquals(2, subscriptions)
	}
}
