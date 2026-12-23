package org.koitharu.kotatsu.ads

/** Where an edition of Yomea with advertising could show some. The reader is not, and will not be, one of them. */
enum class AdPlacement {
	HOME,
	EXPLORE,
}

/** What an edition of the app may do. Yomea has a single one: every source, and no advertising. */
data class EditionCapabilities(
	val hasAds: Boolean,
	val hasMangaDex: Boolean,
) {

	companion object {

		/** Fixed when the app is built: nothing on a server can change it. */
		val CURRENT = EditionCapabilities(hasAds = false, hasMangaDex = true)
	}
}

/**
 * The only way the app will ever know about advertising. It is not called from any screen in this version, which has
 * no advertising library, request, permission or room for one: see docs/PLAN-0.2.9.md.
 */
interface AdsGateway {

	fun isAvailable(placement: AdPlacement): Boolean
}

object NoOpAdsGateway : AdsGateway {

	override fun isAvailable(placement: AdPlacement): Boolean = false
}
