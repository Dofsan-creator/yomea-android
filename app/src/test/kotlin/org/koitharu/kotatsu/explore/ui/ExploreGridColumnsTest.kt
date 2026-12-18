package org.koitharu.kotatsu.explore.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class ExploreGridColumnsTest {
	@Test fun compactPhoneKeepsTwoColumns() {
		assertEquals(2, exploreGridColumnCount(320 - 16, 120, 1f))
	}

	@Test fun standardPhoneKeepsThreeColumns() {
		assertEquals(3, exploreGridColumnCount(390 - 16, 120, 1f))
	}

	@Test fun portraitTabletKeepsSixColumns() {
		assertEquals(6, exploreGridColumnCount(768 - 16, 120, 1f))
	}

	@Test fun largeFontUsesWiderColumns() {
		assertEquals(2, exploreGridColumnCount(390 - 16, 120, 1.3f))
		assertEquals(2, exploreGridColumnCount(320 - 16, 120, 1.3f))
	}

	@Test fun notMeasuredOrNarrowUsesAtLeastOneColumn() {
		assertEquals(1, exploreGridColumnCount(0, 120, 1f))
		assertEquals(1, exploreGridColumnCount(60, 120, 1f))
	}
}
