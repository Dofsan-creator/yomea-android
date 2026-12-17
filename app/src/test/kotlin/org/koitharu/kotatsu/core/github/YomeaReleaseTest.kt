package org.koitharu.kotatsu.core.github

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class YomeaReleaseTest {
	private fun release(code: Long = 7, tag: String = "v0.1.6", name: String = "yomea-$code.apk",
		digest: String = "sha256:" + "a".repeat(64), draft: Boolean = false,
		url: String = "https://github.com/Dofsan-creator/yomea-android/releases/download/$tag/$name"): JSONObject =
		JSONObject().put("id", code).put("tag_name", tag).put("draft", draft)
			.put("assets", JSONArray().put(JSONObject().put("name", name).put("size", 50000000)
				.put("digest", digest).put("state", "uploaded").put("browser_download_url", url)))

	@Test fun acceptsOfficialVersionedAsset() {
		val result = parseYomeaReleases(JSONArray().put(release()))
		assertEquals(1, result.size)
		assertEquals(7L, result.single().versionCode)
		assertEquals("0.1.6", result.single().name)
	}

	@Test fun rejectsDraftWrongAssetMissingDigestAndOtherHost() {
		val result = parseYomeaReleases(JSONArray().put(release(draft = true))
			.put(release(name = "app-debug.apk")).put(release(digest = ""))
			.put(release(url = "https://example.com/yomea-7.apk")))
		assertTrue(result.isEmpty())
	}
}
