package org.koitharu.kotatsu.core.github

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.koitharu.kotatsu.BuildConfig
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.prefs.AppSettings
import org.koitharu.kotatsu.settings.about.AppUpdateActivity
import javax.inject.Inject
import javax.inject.Singleton

/** Only checks signed Yomea distribution metadata. No APK download or installation without user action. */
@Singleton
class AppUpdateAlerts @Inject constructor(
	@ApplicationContext private val context: Context,
	private val repository: AppUpdateRepository,
	private val settings: AppSettings,
) {
	private val mutex = Mutex()
	private var lastSuccessfulCheck: Long? = null

	/** Foreground checks are throttled; a periodic worker can force a refresh. Network failures are not 'up to date'. */
	suspend fun check(force: Boolean = false): Boolean = mutex.withLock {
		if (!repository.isUpdateSupported()) return@withLock true
		if (!settings.isAppUpdateNotificationsEnabled) {
			cancel()
			return@withLock true
		}
		val now = SystemClock.elapsedRealtime()
		val last = lastSuccessfulCheck
		if (!force && last != null && now - last in 0 until FOREGROUND_INTERVAL_MS) {
			repository.observeAvailableUpdate().value?.let(::notifyIfNew)
			return@withLock true
		}
		try {
			val version = repository.checkForUpdate()
			lastSuccessfulCheck = SystemClock.elapsedRealtime()
			if (version == null || !settings.isAppUpdateNotificationsEnabled) cancel()
			else notifyIfNew(version)
			true
		} catch (e: CancellationException) {
			throw e
		} catch (_: Exception) {
			false
		}
	}

	fun cancel() = NotificationManagerCompat.from(context).cancel(TAG, ID)

	/** One system notification per version; no repeated reminders for a dismissed release. */
	@SuppressLint("MissingPermission")
	private fun notifyIfNew(version: AppVersion) {
		if (!settings.isAppUpdateNotificationsEnabled ||
			!isNewUpdateAlert(version.versionCode, BuildConfig.VERSION_CODE.toLong(), settings.lastAppUpdateNotifiedCode)) return
		val manager = NotificationManagerCompat.from(context)
		manager.createNotificationChannel(NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_DEFAULT)
			.setName(context.getString(R.string.yomea_update_channel))
			.setDescription(context.getString(R.string.yomea_update_channel_description))
			.setShowBadge(true)
			.build())
		if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
			!= PackageManager.PERMISSION_GRANTED) return
		if (!manager.areNotificationsEnabled() ||
			manager.getNotificationChannel(CHANNEL)?.importance == NotificationManagerCompat.IMPORTANCE_NONE) return
		val intent = Intent(context, AppUpdateActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
		val pending = PendingIntent.getActivity(context, ID, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
		val title = context.getString(R.string.yomea_update_available, version.name)
		val message = context.getString(R.string.yomea_update_alert_message)
		val notification = NotificationCompat.Builder(context, CHANNEL)
			.setSmallIcon(R.drawable.ic_stat_yomea_update)
			.setContentTitle(title)
			.setContentText(message)
			.setStyle(NotificationCompat.BigTextStyle().bigText(message))
			.setContentIntent(pending)
			.addAction(R.drawable.ic_app_update, context.getString(R.string.yomea_update_view), pending)
			.setAutoCancel(true)
			.setOnlyAlertOnce(true)
			.setPriority(NotificationCompat.PRIORITY_DEFAULT)
			.setCategory(NotificationCompat.CATEGORY_STATUS)
			.build()
		manager.notify(TAG, ID, notification)
		settings.lastAppUpdateNotifiedCode = version.versionCode
	}

	private companion object {
		const val CHANNEL = "yomea_app_updates"
		const val TAG = "yomea_app_update"
		const val ID = 8091
		const val FOREGROUND_INTERVAL_MS = 30L * 60L * 1000L
	}
}

internal fun isNewUpdateAlert(version: Long, installed: Long, notified: Long): Boolean =
	version > installed && version > notified
