package org.koitharu.kotatsu.tracker.ui.feed

import java.time.LocalDate
import java.time.ZoneId

enum class FeedDateFilter {
	ALL, TODAY, YESTERDAY, LAST_7_DAYS, LAST_30_DAYS;

	fun bounds(today: LocalDate, zone: ZoneId): Pair<Long, Long>? {
		if (this == ALL) return null
		val from = when (this) {
			TODAY -> today
			YESTERDAY -> today.minusDays(1)
			LAST_7_DAYS -> today.minusDays(6)
			LAST_30_DAYS -> today.minusDays(29)
			ALL -> return null
		}
		val until = if (this == YESTERDAY) today else today.plusDays(1)
		return from.atStartOfDay(zone).toInstant().toEpochMilli() to until.atStartOfDay(zone).toInstant().toEpochMilli()
	}
}

/** Older tracking entries contain names only. Fail closed if any name is missing or ambiguous. */
internal fun resolveFeedChapterIds(names: List<String>, chapters: List<Pair<String, Long>>): List<Long>? {
	if (names.isEmpty() || names.any { it.isBlank() } || names.distinct().size != names.size) return null
	val byName = chapters.groupBy({ it.first }, { it.second })
	val ids = names.map { name -> byName[name]?.singleOrNull() ?: return null }
	return ids.takeIf { it.distinct().size == names.size }
}
