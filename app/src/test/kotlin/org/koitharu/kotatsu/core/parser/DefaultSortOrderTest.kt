package org.koitharu.kotatsu.core.parser

import org.junit.Assert.assertEquals
import org.junit.Test
import org.koitharu.kotatsu.parsers.model.SortOrder
import java.util.EnumSet

class DefaultSortOrderTest {

	private val offered = EnumSet.of(SortOrder.UPDATED, SortOrder.POPULARITY, SortOrder.NEWEST)

	@Test
	fun savedChoiceWins() {
		assertEquals(SortOrder.NEWEST, resolveDefaultSortOrder(SortOrder.NEWEST, SortOrder.POPULARITY, offered))
	}

	@Test
	fun parserDefaultIsUsedWithoutSavedChoice() {
		assertEquals(SortOrder.POPULARITY, resolveDefaultSortOrder(null, SortOrder.POPULARITY, offered))
	}

	@Test
	fun firstOfferedOrderWhenParserDefaultIsMissingOrNotOffered() {
		assertEquals(SortOrder.UPDATED, resolveDefaultSortOrder(null, null, offered))
		assertEquals(SortOrder.UPDATED, resolveDefaultSortOrder(null, SortOrder.ALPHABETICAL, offered))
	}
}
