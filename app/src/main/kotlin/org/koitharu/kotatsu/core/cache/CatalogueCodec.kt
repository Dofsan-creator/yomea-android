package org.koitharu.kotatsu.core.cache

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.koitharu.kotatsu.core.model.MangaSource
import org.koitharu.kotatsu.parsers.model.ContentRating
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.parsers.model.MangaChapter
import org.koitharu.kotatsu.parsers.model.MangaState
import org.koitharu.kotatsu.parsers.model.MangaTag

internal object CatalogueCodec {

    private const val SCHEMA = 2
    private const val DETAILS_SCHEMA = 1

    private val json = Json {
        ignoreUnknownKeys = true
        allowSpecialFloatingPointValues = true
    }

    @Serializable
    private class Envelope(
        val schema: Int,
        val manga: List<StoredManga>,
    )

    /** Parameters that may carry a session or a signature. An address with one of them is never kept. */
    private val privateParameter = Regex(
        "(?i).*(token|session|sess|sid|auth|key|secret|sign|sig|hash|pass|pwd|user|email|login|jwt|grant|expire|credential).*"
    )

    /** Some sites tell a title by a parameter (`?title_no=12`): that is as public as a path. */
    internal fun isPublicQuery(rawQuery: String): Boolean = rawQuery.split('&').all { part ->
        val name = part.substringBefore('=')
        name.isNotEmpty() && !privateParameter.matches(name) && part.length <= 256
    }

    /** A cover may be marked `#cover` for its own parser, see ScanManga. No other fragment is kept. */
    internal fun isSafeCoverUrl(value: String): Boolean = isSafePersistentUrl(value.removeSuffix("#cover"))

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
            uri.rawQuery?.let { !isPublicQuery(it) } == true ||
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
        // One title with an unusual address is left out; it does not cost the others their offline copy
        val kept = manga.filter {
            isSafePersistentUrl(it.url) &&
                isSafePersistentUrl(it.publicUrl)
        }
        require(kept.isNotEmpty())
        return json.encodeToString(
            Envelope(SCHEMA, kept.map { StoredManga(it) })
        )
    }

    /** A title with its description and its chapters, to be opened again without a connection. */
    fun encodeDetails(manga: Manga): String {
        val chapters = requireNotNull(manga.chapters)
        require(chapters.isNotEmpty())
        require(isSafePersistentUrl(manga.url) && isSafePersistentUrl(manga.publicUrl))
        // All of them or none: a list with holes would pass for the whole one
        require(chapters.all { isSafePersistentUrl(it.url) })
        return json.encodeToString(
            DetailsEnvelope(
                schema = DETAILS_SCHEMA,
                manga = StoredManga(manga),
                description = manga.description,
                chapters = chapters.map { StoredChapter(it) },
            )
        )
    }

    fun decodeDetails(payload: String, expectedSource: String, expectedId: Long): Manga? = try {
        val envelope = json.decodeFromString<DetailsEnvelope>(payload)
        val manga = envelope.manga
        if (envelope.schema != DETAILS_SCHEMA || manga.source != expectedSource || manga.id != expectedId ||
            expectedSource == "UNKNOWN" || MangaSource(expectedSource).name != expectedSource ||
            envelope.chapters.isEmpty() || !isSafePersistentUrl(manga.url) || !isSafePersistentUrl(manga.publicUrl) ||
            envelope.chapters.any { !isSafePersistentUrl(it.url) }
        ) {
            null
        } else {
            val result = manga.toManga()
            result.copy(
                description = envelope.description,
                chapters = envelope.chapters.map { it.toChapter(result.source) },
            )
        }
    } catch (_: Exception) {
        null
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
                        !isSafeCoverUrl(url)
                    } == true ||
                    it.largeCoverUrl?.let { url ->
                        !isSafeCoverUrl(url)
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
			coverUrl = manga.coverUrl?.takeIf { isSafeCoverUrl(it) },
			largeCoverUrl = manga.largeCoverUrl?.takeIf { isSafeCoverUrl(it) },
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

	@Serializable
	private class DetailsEnvelope(
		val schema: Int,
		val manga: StoredManga,
		val description: String?,
		val chapters: List<StoredChapter>,
	)

	@Serializable
	private class StoredChapter(
		val id: Long,
		val title: String?,
		val number: Float,
		val volume: Int,
		val url: String,
		val scanlator: String?,
		val uploadDate: Long,
		val branch: String?,
	) {

		constructor(chapter: MangaChapter) : this(
			id = chapter.id,
			title = chapter.title,
			number = chapter.number,
			volume = chapter.volume,
			url = chapter.url,
			scanlator = chapter.scanlator,
			uploadDate = chapter.uploadDate,
			branch = chapter.branch,
		)

		fun toChapter(source: org.koitharu.kotatsu.parsers.model.MangaSource) = MangaChapter(
			id = id,
			title = title,
			number = number,
			volume = volume,
			url = url,
			scanlator = scanlator,
			uploadDate = uploadDate,
			branch = branch,
			source = source,
		)
	}
}
