package org.koitharu.kotatsu.discover.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import org.koitharu.kotatsu.discover.domain.DiscoverRefreshOutcome

class DiscoverRefreshStatusTest {
    @Test fun staleOrOtherTabCannotFinishCurrentRefresh() {
        val request = DiscoverRefreshStatus(4, DiscoverTab.FOR_YOU, DiscoverRefreshPhase.RUNNING)
        assertEquals(request, request.finish(3, DiscoverTab.FOR_YOU, DiscoverRefreshOutcome.UPDATED))
        assertEquals(request, request.finish(4, DiscoverTab.TOP, DiscoverRefreshOutcome.UPDATED))
        assertEquals(DiscoverRefreshPhase.UPDATED, request.finish(4, DiscoverTab.FOR_YOU, DiscoverRefreshOutcome.UPDATED).phase)
    }

    @Test fun distinguishEmptyFallbackAndError() {
        val request = DiscoverRefreshStatus(5, DiscoverTab.TOP, DiscoverRefreshPhase.RUNNING)
        assertEquals(DiscoverRefreshPhase.NO_NEW_RESULTS, request.finish(5, DiscoverTab.TOP, DiscoverRefreshOutcome.NO_NEW_RESULTS).phase)
        assertEquals(DiscoverRefreshPhase.ERROR, request.finish(5, DiscoverTab.TOP, DiscoverRefreshOutcome.ERROR).phase)
    }
}
