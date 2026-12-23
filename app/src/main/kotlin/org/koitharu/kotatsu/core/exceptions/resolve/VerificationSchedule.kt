package org.koitharu.kotatsu.core.exceptions.resolve

import java.util.concurrent.ConcurrentHashMap

/** Remembers how the last background check of each source ended, so that no site is asked again too soon. */
internal class VerificationSchedule(
	private val minIntervalMs: Long = MIN_INTERVAL_MS,
	private val clock: () -> Long = System::currentTimeMillis,
) {

	private class Attempt(val at: Long, val isPassed: Boolean)

	private val attempts = ConcurrentHashMap<String, Attempt>()

	/** How the last check ended, or `null` if the source may be checked now. */
	fun recentResult(source: String): Boolean? {
		val attempt = attempts[source] ?: return null
		return if (clock() - attempt.at in 0 until minIntervalMs) attempt.isPassed else null
	}

	fun record(source: String, isPassed: Boolean) {
		attempts[source] = Attempt(clock(), isPassed)
	}

	companion object {

		const val MIN_INTERVAL_MS = 30 * 60_000L
	}
}
