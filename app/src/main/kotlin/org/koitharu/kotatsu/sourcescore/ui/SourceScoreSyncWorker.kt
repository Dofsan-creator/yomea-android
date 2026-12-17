package org.koitharu.kotatsu.sourcescore.ui

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.Reusable
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import javax.inject.Inject

/**
 * Exchanges telemetry and scores with the community server once a day.
 *
 * Once a day, not per request: probes are already aggregated on device, scores move on a scale of
 * days, and a background job that runs constantly is a battery complaint waiting to happen.
 */
@HiltWorker
class SourceScoreSyncWorker @AssistedInject constructor(
	@Assisted context: Context,
	@Assisted params: WorkerParameters,
) : CoroutineWorker(context, params) {

	override suspend fun doWork(): Result {
		// Older installations may still have a scheduled worker.
		return Result.success()
	}

	@Reusable
	class Scheduler @Inject constructor(
		private val workManager: WorkManager,
	) {

		/**
		 * Always scheduled: score downloads run for everyone, community account or not. What the job
		 * does beyond that is decided inside it from the current toggles, so changing them never needs
		 * a reschedule.
		 */
		fun schedule() {
			unschedule() // No independent community service; do not queue recurring requests.
		}

		fun unschedule() {
			workManager.cancelUniqueWork(TAG)
		}
	}

	private companion object {
		const val TAG = "source_score_sync"
	}
}
