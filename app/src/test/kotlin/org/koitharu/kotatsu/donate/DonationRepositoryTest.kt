package org.koitharu.kotatsu.donate

import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.ByteString.Companion.toByteString
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.koitharu.kotatsu.donate.domain.DonationConfig
import org.koitharu.kotatsu.donate.domain.DonationConfigException
import org.koitharu.kotatsu.donate.domain.DonationKind
import org.koitharu.kotatsu.donate.domain.DonationRepository
import java.io.File
import java.io.IOException
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Signature

class DonationRepositoryTest {

	@get:Rule
	val folder = TemporaryFolder()

	private val key: KeyPair = KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair()
	private val otherKey: KeyPair = KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair()
	private val published = HashMap<String, ByteArray>()
	private val requests = ArrayList<String>()
	private var isOffline = false
	private var now = 1_800_000_000_000L

	private val assets = File("").absoluteFile.let { if (File(it, "src/main").isDirectory) it else File(it, "app") }
		.resolve("src/main/assets/donations")

	private val client = OkHttpClient.Builder().addInterceptor { chain ->
		val name = chain.request().url.pathSegments.last()
		requests += name
		if (isOffline) throw IOException("offline")
		val body = published[name]
		Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).message("")
			.code(if (body == null) 404 else 200).body((body ?: ByteArray(0)).toResponseBody()).build()
	}.build()

	private fun repository() = DonationRepository(
		readAsset = { name -> File(assets, name).takeIf { it.isFile }?.readBytes() },
		directory = { folder.root },
		httpClient = { client },
		baseUrl = "https://example.org/files",
		trustedKeys = { listOf(key.public) },
		clock = { now },
	)

	private fun config(edit: JSONObject.() -> Unit = {}) =
		JSONObject(File(assets, "config.json").readText()).put("version", 2).apply(edit)

	private fun JSONObject.method(index: Int) = getJSONArray("methods").getJSONObject(index)

	private fun publish(config: JSONObject, by: KeyPair = key) {
		val payload = config.toString().toByteArray()
		val signature = Signature.getInstance("SHA256withECDSA").run {
			initSign(by.private)
			update(payload)
			sign()
		}
		published["donations-v1.json"] = JSONObject()
			.put("payload", payload.toByteString().base64())
			.put("signature", signature.toByteString().base64()).toString().toByteArray()
	}

	@Test
	fun theAppCarriesTheThreeMethodsAndTheirOriginalPictures() = runTest {
		val repository = repository()
		val methods = repository.getMethods()
		assertEquals(DonationKind.entries, methods.map { it.kind })
		assertEquals("1150945081", methods[0].address)
		assertEquals("0x79e84c6b665a713d253a234b07664c8a677771ec", methods[1].address)
		assertEquals("TQfbV7vawsw2frQWzrUnxJdFPfA1A3EvEH", methods[2].address)
		methods.forEach { assertNotNull(it.kind.id, repository.getImage(it)) }
		assertTrue("nothing is asked of the network", requests.isEmpty())
	}

	@Test
	fun worksOfflineAndWhenNothingIsPublished() = runTest {
		assertFalse(repository().refresh())
		isOffline = true
		assertFalse(repository().refresh())
		assertEquals(3, repository().getMethods().size)
	}

	@Test
	fun aSignedUpdateIsTakenAndKept() = runTest {
		val picture = byteArrayOf(1, 2, 3)
		val sha = picture.toByteString().sha256().hex()
		publish(config { method(0).put("address", "123456789").put("image", sha) })
		published["donation-$sha.jpg"] = picture
		assertTrue(repository().refresh())
		isOffline = true
		val method = repository().getMethods().first()
		assertEquals("123456789", method.address)
		assertArrayEquals(picture, repository().getImage(method))
	}

	@Test
	fun aWithdrawnMethodDisappearsAndAnOlderFileDoesNotBringItBack() = runTest {
		publish(config { put("version", 3); method(1).put("enabled", false) })
		assertTrue(repository().refresh())
		assertEquals(listOf(DonationKind.BINANCE_PAY, DonationKind.USDT_TRC20), repository().getMethods().map { it.kind })
		publish(config())
		assertFalse(repository().refresh())
		assertEquals(2, repository().getMethods().size)
	}

	@Test
	fun anotherSignatureIsRefused() = runTest {
		publish(config { method(0).put("address", "999999999") }, by = otherKey)
		assertFalse(repository().refresh())
		assertEquals("1150945081", repository().getMethods().first().address)
	}

	@Test
	fun aKeptFileThatWasChangedIsNotUsed() = runTest {
		publish(config { method(0).put("address", "123456789") })
		assertTrue(repository().refresh())
		publish(config { method(0).put("address", "999999999") }, by = otherKey)
		File(folder.root, "donations-v1.json").writeBytes(published.getValue("donations-v1.json"))
		assertEquals("1150945081", repository().getMethods().first().address)
	}

	@Test
	fun aChangedPictureIsNotShown() = runTest {
		val sha = byteArrayOf(1, 2, 3).toByteString().sha256().hex()
		publish(config { method(0).put("image", sha) })
		published["donation-$sha.jpg"] = byteArrayOf(9, 9, 9)
		assertTrue(repository().refresh())
		assertNull(repository().getImage(repository().getMethods().first()))
	}

	@Test
	fun expiredAddressesAreNotShownUntilRenewed() = runTest {
		now = 1_830_297_600_000L
		assertTrue(repository().getMethods().isEmpty())
		publish(config { put("expiresAt", 1_900_000_000L) })
		assertTrue(repository().refresh())
		assertEquals(3, repository().getMethods().size)
	}

	@Test
	fun anythingUnexpectedRefusesTheWhole() {
		val wrong = listOf<JSONObject.() -> Unit>(
			{ put("type", "parsers") },
			{ remove("type") },
			{ put("format", 2) },
			{ put("version", 0) },
			{ remove("expiresAt") },
			{ method(1).put("address", "0x79e84c6b665a713d253a234b07664c8a677771e") },
			{ method(2).put("address", "TQfbV7vawsw2frQWzrUnxJdFPfA1A3EvEh") },
			{ method(2).put("address", "0x79e84c6b665a713d253a234b07664c8a677771ec") },
			{ method(1).put("minimum", "free") },
			{ method(0).put("image", "../config.json") },
			{ getJSONArray("methods").put(method(0)) },
			{ put("methods", JSONArray().put("text")) },
		)
		for ((i, edit) in wrong.withIndex()) {
			try {
				DonationConfig.parse(config(edit).toString().toByteArray())
			} catch (_: DonationConfigException) {
				continue
			}
			throw AssertionError("Case $i was accepted")
		}
	}

	@Test
	fun aKindAddedLaterIsLeftOut() {
		val config = config { getJSONArray("methods").put(JSONObject().put("id", "other").put("address", "x")) }
		assertEquals(3, DonationConfig.parse(config.toString().toByteArray()).methods.size)
	}
}
