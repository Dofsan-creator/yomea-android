package org.koitharu.kotatsu.suggestions.domain

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import org.koitharu.kotatsu.core.model.isNsfw
import org.koitharu.kotatsu.core.prefs.AppSettings
import org.koitharu.kotatsu.core.prefs.observeAsFlow
import org.koitharu.kotatsu.core.util.ext.printStackTraceDebug
import org.koitharu.kotatsu.discover.data.DiscoverDismissals
import org.koitharu.kotatsu.discover.domain.DiscoverRanking
import org.koitharu.kotatsu.parsers.model.Manga
import javax.inject.Inject

/** Subscribe to storage while enabled; don't take a one-shot snapshot of the worker's results. */
internal fun <T> observeEnabledRecommendations(
	enabled: Flow<Boolean>,
	stored: () -> Flow<List<T>>,
): Flow<List<T>> = enabled.flatMapLatest { if (it) stored() else flowOf(emptyList()) }

/** Shared, non-adult preview for Home and Explore. No network request on opening either screen. */
class RecommendationFeed @Inject constructor(
	private val repository: SuggestionRepository,
	private val settings: AppSettings,
	private val dismissals: DiscoverDismissals,
) {
	fun observe(): Flow<List<Manga>> = combine(
		observeEnabledRecommendations(settings.observeAsFlow(AppSettings.KEY_SUGGESTIONS) { isSuggestionsEnabled }) {
			repository.observeAll()
		},
		dismissals.observe(),
		settings.observeAsFlow(AppSettings.KEY_SUGGESTIONS_EXCLUDE_TAGS) { suggestionsTagsBlacklist },
	) { list, dismissed, excluded ->
		val blacklist = TagsBlacklist(excluded, 0.4f)
		list.filterNot { dismissed.matches(it) || it.isNsfw() || DiscoverRanking.isAdult(it) || it in blacklist }
	}.catch { error ->
		// A recommendation read error must not take down the source catalogue.
		error.printStackTraceDebug()
		emit(emptyList())
	}
}
