package org.koitharu.kotatsu.core.db

import android.database.DatabaseUtils.sqlEscapeString
import org.koitharu.kotatsu.core.parser.bundle.ActiveParsers
import org.koitharu.kotatsu.parsers.model.ContentType

/**
 * The "18+" filter of the lists (0.2.8, point 11): every adult title, not only those marked so.
 * A title counts as adult when it is marked adult, comes from an adult source (HentaiOrigines,
 * HentaiZone…) or has an adult genre. The lists are only filtered: nothing is changed in the data.
 */
internal object AdultContentFilter {

	/** Genre names, lower case, that only adult titles carry (as the sources name them). */
	val ADULT_GENRES = listOf(
		"hentai", "ecchi", "mature", "smut", "adult", "adulte", "adultes", "pornhwa", "porn", "yaoi (18+)",
		"18+", "+18", "nsfw", "erotica", "érotique", "erotique", "sexual violence", "lemon",
	)

	/** SQL condition on the `manga` table joined to a list whose manga id is [mangaId]. */
	fun condition(mangaId: String): String {
		val sources = ActiveParsers.sources
			.filter { it.contentType == ContentType.HENTAI }
			.joinToString(",") { sqlEscapeString(it.name) }
		val genres = ADULT_GENRES.joinToString(",") { sqlEscapeString(it) }
		return buildString {
			append("(manga.nsfw = 1")
			if (sources.isNotEmpty()) {
				append(" OR manga.source IN (").append(sources).append(')')
			}
			append(" OR EXISTS(SELECT 1 FROM manga_tags LEFT JOIN tags ON tags.tag_id = manga_tags.tag_id")
			append(" WHERE manga_tags.manga_id = ").append(mangaId)
			append(" AND LOWER(tags.title) IN (").append(genres).append(")))")
		}
	}
}
