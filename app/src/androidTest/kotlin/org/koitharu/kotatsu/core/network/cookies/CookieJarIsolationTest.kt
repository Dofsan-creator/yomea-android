package org.koitharu.kotatsu.core.network.cookies

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import android.content.Context
import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CookieJarIsolationTest {

    private val mangaDex = "https://mangadex.org/".toHttpUrl()
    private val animeSama = "https://anime-sama.tv/".toHttpUrl()

    private fun cookie(url: okhttp3.HttpUrl, name: String): Cookie =
        Cookie.Builder()
            .name(name)
            .value("test")
            .hostOnlyDomain(url.host)
            .path("/")
            .build()

    @Test
    fun preferencesJarIsolatesCookiesByDomain() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val jar = PreferencesCookieJar(context)

        val mdCookie = cookie(mangaDex, "yomea_md_test")
        val animeCookie = cookie(animeSama, "yomea_anime_test")

        try {
            jar.saveFromResponse(mangaDex, listOf(mdCookie))
            jar.saveFromResponse(animeSama, listOf(animeCookie))

            assertEquals(
                listOf(mdCookie),
                jar.loadForRequest(mangaDex)
                    .filter { it.name == mdCookie.name }
            )

            assertEquals(
                listOf(animeCookie),
                jar.loadForRequest(animeSama)
                    .filter { it.name == animeCookie.name }
            )

            assertFalse(
                jar.loadForRequest(mangaDex)
                    .any { it.name == animeCookie.name }
            )

            assertFalse(
                jar.loadForRequest(animeSama)
                    .any { it.name == mdCookie.name }
            )

            jar.removeCookies(mangaDex) {
                it.name == mdCookie.name
            }

            assertFalse(
                jar.loadForRequest(mangaDex)
                    .any { it.name == mdCookie.name }
            )

            assertTrue(
                jar.loadForRequest(animeSama)
                    .any { it.name == animeCookie.name }
            )
        } finally {
            jar.removeCookies(mangaDex) { it.name == mdCookie.name }
            jar.removeCookies(animeSama) { it.name == animeCookie.name }
        }
    }

    @Test
    fun androidJarIsolatesCookiesByDomain() {
        val jar = AndroidCookieJar()

        val mdCookie = cookie(mangaDex, "yomea_md_test")
        val animeCookie = cookie(animeSama, "yomea_anime_test")

        try {
            jar.saveFromResponse(mangaDex, listOf(mdCookie))
            jar.saveFromResponse(animeSama, listOf(animeCookie))

            assertTrue(
                jar.loadForRequest(mangaDex)
                    .any { it.name == mdCookie.name }
            )

            assertFalse(
                jar.loadForRequest(mangaDex)
                    .any { it.name == animeCookie.name }
            )

            assertTrue(
                jar.loadForRequest(animeSama)
                    .any { it.name == animeCookie.name }
            )

            assertFalse(
                jar.loadForRequest(animeSama)
                    .any { it.name == mdCookie.name }
            )
        } finally {
            jar.removeCookies(mangaDex) { it.name == mdCookie.name }
            jar.removeCookies(animeSama) { it.name == animeCookie.name }
        }
    }
}
