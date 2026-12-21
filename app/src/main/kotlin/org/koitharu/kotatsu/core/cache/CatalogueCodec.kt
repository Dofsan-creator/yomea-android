package org.koitharu.kotatsu.core.cache

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.koitharu.kotatsu.core.model.MangaSource
import org.koitharu.kotatsu.parsers.model.ContentRating
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.parsers.model.MangaState
import org.koitharu.kotatsu.parsers.model.MangaTag

internal object CatalogueCodec {

    private const val SCHEMA = 2

    private val json = Json {
        ignoreUnknownKeys = true
        allowSpecialFloatingPointValues = true
    }

    @Serializable
    private class Envelope(
        val schema: Int,
        val manga: List<StoredManga>,
    )

    internal fun isSafePersistentUrl(value: String): Boolean {
        if (value.isBlank() || value.length > 4096 ||
            value.any {
                it.isWhitespace() ||
                it.isISOControl() ||
                it == '\\'
            }
        ) {
            return false
        }

        val uri = try {
            java.net.URI(value)
        } catch (_: Exception) {
            return false
        }

        if (uri.isOpaque ||
            uri.rawUserInfo != null ||
            uri.rawQuery != null ||
            uri.rawFragment != null
        ) {
            return false
        }

        val path = uri.rawPath ?: return false

        if (path.split('/').any {
                it == "." || it == ".."
            }
        ) {
            return false
        }

        if (uri.scheme == null) {
            return uri.rawAuthority == null &&
                !value.startsWith("//") &&
                path.isNotBlank()
        }

        if (!uri.scheme.equals("https", ignoreCase = true) &&
            !uri.scheme.equals("http", ignoreCase = true)
        ) {
            return false
        }

        val host = uri.host ?: return false

        return host.contains('.') &&
            !host.last().isDigit() &&
            !host.endsWith(".local", ignoreCase = true) &&
            !host.endsWith(".localhost", ignoreCase = true) &&
            !host.endsWith(".internal", ignoreCase = true) &&
            (uri.port == -1 ||
                uri.port == 80 ||
                uri.port == 443)
    }

    fun encode(manga: List<Manga>): String {
        require(manga.isNotEmpty())
        require(manga.all {
            isSafePersistentUrl(it.url) &&
                isSafePersistentUrl(it.publicUrl)
        })
        return json.encodeToString(
            Envelope(SCHEMA, manga.map { StoredManga(it) })
        )
    }

    fun decode(
        payload: String,
        expectedSource: String,
    ): List<Manga>? {
        return try {
            val envelope = json.decodeFromString<Envelope>(payload)
            if (envelope.schema != SCHEMA) return null
            if (envelope.manga.isEmpty()) return null
            if (MangaSource(expectedSource).name != expectedSource) {
                return null
            }
            if (expectedSource == "UNKNOWN") return null
            if (envelope.manga.any { it.source != expectedSource }) {
                return null
            }
            if (envelope.manga.any {
                    !isSafePersistentUrl(it.url) ||
                    !isSafePersistentUrl(it.publicUrl) ||
                    it.coverUrl?.let { url ->
                        !isSafePersistentUrl(url)
                    } == true ||
                    it.largeCoverUrl?.let { url ->
                        !isSafePersistentUrl(url)
                    } == true
                }
            ) {
                return null
            }
            envelope.manga.map { it.toManga() }
        } catch (_: Exception) {
            null
        }
    }

    @Serializable
    private class StoredManga(
		val id: Long,
		val title: String,
		val altTitles: Set<String>,
		val url: String,
		val publicUrl: String,
		val rating: Float,
		val contentRating: String?,
		val coverUrl: String?,
		val largeCoverUrl: String?,
		val state: String?,
		val authors: Set<String>,
		val source: String,
		val tags: List<StoredTag>,
	) {

		constructor(manga: Manga) : this(
			id = manga.id,
			title = manga.title,
			altTitles = manga.altTitles,
			url = manga.url,
			publicUrl = manga.publicUrl,
			rating = manga.rating,
			contentRating = manga.contentRating?.name,
			coverUrl = manga.coverUrl?.takeIf { isSafePersistentUrl(it) },
			largeCoverUrl = manga.largeCoverUrl?.takeIf { isSafePersistentUrl(it) },
			state = manga.state?.name,
			authors = manga.authors,
			source = manga.source.name,
			tags = manga.tags.map { StoredTag(it.title, it.key) },
		)

		fun toManga(): Manga {
			val mangaSource = MangaSource(source)
			return Manga(
				id = id,
				title = title,
				altTitles = altTitles,
				url = url,
				publicUrl = publicUrl,
				rating = rating,
				contentRating = contentRating?.let { name -> ContentRating.entries.find { it.name == name } },
				coverUrl = coverUrl,
				tags = tags.mapTo(LinkedHashSet()) { MangaTag(it.title, it.key, mangaSource) },
				state = state?.let { name -> MangaState.entries.find { it.name == name } },
				authors = authors,
				largeCoverUrl = largeCoverUrl,
				source = mangaSource,
			)
		}
	}

	@Serializable
	private class StoredTag(val title: String, val key: String)
}
