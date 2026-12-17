package org.koitharu.kotatsu.core.ui.widgets

import org.junit.Assert.assertEquals
import org.junit.Test

class TopOnlyHeaderOffsetTest {
	@Test fun reverseMovementDoesNotExpandMidList() {
		assertEquals(200, TopOnlyHeaderOffset.advance(200, 200, -100, false))
		assertEquals(150, TopOnlyHeaderOffset.advance(200, 200, -50, true))
	}
	@Test fun collapseAndExpandAreClamped() {
		assertEquals(200, TopOnlyHeaderOffset.advance(0, 200, 300, false))
		assertEquals(0, TopOnlyHeaderOffset.advance(200, 200, -300, true))
		assertEquals(0, TopOnlyHeaderOffset.advance(0, 0, 100, false))
	}
}
