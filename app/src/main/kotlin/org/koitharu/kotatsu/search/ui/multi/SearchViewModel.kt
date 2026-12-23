package org.koitharu.kotatsu.search.ui.multi

import androidx.collection.ArraySet
import androidx.collection.LongSet
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.exceptions.CloudFlareProtectedException
import org.koitharu.kotatsu.core.exceptions.resolve.BackgroundVerifier
import org.koitharu.kotatsu.core.model.getLocale
import org.koitharu.kotatsu.core.model.MangaSourceInfo
import org.koitharu.kotatsu.discover.domain.DiscoverCatalogSnapshot
import org.koitharu.kotatsu.core.model.LocalMangaSource
import org.koitharu.kotatsu.core.model.UnknownMangaSource
import org.koitharu.kotatsu.core.model.isNsfw
import org.koitharu.kotatsu.core.nav.AppRouter
import org.koitharu.kotatsu.core.prefs.ListMode
import org.koitharu.kotatsu.core.ui.BaseViewModel
import org.koitharu.kotatsu.core.util.ext.append
import org.koitharu.kotatsu.core.util.ext.findCloudFlareException
import org.koitharu.kotatsu.core.util.ext.printStackTraceDebug
import org.koitharu.kotatsu.core.util.ext.toLocale
import org.koitharu.kotatsu.core.prefs.AppSettings
import org.koitharu.kotatsu.explore.data.MangaSourcesRepository
import org.koitharu.kotatsu.explore.data.SourcePresetsRepository
import org.koitharu.kotatsu.favourites.domain.FavouritesRepository
import org.koitharu.kotatsu.history.data.HistoryRepository
import org.koitharu.kotatsu.list.domain.MangaListMapper
import org.koitharu.kotatsu.list.ui.model.ButtonFooter
import org.koitharu.kotatsu.list.ui.model.EmptyState
import org.koitharu.kotatsu.list.ui.model.ListModel
import org.koitharu.kotatsu.list.ui.model.LoadingFooter
import org.koitharu.kotatsu.list.ui.model.LoadingState
import org.koitharu.kotatsu.list.ui.model.MangaListModel
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.parsers.model.MangaSource
import org.koitharu.kotatsu.parsers.model.MangaState
import org.koitharu.kotatsu.parsers.util.runCatchingCancellable
import org.koitharu.kotatsu.search.domain.SearchKind
import org.koitharu.kotatsu.search.domain.SearchV2Helper
import org.koitharu.kotatsu.sourcescore.domain.SourceRanker
import java.util.Locale
import javax.inject.Inject

private const val MAX_PARALLELISM = 4

/** Highest value [SearchViewModel.priority] returns: +2 for a locale match. */
private const val MAX_LOCALE_PRIORITY = 6.0

@HiltViewModel
class SearchViewModel @Inject constructor(
	savedStateHandle: SavedStateHandle,
	private val mangaListMapper: MangaListMapper,
	private val searchHelperFactory: SearchV2Helper.Factory,
	private val sourcesRepository: MangaSourcesRepository,
	private val historyRepository: HistoryRepository,
	private val favouritesRepository: FavouritesRepository,
	private val settings: AppSettings,
	private val presetsRepository: SourcePresetsRepository,
	private val sourceRanker: SourceRanker,
	private val backgroundVerifier: BackgroundVerifier,
) : BaseViewModel() {

	val query = savedStateHandle.get<String>(AppRouter.KEY_QUERY).orEmpty()
	val kind = savedStateHandle.get<SearchKind>(AppRouter.KEY_KIND) ?: SearchKind.SIMPLE

	private var includeDisabledSources = MutableStateFlow(false)
	private var pinnedOnly = MutableStateFlow(false)
	private var hideEmpty = MutableStateFlow(false)
	private val _selectedStates = MutableStateFlow<Set<MangaState>>(emptySet())
	val selectedStates: StateFlow<Set<MangaState>> = _selectedStates.asStateFlow()
	private val results = MutableStateFlow<List<SearchResultsListModel>>(emptyList())

	/**
	 * Where each source's results belong on screen, keyed by source name. Sources answer in whatever
	 * order the network allows; without this a fast obscure source would push a slow popular one
	 * down the page. Filled in before a sweep starts, so every result finds its entry.
	 */
	private val displayRanks = java.util.concurrent.ConcurrentHashMap<String, DisplayRank>()
	private val sweptSources = java.util.concurrent.CopyOnWriteArrayList<MangaSource>()

	/** What Cloudflare answered in place of each source, by source name, until the source answers itself. */
	private val blocked = java.util.concurrent.ConcurrentHashMap<String, CloudFlareProtectedException>()

	/** The sources that did not pass the check in the background, and need the reader for it. */
	private val _waitingForReader = MutableStateFlow<List<CloudFlareProtectedException>>(emptyList())
	val waitingForReader: StateFlow<List<CloudFlareProtectedException>> = _waitingForReader.asStateFlow()
	private var verificationJob: Job? = null
	private var openedVerification: MangaSource? = null

	private var searchJob: Job? = null
	private var stateRefreshJob: Job? = null

	val list: StateFlow<List<ListModel>> = combine(
		results,
		isLoading.dropWhile { !it },
		includeDisabledSources,
		hideEmpty,
		_selectedStates,
	) { list, loading, includeDisabled, _, states ->
		// 0.2.8: one grid, as the recommendations; a source that failed or answered nothing is not shown
		val rows = filterResultsByStates(list, states).filter { it.list.isNotEmpty() }.sortedForDisplay()
		val filteredList = flattenForGrid(rows, query)
		when {
			filteredList.isEmpty() -> listOf(
				when {
					loading -> LoadingState()
					else -> EmptyState(
						icon = R.drawable.ic_empty_common,
						textPrimary = R.string.nothing_found,
						textSecondary = R.string.text_search_holder_secondary,
						actionStringRes = 0,
					)
				},
			)

			loading -> filteredList + LoadingFooter()
			includeDisabled -> filteredList
			else -> filteredList + ButtonFooter(R.string.search_disabled_sources)
		}
	}.stateIn(viewModelScope + Dispatchers.Default, SharingStarted.Eagerly, listOf(LoadingState()))

	init {
		doSearch()
	}

	fun getItems(ids: LongSet): Set<Manga> {
		val snapshot = results.value
		val result = ArraySet<Manga>(ids.size)
		snapshot.forEach { x ->
			for (item in x.list) {
				if (item.id in ids) {
					result.add(item.manga)
				}
			}
		}
		return result
	}

	fun retry() {
		searchJob?.cancel()
		stateRefreshJob?.cancel()
		verificationJob?.cancel()
		blocked.clear()
		_waitingForReader.value = emptyList()
		results.value = emptyList()
		displayRanks.clear()
		sweptSources.clear()
		includeDisabledSources.value = false
		doSearch()
	}

	fun setPinnedOnly(value: Boolean) {
		if (pinnedOnly.value != value) {
			pinnedOnly.value = value
			retry()
		}
	}

	fun setHideEmpty(value: Boolean) {
		hideEmpty.value = value
	}

	fun toggleState(state: MangaState) {
		val updated = _selectedStates.updateAndGet { current ->
			if (state in current) current - state else current + state
		}
		refreshFilterCapableSources(updated)
	}

	private fun <T> MutableStateFlow<T>.updateAndGet(transform: (T) -> T): T {
		while (true) {
			val prev = value
			val next = transform(prev)
			if (compareAndSet(prev, next)) return next
		}
	}

	private fun refreshFilterCapableSources(states: Set<MangaState>) {
		val sourcesSnapshot = sweptSources.toList()
		if (sourcesSnapshot.isEmpty()) return
		val prevRefresh = stateRefreshJob
		stateRefreshJob = launchLoadingJob(Dispatchers.Default) {
			prevRefresh?.cancelAndJoin()
			val capable = sourcesSnapshot.filter { source ->
				runCatchingCancellable { searchHelperFactory.create(source).supportsStateFilter(kind) }.getOrDefault(false)
			}
			if (capable.isEmpty()) return@launchLoadingJob
			val semaphore = Semaphore(MAX_PARALLELISM)
			capable.map { source ->
				launch {
					semaphore.withPermit {
						val fresh = searchSource(source, states)
						replaceSourceResult(source, fresh)
					}
				}
			}.joinAll()
		}
	}

	fun continueSearch() {
		if (includeDisabledSources.value) {
			return
		}
		val prevJob = searchJob
		searchJob = launchLoadingJob(Dispatchers.Default) {
			includeDisabledSources.value = true
			prevJob?.join()
			val states = _selectedStates.value
			val sources = if (pinnedOnly.value) {
				emptyList()
			} else {
				sourcesRepository.getDisabledSources().toList().rankedForSweep(batch = 1)
			}
			sweptSources.addAll(sources)
			val semaphore = Semaphore(MAX_PARALLELISM)
			sources.map { source ->
				launch {
					semaphore.withPermit {
						appendResult(searchSource(source, states))
					}
				}
			}.joinAll()
			verifyBlockedInBackground()
		}
	}

	private fun doSearch() {
		val prevJob = searchJob
		searchJob = launchLoadingJob(Dispatchers.Default) {
			prevJob?.cancelAndJoin()
			val states = _selectedStates.value
			appendResult(searchHistory())
			appendResult(searchFavorites())
			appendResult(searchLocal())
			val sources = getPresetSourcesOrDefault().rankedForSweep(batch = 0)
			sweptSources.addAll(sources)
			val semaphore = Semaphore(MAX_PARALLELISM)
			sources.map { source ->
				launch {
					semaphore.withPermit {
						appendResult(searchSource(source, states))
					}
				}
			}.joinAll()
			verifyBlockedInBackground()
		}
	}

	fun onVerificationStarted(exception: CloudFlareProtectedException) {
		openedVerification = exception.source
	}

	fun onVerificationFinished(isPassed: Boolean) {
		val source = openedVerification ?: return
		openedVerification = null
		if (isPassed) {
			_waitingForReader.update { list -> list.filterNot { it.source == source } }
		}
		// Asked even when the window was closed by hand: the site may have let the reader in without the window
		// noticing. A source that is still blocked stays in the line of the sources to verify.
		launchJob(Dispatchers.Default) { searchAgain(source) }
	}

	// impl

	/** Once the search is over, so that it is not slowed down: the sources that pass join the results one by one. */
	private fun verifyBlockedInBackground() {
		val previous = verificationJob
		verificationJob = launchJob(Dispatchers.Default) {
			previous?.cancelAndJoin()
			for (exception in blocked.values.toList()) {
				if (backgroundVerifier.verify(exception)) {
					searchAgain(exception.source)
				} else {
					waitForReader(exception)
				}
			}
		}
	}

	private suspend fun searchAgain(source: MangaSource) {
		replaceSourceResult(source, searchSource(source))
		val exception = blocked[source.name]
		if (exception != null) {
			waitForReader(exception)
		} else {
			_waitingForReader.update { list -> list.filterNot { it.source == source } }
		}
	}

	private fun waitForReader(exception: CloudFlareProtectedException) {
		_waitingForReader.update { list -> list.filterNot { it.source == exception.source } + exception }
	}

	private suspend fun searchSource(
		source: MangaSource,
		states: Set<MangaState> = _selectedStates.value,
	): SearchResultsListModel? = runCatchingCancellable {
		val searchHelper = searchHelperFactory.create(source)
		searchHelper(query, kind, states)
	}.fold(
		onSuccess = { result ->
			blocked.remove(source.name)
			// 0.2.8: with adult content hidden, an adult title is left out of the results as everywhere else
			val manga = result?.manga?.let { found ->
				if (settings.isNsfwContentDisabled) found.filterNot { it.isNsfw() } else found
			}
			if (result == null || manga.isNullOrEmpty()) {
				null
			} else {
				val list = mangaListMapper.toListModelList(
					manga = manga,
					mode = ListMode.GRID,
				)
				SearchResultsListModel(
					titleResId = 0,
					source = source,
					list = list,
					error = null,
					listFilter = result.listFilter,
					sortOrder = result.sortOrder,
					isHot = displayRanks[source.name]?.isHot == true,
				)
			}
		},
		onFailure = { error ->
			// 0.2.8: a source that fails (Cloudflare, captcha, site down) is left out of the results
			error.printStackTraceDebug()
			(error.findCloudFlareException() as? CloudFlareProtectedException)?.let { blocked[source.name] = it }
			null
		},
	)

	private suspend fun searchHistory(): SearchResultsListModel? = runCatchingCancellable {
		historyRepository.search(query, kind, Int.MAX_VALUE)
	}.fold(
		onSuccess = { result ->
			if (result.isNotEmpty()) {
				SearchResultsListModel(
					titleResId = R.string.history,
					source = UnknownMangaSource,
					list = mangaListMapper.toListModelList(manga = result, mode = ListMode.GRID),
					error = null,
					listFilter = null,
					sortOrder = null,
				)
			} else {
				null
			}
		},
		onFailure = { error ->
			SearchResultsListModel(
				titleResId = R.string.history,
				source = UnknownMangaSource,
				list = emptyList(),
				error = error,
				listFilter = null,
				sortOrder = null,
			)
		},
	)

	private suspend fun searchFavorites(): SearchResultsListModel? = runCatchingCancellable {
		favouritesRepository.search(query, kind, Int.MAX_VALUE)
	}.fold(
		onSuccess = { result ->
			if (result.isNotEmpty()) {
				SearchResultsListModel(
					titleResId = R.string.favourites,
					source = UnknownMangaSource,
					list = mangaListMapper.toListModelList(
						manga = result,
						mode = ListMode.GRID,
						flags = MangaListMapper.NO_FAVORITE,
					),
					error = null,
					listFilter = null,
					sortOrder = null,
				)
			} else {
				null
			}
		},
		onFailure = { error ->
			SearchResultsListModel(
				titleResId = R.string.favourites,
				source = UnknownMangaSource,
				list = emptyList(),
				error = error,
				listFilter = null,
				sortOrder = null,
			)
		},
	)

	private suspend fun searchLocal(): SearchResultsListModel? = runCatchingCancellable {
		searchHelperFactory.create(LocalMangaSource).invoke(query, kind)
	}.fold(
		onSuccess = { result ->
			if (!result?.manga.isNullOrEmpty()) {
				SearchResultsListModel(
					titleResId = 0,
					source = LocalMangaSource,
					list = mangaListMapper.toListModelList(
						manga = result.manga,
						mode = ListMode.GRID,
						flags = MangaListMapper.NO_SAVED,
					),
					error = null,
					listFilter = result.listFilter,
					sortOrder = result.sortOrder,
				)
			} else {
				null
			}
		},
		onFailure = { error ->
			SearchResultsListModel(
				titleResId = 0,
				source = LocalMangaSource,
				list = emptyList(),
				error = error,
				listFilter = null,
				sortOrder = null,
			)
		},
	)

	private fun appendResult(item: SearchResultsListModel?) {
		if (item != null) {
			results.append(item)
		}
	}

	private fun replaceSourceResult(source: MangaSource, item: SearchResultsListModel?) {
		results.update { current ->
			val without = current.filterNot { it.titleResId == 0 && it.source == source }
			if (item != null) without + item else without
		}
	}

	private fun MangaSource.priority(pins: Set<String>): Int = DiscoverCatalogSnapshot.score(
		getLocale()?.language, settings.discoverPrimaryLanguage, name in pins || (this as? MangaSourceInfo)?.isPinned == true,
	)

	/**
	 * Orders a sweep so the sources most likely to answer are asked first.
	 *
	 * The semaphore below already serialises work in list order, so ordering the list *is* the
	 * scheduling - no queue rewrite needed. Results therefore surface best-source-first instead of
	 * in whatever order the source table happened to return.
	 *
	 * [SourceRanker.RankingSnapshot.order] also reserves a slot for an under-sampled source, which is
	 * what stops a newly added source from never being queried and therefore never earning a score.
	 *
	 * Falls back to the previous locale heuristic if the community database cannot be read.
	 */
	private suspend fun List<MangaSource>.rankedForSweep(batch: Int): List<MangaSource> {
		if (isEmpty()) return this
		val pins = runCatchingCancellable { sourcesRepository.getPinnedSources().map { it.name }.toSet() }.getOrDefault(emptySet())
		val snapshot = runCatchingCancellable { sourceRanker.snapshot() }.getOrNull()
		if (snapshot == null) {
			forEach { displayRanks[it.name] = DisplayRank(batch, false, 0.0, it.priority(pins)) }
			return sortedByDescending { it.priority(pins) }
		}
		val ranked = snapshot.order(
			sources = this,
			affinityOf = { source -> source.priority(pins) / MAX_LOCALE_PRIORITY },
		)
		ranked.forEach { displayRanks[it.source.name] = DisplayRank(batch, it.isHot, it.composite, it.source.priority(pins)) }
		return ranked.map { it.source }.sortedByDescending { it.priority(pins) }
	}

	/**
	 * History, favourites and local results keep their place at the top. Source results follow by
	 * rank: popular sources first, then best score. Deliberately not the sweep order, which puts a
	 * random under-sampled source near the front to let it earn a score - right for querying, wrong
	 * for what the user reads first.
	 *
	 * The sort is stable, so anything without a rank (the ranker was unavailable) keeps arrival order.
	 */
	private fun List<SearchResultsListModel>.sortedForDisplay(): List<SearchResultsListModel> = sortedWith(
		compareBy<SearchResultsListModel> { displayRanks[it.source.name]?.batch ?: -1 }
			.thenByDescending { displayRanks[it.source.name]?.priority ?: 0 }
			.thenByDescending { displayRanks[it.source.name]?.isHot == true }
			.thenByDescending { displayRanks[it.source.name]?.composite ?: 0.0 },
	)

	private data class DisplayRank(
		/** 0 for the user's own sources, 1 for the "search disabled sources" follow-up, which stays below. */
		val batch: Int,
		val isHot: Boolean,
		val composite: Double,
		val priority: Int = 0,
	)

	private suspend fun getPresetSourcesOrDefault(): List<MangaSource> {
		val presetId = settings.activeSourcePresetId
		if (presetId != 0L) {
			val preset = presetsRepository.getById(presetId)
			if (preset != null) {
				if (preset.sources.isEmpty()) return emptyList()
				val skipNsfw = settings.isNsfwContentDisabled
				return sourcesRepository.getPresetSources(preset).filter { !pinnedOnly.value || it.isPinned }
			}
		}
		return if (pinnedOnly.value) {
			sourcesRepository.getEnabledSources().filter { (it as? MangaSourceInfo)?.isPinned == true }
		} else {
			sourcesRepository.getEnabledSources()
		}
	}

	companion object {

		/**
		 * The rows of every source made into one grid, as the recommendations show them: the titles closest to
		 * the query first, then one from each source in turn, best ranked source first. A title found twice
		 * (in the history and on its source, say) is shown once.
		 *
		 * Some sites answer any search with their latest titles. When other sources found titles that match,
		 * a source none of whose titles matches is left out; when nothing matches anywhere (a title known
		 * under another name, say), everything is kept.
		 */
		internal fun flattenForGrid(rows: List<SearchResultsListModel>, query: String): List<MangaListModel> {
			val needle = normalizeForSearch(query)
			val words = needle.split(' ').filter { it.isNotEmpty() }
			val entries = ArrayList<GridEntry>()
			rows.forEachIndexed { rowIndex, row ->
				val own = if (row.titleResId != 0 || row.source == LocalMangaSource) 1 else 0
				row.list.forEachIndexed { position, item ->
					entries += GridEntry(item, relevance(item.manga, needle, words), own, position, rowIndex)
				}
			}
			val matchingRows = entries.filter { it.score > 0 }.mapTo(HashSet()) { it.row }
			if (matchingRows.isNotEmpty()) {
				entries.retainAll { it.own == 1 || it.row in matchingRows }
			}
			val seen = HashSet<Long>()
			return entries.sortedWith(
				compareByDescending<GridEntry> { it.score }
					.thenByDescending { it.own }
					.thenBy { it.position }
					.thenBy { it.row },
			).mapNotNull { entry -> entry.item.takeIf { seen.add(it.id) } }
		}

		private class GridEntry(val item: MangaListModel, val score: Int, val own: Int, val position: Int, val row: Int)

		/** 3: a title is the query; 2: a title holds it; 1: a title holds each of its words; 0: none of these. */
		internal fun relevance(manga: Manga, needle: String, words: List<String>): Int {
			if (needle.isEmpty()) return 0
			var best = 0
			for (title in sequenceOf(manga.title) + manga.altTitles.asSequence()) {
				val t = normalizeForSearch(title)
				val score = when {
					t == needle -> 3
					t.contains(needle) -> 2
					words.isNotEmpty() && words.all { t.contains(it) } -> 1
					else -> 0
				}
				if (score > best) best = score
				if (best == 3) break
			}
			return best
		}

		private val MARKS = Regex("\\p{M}+")
		private val SEPARATORS = Regex("[^\\p{L}\\p{N}]+")

		internal fun normalizeForSearch(text: String): String = java.text.Normalizer
			.normalize(text, java.text.Normalizer.Form.NFD)
			.replace(MARKS, "")
			.lowercase(Locale.ROOT)
			.replace(SEPARATORS, " ")
			.trim()

		val FILTERABLE_STATES: List<MangaState> = listOf(
			MangaState.ONGOING,
			MangaState.FINISHED,
			MangaState.PAUSED,
			MangaState.ABANDONED,
			MangaState.UPCOMING,
		)

		internal fun filterResultsByStates(
			rows: List<SearchResultsListModel>,
			states: Set<MangaState>,
		): List<SearchResultsListModel> {
			if (states.isEmpty()) return rows
			return rows.mapNotNull { row ->
				if (row.error != null && row.list.isEmpty()) {
					return@mapNotNull null
				}
				val serverApplied = row.listFilter?.states.orEmpty()
				val isServerFiltered = serverApplied.isNotEmpty() && serverApplied == states
				val filteredItems = row.list.filter { item ->
					val st = item.manga.state
					if (isServerFiltered) {
						st == null || st in states
					} else {
						st in states
					}
				}
				if (filteredItems.isEmpty()) null else row.copy(list = filteredItems)
			}
		}
	}
}
