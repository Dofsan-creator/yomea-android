package org.koitharu.kotatsu.tracker.ui.feed

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class FeedSelectionTest {
	@Test fun onlyAnnouncedChaptersAreSelected() {
		val chapters = listOf("1" to 10L, "2" to 20L, "3" to 30L, "4" to 40L)
		assertEquals(listOf(30L, 40L), resolveFeedChapterIds(listOf("3", "4"), chapters))
		assertNull(resolveFeedChapterIds(listOf("3", "5"), chapters))
		assertNull(resolveFeedChapterIds(emptyList(), chapters))
		assertNull(resolveFeedChapterIds(listOf("3", "3"), chapters))
		assertNull(resolveFeedChapterIds(listOf("3"), chapters + ("3" to 31L)))
		assertNull(resolveFeedChapterIds(listOf("3", "4"), listOf("3" to 30L, "4" to 30L)))
	}
	@Test fun dateBoundsUseCalendarDaysInLocalZone() {
		val today = LocalDate.of(2026, 12, 17)
		val zone = ZoneId.of("Africa/Abidjan")
		fun at(date: LocalDate) = date.atStartOfDay(zone).toInstant().toEpochMilli()
		assertNull(FeedDateFilter.ALL.bounds(today, zone))
		assertEquals(at(today) to at(today.plusDays(1)), FeedDateFilter.TODAY.bounds(today, zone))
		assertEquals(at(today.minusDays(1)) to at(today), FeedDateFilter.YESTERDAY.bounds(today, zone))
		assertEquals(at(today.minusDays(6)) to at(today.plusDays(1)), FeedDateFilter.LAST_7_DAYS.bounds(today, zone))
		assertEquals(at(today.minusDays(29)) to at(today.plusDays(1)), FeedDateFilter.LAST_30_DAYS.bounds(today, zone))
	}
}
