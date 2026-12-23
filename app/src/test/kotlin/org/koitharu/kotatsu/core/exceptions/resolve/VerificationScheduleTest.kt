package org.koitharu.kotatsu.core.exceptions.resolve

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VerificationScheduleTest {

	private var now = 1_000L
	private val schedule = VerificationSchedule(minIntervalMs = 100L, clock = { now })

	@Test
	fun aSourceNeverCheckedMayBeChecked() {
		assertNull(schedule.recentResult("A"))
	}

	@Test
	fun aSourceIsNotCheckedAgainBeforeTheInterval() {
		schedule.record("A", isPassed = false)
		schedule.record("B", isPassed = true)
		now += 99
		assertEquals(false, schedule.recentResult("A"))
		assertEquals(true, schedule.recentResult("B"))
		now += 1
		assertNull(schedule.recentResult("A"))
		assertNull(schedule.recentResult("B"))
	}

	@Test
	fun aClockSetBackDoesNotBlockTheChecks() {
		schedule.record("A", isPassed = false)
		now -= 500
		assertNull(schedule.recentResult("A"))
	}

	@Test
	fun theIntervalIsHalfAnHour() {
		assertEquals(30 * 60 * 1000L, VerificationSchedule.MIN_INTERVAL_MS)
	}
}
