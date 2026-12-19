package org.koitharu.kotatsu.core.github

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.koitharu.kotatsu.BuildConfig
import org.koitharu.kotatsu.core.network.BaseHttpClient
import org.koitharu.kotatsu.core.util.ext.printStackTraceDebug
import org.koitharu.kotatsu.parsers.util.await
import org.koitharu.kotatsu.parsers.util.runCatchingCancellable
import java.io.IOException
import javax.inject.Inject
import dagger.Lazy
import javax.inject.Singleton

private const val RELEASES = "https://api.github.com/repos/Dofsan-creator/yomea-android/releases?per_page=30"
private const val DOWNLOAD_ROOT = "https://github.com/Dofsan-creator/yomea-android/releases/download/"
private const val MAX_RELEASES_BYTES = 2L * 1024 * 1024
private const val MAX_APK_BYTES = 300L * 1024 * 1024

/** Only public, signed Yomea distribution APKs, not ephemeral CI artifacts or upstream releases. */
@Singleton
class AppUpdateRepository @Inject constructor(
	@BaseHttpClient private val okHttp: Lazy<OkHttpClient>,
) {
	private val availableUpdate = MutableStateFlow<AppVersion?>(null)

	val isUpdateAvailable: Boolean get() = availableUpdate.value != null

	fun observeAvailableUpdate() = availableUpdate.asStateFlow()

	fun isUpdateSupported(): Boolean =
		BuildConfig.APPLICATION_ID == "com.dofsan.yomea" && BuildConfig.BUILD_TYPE == "release"

	suspend fun getAvailableVersions(): List<AppVersion> = withContext(Dispatchers.IO) {
		if (!isUpdateSupported()) return@withContext emptyList()
		val request = Request.Builder().url(RELEASES)
			.header("Accept", "application/vnd.github+json").build()
		okHttp.get().newCall(request).await().use { response ->
			if (!response.isSuccessful) throw IOException("Yomea update check: HTTP ${response.code}")
			val source = response.body.source()
			source.request(MAX_RELEASES_BYTES + 1)
			if (source.buffer.size > MAX_RELEASES_BYTES) throw IOException("Release list too large")
			parseYomeaReleases(JSONArray(source.readUtf8()))
		}
	}

	/** Manual checks propagate errors: a network error is not 'up to date'. */
	suspend fun checkForUpdate(): AppVersion? {
		val next = getAvailableVersions().filter { it.versionCode > BuildConfig.VERSION_CODE }
			.maxByOrNull { it.versionCode }
		availableUpdate.value = next
		return next
	}

	/** Background check is best effort and never claims success on a failed connection. */
	suspend fun fetchUpdate(): AppVersion? = runCatchingCancellable { checkForUpdate() }
		.onFailure { it.printStackTraceDebug() }.getOrNull()
}

/** Strict public release format; the APK must additionally match the installed signing certificate. */
internal fun parseYomeaReleases(releases: JSONArray): List<AppVersion> = buildList {
	for (i in 0 until releases.length()) {
		val release = releases.optJSONObject(i) ?: continue
		if (release.optBoolean("draft") || release.optBoolean("prerelease")) continue
		val tag = release.optString("tag_name")
		if (!tag.matches(Regex("v[0-9]+\\.[0-9]+\\.[0-9]+"))) continue
		val assets = release.optJSONArray("assets") ?: continue
		for (j in 0 until assets.length()) {
			val asset = assets.optJSONObject(j) ?: continue
			val filename = asset.optString("name")
			val code = Regex("yomea-([0-9]+)\\.apk").matchEntire(filename)
				?.groupValues?.get(1)?.toLongOrNull() ?: continue
			val size = asset.optLong("size")
			val digest = asset.optString("digest").removePrefix("sha256:").lowercase()
			val url = "$DOWNLOAD_ROOT$tag/$filename"
			if (code !in 1L..2100000000L || size !in 1L..MAX_APK_BYTES ||
				!asset.optString("digest").startsWith("sha256:") ||
				!digest.matches(Regex("[0-9a-f]{64}")) ||
				asset.optString("browser_download_url") != url ||
				asset.optString("state") != "uploaded") continue
			add(AppVersion(
				id = release.optLong("id"),
				name = tag.removePrefix("v"),
				url = "https://github.com/Dofsan-creator/yomea-android/releases/tag/$tag",
				apkSize = size,
				apkUrl = url,
				description = release.optString("body"),
				versionCode = code,
				sha256 = digest,
			))
		}
	}
}.sortedByDescending { it.versionCode }
