package org.koitharu.kotatsu.explore.ui

import androidx.collection.LongSet
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.plus
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.db.MangaDatabase
import org.koitharu.kotatsu.core.model.MangaSourceInfo
import org.koitharu.kotatsu.core.model.isNsfw
import org.koitharu.kotatsu.core.os.AppShortcutManager
import org.koitharu.kotatsu.core.prefs.AppSettings
import org.koitharu.kotatsu.core.prefs.observeAsFlow
import org.koitharu.kotatsu.core.prefs.observeAsStateFlow
import org.koitharu.kotatsu.core.ui.BaseViewModel
import org.koitharu.kotatsu.core.ui.util.ReversibleAction
import org.koitharu.kotatsu.core.util.ext.MutableEventFlow
import org.koitharu.kotatsu.core.util.ext.call
import org.koitharu.kotatsu.discover.data.DiscoverDismissals
import org.koitharu.kotatsu.explore.data.MangaSourcesRepository
import org.koitharu.kotatsu.explore.data.SourcePreset
import org.koitharu.kotatsu.explore.data.SourcePresetsRepository
import org.koitharu.kotatsu.explore.domain.ExploreRepository
import org.koitharu.kotatsu.explore.ui.model.ExploreButtons
import org.koitharu.kotatsu.explore.ui.model.ExploreWrapBanner
import org.koitharu.kotatsu.wrap.domain.WrapAvailability
import org.koitharu.kotatsu.explore.ui.model.MangaSourceItem
import org.koitharu.kotatsu.explore.ui.model.RecommendationsItem
import org.koitharu.kotatsu.list.ui.model.EmptyHint
import org.koitharu.kotatsu.list.ui.model.ListHeader
import org.koitharu.kotatsu.list.ui.model.ListModel
import org.koitharu.kotatsu.list.ui.model.LoadingState
import org.koitharu.kotatsu.list.ui.model.MangaCompactListModel
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.parsers.model.MangaSource
import org.koitharu.kotatsu.sourcescore.domain.SourceRanker
import org.koitharu.kotatsu.parsers.util.runCatchingCancellable
import org.koitharu.kotatsu.suggestions.domain.SuggestionRepository
import javax.inject.Inject

@HiltViewModel
class ExploreViewModel @Inject constructor(
	private val settings: AppSettings,
	private val suggestionRepository: SuggestionRepository,
	private val exploreRepository: ExploreRepository,
	private val sourcesRepository: MangaSourcesRepository,
	private val presetsRepository: SourcePresetsRepository,
	private val shortcutManager: AppShortcutManager,
	private val sourceRanker: SourceRanker,
	private val dismissals: DiscoverDismissals,
	private val db: MangaDatabase,
) : BaseViewModel() {

	val isGrid = settings.observeAsStateFlow(
		key = AppSettings.KEY_SOURCES_GRID,
		scope = viewModelScope + Dispatchers.IO,
		valueProducer = { isSourcesGridMode },
	)

	val isAllSourcesEnabled = settings.observeAsStateFlow(
		scope = viewModelScope + Dispatchers.IO,
		key = AppSettings.KEY_SOURCES_ENABLED_ALL,
		valueProducer = { isAllSourcesEnabled },
	)

	private val isSuggestionsEnabled = settings.observeAsFlow(
		key = AppSettings.KEY_SUGGESTIONS,
		valueProducer = { isSuggestionsEnabled },
	)

	private val activePresetFlow: StateFlow<SourcePreset?> = settings.observeAsFlow(
		key = AppSettings.KEY_ACTIVE_SOURCE_PRESET,
		valueProducer = { activeSourcePresetId },
	).flatMapLatest { id ->
		if (id == 0L) flowOf(null) else presetsRepository.observe(id)
	}.stateIn(viewModelScope + Dispatchers.Default, SharingStarted.Eagerly, null)

	val onOpenManga = MutableEventFlow<Manga>()
	val onActionDone = MutableEventFlow<ReversibleAction>()
	val onShowSuggestionsTip = MutableEventFlow<Unit>()
	private val randomLoading = MutableStateFlow(false)
	val isRandomLoading: StateFlow<Boolean> = randomLoading

	val presets: StateFlow<List<SourcePreset>> = presetsRepository.observeAll()
		.stateIn(viewModelScope + Dispatchers.Default, SharingStarted.Eagerly, emptyList())

	private val presetSelectionFlow = combine(activePresetFlow, presets) { active, available ->
		PresetSelection(active, active != null || available.isNotEmpty())
	}

	val activePresetId: Long
		get() = settings.activeSourcePresetId

	val isPresetActive: Boolean
		get() = activePresetFlow.value != null

	fun setActivePreset(presetId: Long) {
		settings.activeSourcePresetId = presetId
	}

	val content: StateFlow<List<ListModel>> = isLoading.flatMapLatest { loading ->
		if (loading) {
			flowOf(getLoadingStateList())
		} else {
			createContentFlow()
		}
	}.stateIn(viewModelScope + Dispatchers.Default, SharingStarted.Eagerly, getLoadingStateList())

	init {
		launchJob(Dispatchers.Default) {
			if (!settings.isSuggestionsEnabled && settings.isTipEnabled(TIP_SUGGESTIONS)) {
				onShowSuggestionsTip.call(Unit)
			}
		}
	}

	fun openRandom() {
		if (!randomLoading.compareAndSet(false, true)) return
		launchJob(Dispatchers.Default) {
			try {
				val manga = exploreRepository.findRandomManga(tagsLimit = 8)
				onOpenManga.call(manga)
			} finally {
				randomLoading.value = false
			}
		}
	}

	fun disableSources(sources: Collection<MangaSource>) {
		launchJob(Dispatchers.Default) {
			val preset = activePresetFlow.value
			if (preset != null) {
				val namesToRemove = sources.mapTo(HashSet(sources.size)) { it.name }
				val updated = preset.sources - namesToRemove
				presetsRepository.updatePresetSources(preset.id, updated)
				val message = if (sources.size == 1) R.string.source_disabled else R.string.sources_disabled
				onActionDone.call(ReversibleAction(message, null))
			} else {
				val rollback = sourcesRepository.setSourcesEnabled(sources, isEnabled = false)
				val message = if (sources.size == 1) R.string.source_disabled else R.string.sources_disabled
				onActionDone.call(ReversibleAction(message, rollback))
			}
		}
	}

	fun requestPinShortcut(source: MangaSource) {
		launchLoadingJob(Dispatchers.Default) {
			shortcutManager.requestPinShortcut(source)
		}
	}

	fun setSourcesPinned(sources: Collection<MangaSource>, isPinned: Boolean) {
		launchJob(Dispatchers.Default) {
			sourcesRepository.setIsPinned(sources, isPinned)
			val message = if (sources.size == 1) {
				if (isPinned) R.string.source_pinned else R.string.source_unpinned
			} else {
				if (isPinned) R.string.sources_pinned else R.string.sources_unpinned
			}
			onActionDone.call(ReversibleAction(message, null))
		}
	}

	fun respondSuggestionTip(isAccepted: Boolean) {
		settings.isSuggestionsEnabled = isAccepted
		settings.closeTip(TIP_SUGGESTIONS)
	}

	fun sourcesSnapshot(ids: LongSet): List<MangaSourceInfo> {
		return content.value.mapNotNull {
			(it as? MangaSourceItem)?.takeIf { x -> x.id in ids }?.source
		}
	}

	private fun observeSourcesForDisplay(): Flow<List<MangaSourceInfo>> =
		activePresetFlow.flatMapLatest { preset: SourcePreset? ->
			if (preset != null) {
				// Same ordering rules as the enabled list, and re-sorted when scores download.
				combine(
					sourcesRepository.observeSourcesSortOrder(),
					sourcesRepository.observeScoreUpdates(),
				) { order, _ ->
					sourcesRepository.sortForDisplay(getPresetSources(preset), order)
				}
			} else {
				sourcesRepository.observeEnabledSources()
			}
		}

	private fun getPresetSources(preset: SourcePreset): List<MangaSourceInfo> {
		if (preset.sources.isEmpty()) return emptyList()
		val skipNsfw = settings.isNsfwContentDisabled
		return sourcesRepository.allMangaSources
			.filter { it.name in preset.sources && (!skipNsfw || !it.isNsfw()) }
			.map { MangaSourceInfo(it, isEnabled = true, isPinned = false) }
	}

	private fun createContentFlow() = combine(
		observeSourcesForDisplay(),
		getSuggestionFlow(),
		isGrid,
		isAllSourcesEnabled,
		presetSelectionFlow,
	) { sources, suggestions, grid, allSourcesEnabled, selection ->
		buildList(sources, suggestions, grid, allSourcesEnabled, selection)
	}.withErrorHandling()

	private suspend fun buildList(
		sources: List<MangaSourceInfo>,
		recommendation: List<Manga>,
		isGrid: Boolean,
		allSourcesEnabled: Boolean,
		selection: PresetSelection,
	): List<ListModel> {
		val result = ArrayList<ListModel>(sources.size + 3)
		if (selection.showSelector) {
			result += ExploreButtons(activePresetName = selection.active?.title)
		}
		if (sources.isNotEmpty()) {
			result += ListHeader(
				textRes = R.string.remote_sources,
				buttonTextRes = if (selection.active != null || allSourcesEnabled) R.string.manage else R.string.catalog,
			)
			// Markers come from the community score, ranked within this user's language. A failure
			// here just means no markers - it must never cost the source list itself.
			val trending = runCatchingCancellable {
				sourceRanker.trendingSources(sources.map { it.mangaSource })
			}.getOrDefault(emptySet())
			sources.mapTo(result) { MangaSourceItem(it, isGrid, it.name in trending) }
		} else {
			result += EmptyHint(
				icon = R.drawable.ic_empty_common,
				textPrimary = if (selection.active != null) R.string.explore_empty_source_set else R.string.no_manga_sources,
				textSecondary = if (selection.active != null) R.string.explore_empty_source_set_hint else R.string.no_manga_sources_text,
				actionStringRes = if (selection.active != null) R.string.source_presets else if (allSourcesEnabled) R.string.manage else R.string.catalog,
			)
		}
		// Keep optional recommendations and the annual summary after the primary source list.
		if (recommendation.isNotEmpty()) {
			result += ListHeader(R.string.suggestions, R.string.more, R.id.nav_suggestions)
			result += RecommendationsItem(recommendation.toRecommendationList())
		}
		val earliestStatsMs = runCatchingCancellable {
			db.getStatsDao().getEarliestSessionTimestamp()
		}.getOrNull()
		if (WrapAvailability.isAvailableForUser(earliestStatsMs)) {
			result += ExploreWrapBanner(WrapAvailability.WRAP_YEAR)
		}
		return result
	}

	private fun getLoadingStateList(): List<ListModel> = listOfNotNull(
		ExploreButtons(activePresetName = activePresetFlow.value?.title).takeIf {
			activePresetFlow.value != null || presets.value.isNotEmpty()
		},
		LoadingState(),
	)

	private data class PresetSelection(val active: SourcePreset?, val showSelector: Boolean)

	private fun getSuggestionFlow() = combine(
		isSuggestionsEnabled.mapLatest { isEnabled ->
			if (isEnabled) {
				runCatchingCancellable {
					// More than shown: some of them may have been passed on since they were stored
					suggestionRepository.getRandomList(SUGGESTIONS_COUNT * 2)
				}.getOrDefault(emptyList())
			} else {
				emptyList()
			}
		},
		dismissals.observe(),
	) { list, dismissed ->
		list.filterNot { dismissed.matches(it) }.take(SUGGESTIONS_COUNT)
	}

	private fun List<Manga>.toRecommendationList() = map { manga ->
		MangaCompactListModel(
			manga = manga,
			override = null,
			subtitle = manga.tags.joinToString { it.title },
			counter = 0,
		)
	}

	companion object {

		private const val TIP_SUGGESTIONS = "suggestions"
		private const val SUGGESTIONS_COUNT = 8
	}
}
