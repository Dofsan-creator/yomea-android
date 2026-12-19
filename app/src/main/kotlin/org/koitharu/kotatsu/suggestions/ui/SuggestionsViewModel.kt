package org.koitharu.kotatsu.suggestions.ui

import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.plus
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.parser.MangaDataRepository
import org.koitharu.kotatsu.core.prefs.AppSettings
import org.koitharu.kotatsu.core.prefs.observeAsFlow
import org.koitharu.kotatsu.core.util.ext.onFirst
import org.koitharu.kotatsu.discover.data.DiscoverDismissals
import org.koitharu.kotatsu.discover.domain.MangaDismisser
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.list.domain.MangaListMapper
import org.koitharu.kotatsu.list.domain.QuickFilterListener
import org.koitharu.kotatsu.list.ui.MangaListViewModel
import org.koitharu.kotatsu.list.ui.model.EmptyState
import org.koitharu.kotatsu.list.ui.model.LoadingState
import org.koitharu.kotatsu.list.ui.model.toErrorState
import org.koitharu.kotatsu.suggestions.data.SuggestionLog
import org.koitharu.kotatsu.suggestions.data.SuggestionSurface
import org.koitharu.kotatsu.suggestions.domain.SuggestionRepository
import org.koitharu.kotatsu.suggestions.domain.observeEnabledRecommendations
import org.koitharu.kotatsu.suggestions.domain.SuggestionsListQuickFilter
import javax.inject.Inject
import org.koitharu.kotatsu.local.data.LocalStorageChanges
import org.koitharu.kotatsu.local.domain.model.LocalManga
import kotlinx.coroutines.flow.SharedFlow

@HiltViewModel
class SuggestionsViewModel @Inject constructor(
	repository: SuggestionRepository,
	private val suggestionSettings: AppSettings,
	private val mangaListMapper: MangaListMapper,
	private val quickFilter: SuggestionsListQuickFilter,
	private val suggestionsScheduler: SuggestionsWorker.Scheduler,
	dismissals: DiscoverDismissals,
	private val dismisser: MangaDismisser,
	private val suggestionLog: SuggestionLog,
	mangaDataRepository: MangaDataRepository,
	@LocalStorageChanges localStorageChanges: SharedFlow<LocalManga?>,
) : MangaListViewModel(suggestionSettings, mangaDataRepository, localStorageChanges), QuickFilterListener by quickFilter {

	val suggestionsEnabled = suggestionSettings.observeAsFlow(AppSettings.KEY_SUGGESTIONS) { isSuggestionsEnabled }
		.stateIn(viewModelScope + Dispatchers.Default, SharingStarted.Eagerly, suggestionSettings.isSuggestionsEnabled)

	override val listMode = suggestionSettings.observeAsFlow(AppSettings.KEY_LIST_MODE_SUGGESTIONS) { suggestionsListMode }
		.stateIn(viewModelScope + Dispatchers.Default, SharingStarted.Eagerly, suggestionSettings.suggestionsListMode)

	override val content = combine(
		observeEnabledRecommendations(suggestionsEnabled) {
			quickFilter.appliedOptions.combineWithSettings().flatMapLatest { repository.observeAll(0, it) }
		},
		quickFilter.appliedOptions,
		observeListModeWithTriggers(),
		dismissals.observe(),
		suggestionsEnabled,
	) { stored, filters, mode, dismissed, enabled ->
		// Also what was passed on since the worker last ran, or under another name than the one it is stored by
		val list = stored.filterNot { dismissed.matches(it) }
		when {
			!enabled -> listOf(EmptyState(
				icon = R.drawable.ic_empty_common,
				textPrimary = R.string.suggestions_unavailable_text,
				textSecondary = 0,
				actionStringRes = R.string.settings,
			))
			list.isEmpty() -> if (filters.isEmpty()) {
				listOf(
					EmptyState(
						icon = R.drawable.ic_empty_common,
						textPrimary = R.string.nothing_found,
						textSecondary = R.string.text_suggestion_holder,
						actionStringRes = R.string.update,
					),
				)
			} else {
				listOfNotNull(
					quickFilter.filterItem(filters),
					EmptyState(
						icon = R.drawable.ic_empty_common,
						textPrimary = R.string.nothing_found,
						textSecondary = R.string.text_empty_holder_secondary_filtered,
						actionStringRes = 0,
					),
				)
			}

			else -> buildList(list.size + 1) {
				quickFilter.filterItem(filters)?.let(::add)
				mangaListMapper.toListModelList(this, list, mode)
			}
		}
	}.onStart {
		loadingCounter.increment()
	}.onFirst {
		loadingCounter.decrement()
	}.catch {
		emit(listOf(it.toErrorState(canRetry = false)))
	}.stateIn(viewModelScope + Dispatchers.Default, SharingStarted.Eagerly, listOf(LoadingState()))

	override fun onRefresh() = Unit

	override fun onRetry() = Unit

	/** @return what to pass to [undoDismiss] to take them back */
	fun dismiss(manga: Collection<Manga>): List<String> = dismisser.dismiss(manga)

	fun undoDismiss(keys: Collection<String>) = dismisser.undo(keys)

	/** The reader tapped a suggestion to open it. */
	fun onOpened(manga: Manga) {
		launchJob(Dispatchers.Default) {
			suggestionLog.logOpen(SuggestionSurface.SUGGESTIONS, manga.id, manga.title)
		}
	}

	fun updateSuggestions() {
		launchJob(Dispatchers.Default) {
			if (suggestionSettings.isSuggestionsEnabled) suggestionsScheduler.startNow()
		}
	}
}
