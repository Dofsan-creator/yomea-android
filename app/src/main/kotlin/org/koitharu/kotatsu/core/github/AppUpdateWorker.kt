package org.koitharu.kotatsu.core.github

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import org.koitharu.kotatsu.core.prefs.AppSettings
import java.util.concurrent.TimeUnit
import javax.inject.Inject

@HiltWorker
class AppUpdateWorker @AssistedInject constructor(
	@Assisted context: Context,
	@Assisted params: WorkerParameters,
	private val alerts: AppUpdateAlerts,
) : CoroutineWorker(context, params) {
	override suspend fun doWork(): Result =
		if (alerts.check(force = true)) Result.success() else Result.retry()

	class Scheduler @Inject constructor(
		private val workManager: WorkManager,
		private val settings: AppSettings,
		private val repository: AppUpdateRepository,
		private val alerts: AppUpdateAlerts,
	) {
		fun update() {
			if (!settings.isAppUpdateNotificationsEnabled || !repository.isUpdateSupported()) {
				workManager.cancelUniqueWork(NAME)
				alerts.cancel()
				return
			}
			val request = PeriodicWorkRequestBuilder<AppUpdateWorker>(12, TimeUnit.HOURS)
				.setInitialDelay(12, TimeUnit.HOURS)
				.setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED)
					.setRequiresBatteryNotLow(true).build())
				.build()
			workManager.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
		}
	}
	private companion object {
		const val NAME = "yomea_app_update_check"
	}
}
