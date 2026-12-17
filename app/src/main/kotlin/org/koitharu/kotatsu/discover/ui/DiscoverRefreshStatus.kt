package org.koitharu.kotatsu.discover.ui

import org.koitharu.kotatsu.discover.domain.DiscoverRefreshOutcome

enum class DiscoverRefreshPhase { IDLE, RUNNING, UPDATED, NO_NEW_RESULTS, ERROR }

data class DiscoverRefreshStatus(
    val generation: Int = 0,
    val tab: DiscoverTab = DiscoverTab.FOR_YOU,
    val phase: DiscoverRefreshPhase = DiscoverRefreshPhase.IDLE,
) {
    fun finish(generation: Int, tab: DiscoverTab, outcome: DiscoverRefreshOutcome): DiscoverRefreshStatus {
        if (phase != DiscoverRefreshPhase.RUNNING || this.generation != generation || this.tab != tab) return this
        return copy(phase = when (outcome) {
            DiscoverRefreshOutcome.UPDATED -> DiscoverRefreshPhase.UPDATED
            DiscoverRefreshOutcome.NO_NEW_RESULTS -> DiscoverRefreshPhase.NO_NEW_RESULTS
            DiscoverRefreshOutcome.ERROR -> DiscoverRefreshPhase.ERROR
        })
    }
}
