package org.koitharu.kotatsu.download.ui.list

import androidx.work.WorkInfo
import org.junit.Assert.assertEquals
import org.junit.Test

class DownloadQueueSummaryTest {
	@Test fun taskCountsDistinguishPendingSuccessAndFailure() {
		assertEquals(DownloadQueueSummary(3, 1, 2), DownloadQueueSummary.from(listOf(
			WorkInfo.State.RUNNING, WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED,
			WorkInfo.State.SUCCEEDED, WorkInfo.State.FAILED, WorkInfo.State.CANCELLED,
		)))
		assertEquals(DownloadQueueSummary(0, 0, 0), DownloadQueueSummary.from(emptyList()))
	}
}
