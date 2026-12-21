package org.koitharu.kotatsu.core.cache

import java.net.URI
import java.net.URISyntaxException

internal object CoverIndexPolicy {

    private const val UUID =
        "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-" +
        "[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-" +
        "[0-9a-fA-F]{12}"

    private val mangaDexPath = Regex(
        "/covers/$UUID/$UUID\\.jpg(?:\\.(?:256|512)\\.jpg)?"
    )

    fun allowedHosts(
        source: String,
        domain: String,
    ): Set<String> {
        if (source == "MANGADEX" && domain == "mangadex.org") {
            return setOf("uploads.mangadex.org")
        }

        val host = domain.lowercase(java.util.Locale.ROOT)

        if (!host.matches(Regex("[a-z0-9-]+(?:\\.[a-z0-9-]+)+")) ||
            host.last().isDigit() ||
            host.endsWith(".local") ||
            host.endsWith(".localhost") ||
            host.endsWith(".internal")
        ) {
            return emptySet()
        }

        return setOf(host)
    }

    fun publicCover(
        source: String,
        domain: String,
        value: String?,
    ): String? {
        if (source == "MANGADEX") {
            return if (domain == "mangadex.org") {
                mangaDexCover(value)
            } else null
        }

        if (value.isNullOrBlank() ||
            value.length > 4096 ||
            value.any { it.isWhitespace() || it.isISOControl() }
        ) {
            return null
        }

        val uri = try {
            URI(value)
        } catch (_: URISyntaxException) {
            return null
        }

        val host = uri.host ?: return null

        if (!uri.scheme.equals("https", ignoreCase = true) ||
            uri.rawUserInfo != null ||
            uri.rawQuery != null ||
            uri.rawFragment != null ||
            (uri.port != -1 && uri.port != 443) ||
            allowedHosts(source, domain).none {
                it.equals(host, ignoreCase = true)
            }
        ) {
            return null
        }

        val path = uri.rawPath ?: return null

        if (!path.matches(
                Regex("(?i)/[a-z0-9_./-]+\\.(jpg|jpeg|png|webp|avif|gif)")
            ) ||
            path.split('/').any { it == "." || it == ".." }
        ) {
            return null
        }

        return value
    }

    fun publicEntry(
        source: String,
        domain: String,
        entry: CoverIndexStore.Cover?,
    ): CoverIndexStore.Cover? {
        entry ?: return null

        val primary = publicCover(
            source, domain, entry.url,
        ) ?: return null

        return CoverIndexStore.Cover(
            url = primary,
            largeUrl = publicCover(
                source, domain, entry.largeUrl,
            ),
        )
    }

    fun mangaDexCover(value: String?): String? {
        if (value.isNullOrBlank() ||
            value.length > 4096 ||
            value.any { it.isWhitespace() || it.isISOControl() }
        ) {
            return null
        }

        val uri = try {
            URI(value)
        } catch (_: URISyntaxException) {
            return null
        }

        if (!uri.scheme.equals("https", ignoreCase = true) ||
            !uri.host.equals(
                "uploads.mangadex.org",
                ignoreCase = true,
            ) ||
            uri.rawUserInfo != null ||
            uri.rawQuery != null ||
            uri.rawFragment != null ||
            (uri.port != -1 && uri.port != 443)
        ) {
            return null
        }

        val path = uri.rawPath ?: return null

        if (!mangaDexPath.matches(path)) {
            return null
        }

        return value
    }

    fun mangaDexEntry(
        entry: CoverIndexStore.Cover?,
    ): CoverIndexStore.Cover? {
        entry ?: return null

        val primary = mangaDexCover(entry.url)
            ?: return null

        return CoverIndexStore.Cover(
            url = primary,
            largeUrl = mangaDexCover(entry.largeUrl),
        )
    }
}