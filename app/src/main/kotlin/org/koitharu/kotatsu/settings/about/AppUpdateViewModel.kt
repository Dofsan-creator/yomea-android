package org.koitharu.kotatsu.settings.about

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import okhttp3.OkHttpClient
import okhttp3.Request
import org.koitharu.kotatsu.BuildConfig
import org.koitharu.kotatsu.core.github.AppUpdateRepository
import org.koitharu.kotatsu.core.network.BaseHttpClient
import org.koitharu.kotatsu.core.ui.BaseViewModel
import org.koitharu.kotatsu.parsers.util.await
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import javax.inject.Inject

@HiltViewModel
class AppUpdateViewModel @Inject constructor(
	private val repository: AppUpdateRepository,
	@ApplicationContext private val context: Context,
	@BaseHttpClient private val client: OkHttpClient,
) : BaseViewModel() {

	val nextVersion = repository.observeAvailableUpdate()
	val downloadProgress = MutableStateFlow(-1f)
	val downloadState = MutableStateFlow(DownloadManager.STATUS_PENDING)
	val installIntent = MutableStateFlow<Intent?>(null)
	private var downloading = false

	init {
		if (nextVersion.value == null) launchLoadingJob(Dispatchers.IO) { repository.checkForUpdate() }
	}

	fun startDownload() {
		if (downloading || installIntent.value != null) return
		val version = nextVersion.value ?: return
		downloading = true
		launchLoadingJob(Dispatchers.IO) {
			val dir = File(context.cacheDir, "yomea-updates").apply { mkdirs() }
			val file = File(dir, "yomea-${version.versionCode}.apk")
			var complete = false
			try {
				downloadState.value = DownloadManager.STATUS_RUNNING
				downloadProgress.value = 0f
				dir.listFiles()?.filter { it != file }?.forEach { it.delete() }
				val digest = MessageDigest.getInstance("SHA-256")
				var total = 0L
				val request = Request.Builder().url(version.apkUrl).build()
				client.newBuilder().callTimeout(10, TimeUnit.MINUTES).build()
					.newCall(request).await().use { response ->
						if (!response.isSuccessful || !response.request.url.isHttps) {
							throw IOException("Yomea APK download failed: HTTP ${response.code}")
						}
						val buffer = ByteArray(64 * 1024)
						response.body.byteStream().use { input ->
							file.outputStream().use { output ->
								while (true) {
									currentCoroutineContext().ensureActive()
									val count = input.read(buffer)
									if (count < 0) break
									total += count
									if (total > version.apkSize) throw IOException("APK exceeds published size")
									digest.update(buffer, 0, count)
									output.write(buffer, 0, count)
									downloadProgress.value = total.toFloat() / version.apkSize
								}
							}
						}
					}
				if (total != version.apkSize || digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) } != version.sha256) {
					throw IOException("APK integrity verification failed")
				}
				verifyUpgrade(file, version.versionCode)
				val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
				@Suppress("DEPRECATION")
				val intent = Intent(Intent.ACTION_INSTALL_PACKAGE).apply {
					setDataAndType(uri, "application/vnd.android.package-archive")
					addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
				}
				installIntent.value = intent
				complete = true
				downloadState.value = DownloadManager.STATUS_SUCCESSFUL
			} finally {
				if (!complete) {
					file.delete()
					downloadState.value = DownloadManager.STATUS_FAILED
				}
				downloading = false
			}
		}
	}

	/** Exact package and certificate continuity. Android performs its own verification again on install. */
	@Suppress("DEPRECATION")
	private fun verifyUpgrade(file: File, expectedCode: Long) {
		val pm = context.packageManager
		val installed = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
		val candidate = pm.getPackageArchiveInfo(file.absolutePath, PackageManager.GET_SIGNATURES)
			?: throw IOException("Invalid Yomea APK")
		val actualCode = PackageInfoCompat.getLongVersionCode(candidate)
		if (candidate.packageName != context.packageName || actualCode != expectedCode ||
			actualCode <= PackageInfoCompat.getLongVersionCode(installed) || actualCode <= BuildConfig.VERSION_CODE) {
			throw IOException("Incompatible Yomea package or version")
		}
		val currentSignatures = installed.signatures?.toSet().orEmpty()
		if (currentSignatures.isEmpty() || candidate.signatures?.toSet() != currentSignatures) {
			throw IOException("Yomea signing certificate mismatch")
		}
	}
}
