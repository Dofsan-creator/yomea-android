package org.koitharu.kotatsu.donate.domain

import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.math.BigInteger
import java.security.MessageDigest

/** A way to support Yomea. The order is the one of the page. */
enum class DonationKind(val id: String, val network: String?) {
	BINANCE_PAY("binance_pay", null),
	USDT_BEP20("usdt_bep20", "BNB Smart Chain (BEP20)"),
	USDT_TRC20("usdt_trc20", "Tron (TRC20)"),
}

class DonationMethod(
	val kind: DonationKind,
	/** The address on the network, or the Binance identifier. */
	val address: String,
	/** The smallest deposit the network's address takes in, as it is shown. */
	val minimum: String?,
	/** The hash of the picture of the QR code that stands for [address]. */
	val imageSha256: String,
)

/**
 * Where donations go. Money sent to a wrong address is lost, so anything unexpected refuses the whole of it.
 *
 * A method that is no longer to be used is left out of the list, or has `"enabled": false`.
 */
class DonationConfig private constructor(
	val version: Long,
	/** In seconds since the epoch. Past it the addresses are not shown any more. */
	val expiresAt: Long,
	val methods: List<DonationMethod>,
) {

	fun isExpired(nowMs: Long): Boolean = nowMs / 1000 >= expiresAt

	companion object {

		private const val TYPE = "yomea-donations"
		private const val FORMAT = 1
		private val SHA256 = Regex("[0-9a-f]{64}")
		private val BINANCE_ID = Regex("[0-9]{6,12}")
		private val BSC_ADDRESS = Regex("0x[0-9a-fA-F]{40}")
		private val MINIMUM = Regex("[0-9]{1,6}(\\.[0-9]{1,8})? USDT")
		private const val BASE58 = "123456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz"

		@Throws(DonationConfigException::class)
		fun parse(payload: ByteArray): DonationConfig = try {
			parse(JSONObject(String(payload, Charsets.UTF_8)))
		} catch (e: JSONException) {
			throw DonationConfigException("Unreadable donation settings", e)
		}

		private fun parse(json: JSONObject): DonationConfig {
			// The key also signs parsers: what is signed as one is never taken for the other
			check(json.getString("type") == TYPE, "type")
			check(json.getInt("format") == FORMAT, "format")
			val version = json.getLong("version")
			check(version > 0, "version")
			val expiresAt = json.getLong("expiresAt")
			check(expiresAt > 0, "expiry")
			val array = json.getJSONArray("methods")
			val methods = ArrayList<DonationMethod>(array.length())
			for (i in 0 until array.length()) {
				val item = array.getJSONObject(i)
				// A kind added later is not for this version of the app, and must not cost it the news of the others
				val kind = DonationKind.entries.find { it.id == item.getString("id") } ?: continue
				if (!item.optBoolean("enabled", true)) continue
				val address = item.getString("address")
				check(isAddressValid(kind, address), "address of ${kind.id}")
				val minimum = if (item.has("minimum")) item.getString("minimum") else null
				check(minimum == null || MINIMUM.matches(minimum), "minimum of ${kind.id}")
				val image = item.getString("image")
				check(SHA256.matches(image), "image of ${kind.id}")
				check(methods.none { it.kind == kind }, "second ${kind.id}")
				methods += DonationMethod(kind, address, minimum, image)
			}
			return DonationConfig(version, expiresAt, methods.sortedBy { it.kind.ordinal })
		}

		private fun check(isExpected: Boolean, what: String) {
			if (!isExpected) throw DonationConfigException("Unexpected $what in the donation settings")
		}

		internal fun isAddressValid(kind: DonationKind, address: String): Boolean = when (kind) {
			DonationKind.BINANCE_PAY -> BINANCE_ID.matches(address)
			DonationKind.USDT_BEP20 -> BSC_ADDRESS.matches(address)
			DonationKind.USDT_TRC20 -> isTronAddress(address)
		}

		/** Base58Check: a single wrong character does not pass. */
		private fun isTronAddress(address: String): Boolean {
			if (address.length != 34 || address[0] != 'T') return false
			var number = BigInteger.ZERO
			for (c in address) {
				val digit = BASE58.indexOf(c)
				if (digit < 0) return false
				number = number.multiply(BigInteger.valueOf(58)).add(BigInteger.valueOf(digit.toLong()))
			}
			val bytes = number.toByteArray()
			if (bytes.size != 25 || bytes[0] != 0x41.toByte()) return false
			val sha = MessageDigest.getInstance("SHA-256")
			val sum = sha.digest(sha.digest(bytes.copyOf(21)))
			return (0 until 4).all { sum[it] == bytes[21 + it] }
		}
	}
}

class DonationConfigException(message: String, cause: Throwable? = null) : IOException(message, cause)
