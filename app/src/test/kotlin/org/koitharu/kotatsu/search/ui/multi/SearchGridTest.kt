package org.koitharu.kotatsu.search.ui.multi

import org.junit.Assert.assertEquals
import org.junit.Test
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.model.UnknownMangaSource
import org.koitharu.kotatsu.list.ui.model.MangaGridModel
import org.koitharu.kotatsu.parsers.model.Manga

/** 0.2.8: the search shows one grid, as the recommendations, with the closest titles first. */
class SearchGridTest {

	private fun item(id: Long, title: String, alt: Set<String> = emptySet()) = MangaGridModel(
		manga = Manga(
			id = id,
			title = title,
			altTitles = alt,
			url = "/$id",
			publicUrl = "https://example.com/$id",
			rating = -1f,
			contentRating = null,
			coverUrl = null,
			tags = emptySet(),
			state = null,
			authors = emptySet(),
			source = UnknownMangaSource,
		),
		override = null,
		counter = 0,
		progress = null,
		isFavorite = false,
		isSaved = false,
	)

	private fun row(vararg items: MangaGridModel, own: Boolean = false) = SearchResultsListModel(
		titleResId = if (own) R.string.history else 0,
		source = UnknownMangaSource,
		listFilter = null,
		sortOrder = null,
		list = items.toList(),
		error = null,
	)

	@Test
	fun closestTitlesComeFirstAndSourcesTakeTurns() {
		val first = row(item(1, "Cage of Eden"), item(2, "One Piece"), item(3, "One Piece Party"))
		val second = row(item(4, "Piece Maker of Flame"), item(5, "ONE PIECE"), item(6, "One Take"))
		val ids = SearchViewModel.flattenForGrid(listOf(first, second), "one piece").map { it.id }
		// both sources match the query, so their other titles stay, after the matching ones
		assertEquals(listOf(2L, 5L, 3L, 1L, 4L, 6L), ids)
	}

	@Test
	fun aSourceThatIgnoresTheQueryIsLeftOutWhenOthersMatch() {
		val matching = row(item(10, "One Piece"))
		val latestTitles = row(item(11, "Gamble Fish"), item(12, "Hajime no Ippo"))
		val ids = SearchViewModel.flattenForGrid(listOf(latestTitles, matching), "one piece").map { it.id }
		assertEquals(listOf(10L), ids)
	}

	@Test
	fun everythingIsKeptWhenNothingMatches() {
		val first = row(item(13, "ワンピース"))
		val second = row(item(14, "Gamble Fish"))
		val ids = SearchViewModel.flattenForGrid(listOf(first, second), "one piece").map { it.id }
		assertEquals(listOf(13L, 14L), ids)
	}

	@Test
	fun aTitleFoundTwiceIsShownOnce() {
		val history = row(item(7, "One Piece"), own = true)
		val source = row(item(7, "One Piece"), item(8, "One Piece: Strong World"))
		val ids = SearchViewModel.flattenForGrid(listOf(source, history), "One Piece").map { it.id }
		assertEquals(listOf(7L, 8L), ids)
	}

	@Test
	fun accentsCaseAndPunctuationAreIgnoredAndAltTitlesCount() {
		val needle = SearchViewModel.normalizeForSearch("Pokémon!")
		assertEquals("pokemon", needle)
		val manga = item(9, "Poketto Monsutā", alt = setOf("POKEMON")).manga
		assertEquals(3, SearchViewModel.relevance(manga, needle, listOf(needle)))
	}
}
