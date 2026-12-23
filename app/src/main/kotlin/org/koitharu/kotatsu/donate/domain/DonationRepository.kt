package org.koitharu.kotatsu.donate.domain

import android.content.Context
import dagger.Lazy
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request
import okio.ByteString.Companion.toByteString
import org.koitharu.kotatsu.BuildConfig
import org.koitharu.kotatsu.core.network.BaseHttpClient
import org.koitharu.kotatsu.core.parser.bundle.ParsersManifest
import org.koitharu.kotatsu.core.util.ext.printStackTraceDebug
import org.koitharu.kotatsu.parsers.util.await
import org.koitharu.kotatsu.parsers.util.runCatchingCancellable
import java.io.File
import java.io.IOException
import java.security.PublicKey
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Where donations go: what the app was built with, or something newer the project has signed and published.
 *
 * The network is used by [refresh] only, which the donation page calls and nothing else does. What is kept from it
 * is checked again, signature included, every time it is read.
 */
@Singleton
class DonationRepository internal constructor(
	private val readAsset: (String) -> ByteArray?,
	private val directory: () -> File,
	private val httpClient: () -> OkHttpClient,
	private val baseUrl: String,
	private val trustedKeys: () -> List<PublicKey>,
	private val clock: () -> Long = System::currentTimeMillis,
) {

	@Inject
	constructor(
		@ApplicationContext context: Context,
		@BaseHttpClient httpClient: Lazy<OkHttpClient>,
	) : this(
		readAsset = { name ->
			try {
				context.assets.open("$ASSETS/$name").use { it.readBytes() }
			} catch (_: IOException) {
				null
			}
		},
		directory = { File(context.filesDir, ASSETS) },
		httpClient = { httpClient.get() },
		baseUrl = BuildConfig.PARSERS_BUNDLE_URL.trimEnd('/'),
		trustedKeys = { ParsersManifest.readKeys(BuildConfig.PARSERS_BUNDLE_KEY) },
	)

	private val mutex = Mutex()

	/** The methods that can be shown now. None once the addresses are too old to be trusted. */
	suspend fun getMethods(): List<DonationMethod> = withContext(Dispatchers.IO) {
		val config = current()
		if (config == null || config.isExpired(clock())) emptyList() else config.methods
	}

	/** Looks for newer addresses. Whatever goes wrong leaves the ones there are. */
	suspend fun refresh(): Boolean = withContext(Dispatchers.IO) {
		if (baseUrl.isEmpty()) return@withContext false
		mutex.withLock {
			runCatchingCancellable {
				val envelope = download(CONFIG_FILE, ParsersManifest.MAX_ENVELOPE_SIZE.toLong()) ?: return@runCatchingCancellable false
				val config = DonationConfig.parse(ParsersManifest.open(envelope, trustedKeys()))
				// An older file, though signed, would bring back an address that has been withdrawn
				if (config.version <= (current()?.version ?: 0L)) return@runCatchingCancellable false
				for (method in config.methods) {
					if (getImage(method) == null) {
						// Without its picture the address is still good, and can be copied
						runCatchingCancellable { downloadImage(method) }.onFailure { it.printStackTraceDebug() }
					}
				}
				write(CONFIG_FILE, envelope)
				true
			}.onFailure { it.printStackTraceDebug() }.getOrDefault(false)
		}
	}

	/** The original picture of the QR code, or `null` if there is none that is exactly the expected one. */
	suspend fun getImage(method: DonationMethod): ByteArray? = withContext(Dispatchers.IO) {
		sequenceOf(
			{ readAsset("${method.kind.id}.jpg") },
			{ File(directory(), imageName(method)).takeIf { it.isFile }?.readBytes() },
		).mapNotNull { runCatching(it).getOrNull() }.firstOrNull { it.sha256() == method.imageSha256 }
	}

	private fun current(): DonationConfig? {
		val builtIn = readAsset("config.json")?.let { runCatching { DonationConfig.parse(it) }.getOrNull() }
		val kept = runCatching {
			File(directory(), CONFIG_FILE).takeIf { it.isFile }?.readBytes()?.let {
				DonationConfig.parse(ParsersManifest.open(it, trustedKeys()))
			}
		}.getOrNull()
		return listOfNotNull(builtIn, kept).maxByOrNull { it.version }
	}

	private suspend fun downloadImage(method: DonationMethod) {
		val bytes = download(imageName(method), MAX_IMAGE_SIZE) ?: return
		if (bytes.sha256() == method.imageSha256) write(imageName(method), bytes)
	}

	private suspend fun download(name: String, limit: Long): ByteArray? {
		val request = Request.Builder().url("$baseUrl/$name").cacheControl(CacheControl.FORCE_NETWORK).build()
		return httpClient().newCall(request).await().use { response ->
			if (!response.isSuccessful) return null
			val source = response.body.source()
			if (source.request(limit + 1)) throw IOException("$name is larger than expected")
			source.readByteArray()
		}
	}

	private fun write(name: String, bytes: ByteArray) {
		val folder = directory()
		folder.mkdirs()
		val temp = File(folder, "$name.tmp")
		temp.writeBytes(bytes)
		val target = File(folder, name)
		if (!temp.renameTo(target)) {
			target.delete()
			if (!temp.renameTo(target)) throw IOException("Cannot write $name")
		}
	}

	private fun imageName(method: DonationMethod) = "donation-${method.imageSha256}.jpg"

	private fun ByteArray.sha256(): String = toByteString().sha256().hex()

	internal companion object {

		const val ASSETS = "donations"
		const val CONFIG_FILE = "donations-v1.json"
		private const val MAX_IMAGE_SIZE = 1024L * 1024
	}
}
