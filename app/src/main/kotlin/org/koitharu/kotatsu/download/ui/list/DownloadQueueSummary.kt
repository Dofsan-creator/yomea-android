package org.koitharu.kotatsu.download.ui.list

import androidx.work.WorkInfo

/** Counts tasks, not individual chapters or all downloaded books on disk. */
internal data class DownloadQueueSummary(val pending: Int, val finished: Int, val errors: Int) {
	companion object {
		fun from(states: Iterable<WorkInfo.State>): DownloadQueueSummary {
			var pending = 0
			var finished = 0
			var errors = 0
			for (state in states) when (state) {
				WorkInfo.State.SUCCEEDED -> finished++
				WorkInfo.State.FAILED, WorkInfo.State.CANCELLED -> errors++
				else -> pending++
			}
			return DownloadQueueSummary(pending, finished, errors)
		}
	}
}
