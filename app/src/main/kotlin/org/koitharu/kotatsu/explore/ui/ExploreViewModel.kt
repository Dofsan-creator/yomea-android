package org.koitharu.kotatsu.explore.ui

import androidx.collection.LongSet
import android.content.Context
import org.koitharu.kotatsu.core.LocalizedAppContext
import org.koitharu.kotatsu.core.model.getTitle
import org.koitharu.kotatsu.core.model.getLocale
import org.koitharu.kotatsu.discover.domain.DiscoverRanking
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
import org.koitharu.kotatsu.core.util.ext.combine
import org.koitharu.kotatsu.discover.data.DiscoverDismissals
import org.koitharu.kotatsu.discover.domain.DiscoverCatalogSnapshot
import org.koitharu.kotatsu.explore.data.MangaSourcesRepository
import org.koitharu.kotatsu.explore.data.SourcePreset
import org.koitharu.kotatsu.explore.data.SourcePresetsRepository
import org.koitharu.kotatsu.explore.domain.ExploreRepository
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
	@LocalizedAppContext private val context: Context,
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

	val sourceQuery = MutableStateFlow("")
	val pinnedOnly = MutableStateFlow(false)
	fun searchSources(query: String) { sourceQuery.value = query }
	fun togglePinnedOnly() { pinnedOnly.value = !pinnedOnly.value }
	fun toggleGrid() { settings.isSourcesGridMode = !settings.isSourcesGridMode }
	fun setPrimaryLanguage(language: String) { settings.discoverPrimaryLanguage = language }

	val catalogue = combine(
		observeSourcesForDisplay(),
		settings.observeAsFlow(AppSettings.KEY_DISCOVER_PRIMARY_LANGUAGE) { discoverPrimaryLanguage },
		activePresetFlow,
	) { sources, language, preset -> DiscoverCatalogSnapshot(sources, language, preset?.id ?: 0L) }
		.withErrorHandling()
		.stateIn(viewModelScope + Dispatchers.Default, SharingStarted.Eagerly,
			DiscoverCatalogSnapshot(emptyList(), settings.discoverPrimaryLanguage, 0L))

	val activePreset = activePresetFlow

	val onOpenManga = MutableEventFlow<Manga>()
	val onActionDone = MutableEventFlow<ReversibleAction>()
	val onShowSuggestionsTip = MutableEventFlow<Unit>()
	private val randomLoading = MutableStateFlow(false)
	val isRandomLoading: StateFlow<Boolean> = randomLoading

	val presets: StateFlow<List<SourcePreset>> = presetsRepository.observeAll()
		.stateIn(viewModelScope + Dispatchers.Default, SharingStarted.Eagerly, emptyList())

	val activePresetId: Long
		get() = settings.activeSourcePresetId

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
					sourcesRepository.observePinnedNames(),
				) { order, _, _ ->
					sourcesRepository.sortForDisplay(sourcesRepository.getPresetSources(preset), order)
				}
			} else {
				sourcesRepository.observeEnabledSources()
			}
		}


	private fun createContentFlow() = combine(
		combine(catalogue, sourceQuery, pinnedOnly, ::Triple),
		getSuggestionFlow(),
		isGrid,
		isAllSourcesEnabled,
		activePresetFlow,
	) { (catalog, query, pinned), suggestions, grid, allSourcesEnabled, activePreset ->
		val matching = catalog.sources.filter {
			(!pinned || it.isPinned) && (query.isBlank() || it.getTitle(context).contains(query.trim(), true) || it.name.contains(query.trim(), true))
		}
		buildList(catalog, matching, suggestions, grid, allSourcesEnabled, activePreset, query.isNotBlank() || pinned)
	}.withErrorHandling()

	private suspend fun buildList(
		catalog: DiscoverCatalogSnapshot,
		sources: List<MangaSourceInfo>,
		recommendation: List<Manga>,
		isGrid: Boolean,
		allSourcesEnabled: Boolean,
		activePreset: SourcePreset?,
		isFiltered: Boolean,
	): List<ListModel> = buildList {
		fun section(title: Int, items: List<MangaSourceInfo>) {
			if (items.isEmpty()) return
			add(ListHeader(title, badge = items.size.toString()))
			items.sortedByDescending { catalog.priority(it) }.forEach { add(MangaSourceItem(it, isGrid, false)) }
		}
		val pinned = sources.filter { it.isPinned }
		val others = sources.filterNot { it.isPinned }
		section(R.string.yomea_discover_pins_title, pinned)
		section(R.string.yomea_sources_primary, others.filter { it.getLocale()?.language == catalog.language })
		section(R.string.yomea_sources_other, others.filter { it.getLocale()?.language != catalog.language })
		if (sources.isEmpty()) {
			add(EmptyHint(
				icon = R.drawable.ic_empty_common,
				textPrimary = when {
					isFiltered -> R.string.nothing_found
					activePreset != null -> R.string.explore_empty_source_set
					else -> R.string.no_manga_sources
				},
				textSecondary = when {
					isFiltered -> R.string.yomea_sources_empty_filter
					activePreset != null -> R.string.explore_empty_source_set_hint
					else -> R.string.no_manga_sources_text
				},
				actionStringRes = when {
					isFiltered -> 0
					activePreset != null -> R.string.source_presets
					allSourcesEnabled -> R.string.manage
					else -> R.string.catalog
				},
			))
		}
		if (!isFiltered) {
			val preferred = DiscoverRanking.distinctWorks(catalog.prefer(recommendation)).take(SUGGESTIONS_COUNT)
			if (preferred.isNotEmpty()) {
				add(ListHeader(R.string.yomea_sources_recommendations))
				add(RecommendationsItem(preferred.toRecommendationList()))
			}
			val earliestStatsMs = runCatchingCancellable { db.getStatsDao().getEarliestSessionTimestamp() }.getOrNull()
			if (WrapAvailability.isAvailableForUser(earliestStatsMs)) add(ExploreWrapBanner(WrapAvailability.WRAP_YEAR))
		}
	}

	private fun getLoadingStateList() = listOf(LoadingState())

	private fun getSuggestionFlow() = combine(
		isSuggestionsEnabled.mapLatest { isEnabled ->
			if (isEnabled) {
				runCatchingCancellable {
					// More than shown: some of them may have been passed on since they were stored
					suggestionRepository.getTopList(SUGGESTIONS_COUNT * 8)
				}.getOrDefault(emptyList())
			} else {
				emptyList()
			}
		},
		dismissals.observe(),
	) { list, dismissed ->
		list.filterNot { dismissed.matches(it) || DiscoverRanking.isAdult(it) }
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
