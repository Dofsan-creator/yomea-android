package org.koitharu.kotatsu.favourites.ui.container

import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.plus
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.db.MangaDatabase
import org.koitharu.kotatsu.core.db.entity.toMangaList
import org.koitharu.kotatsu.core.parser.MangaDataRepository
import org.koitharu.kotatsu.core.prefs.AppSettings
import org.koitharu.kotatsu.core.prefs.observeAsFlow
import org.koitharu.kotatsu.list.domain.MangaListMapper
import org.koitharu.kotatsu.list.ui.MangaListViewModel
import org.koitharu.kotatsu.list.ui.model.EmptyState
import org.koitharu.kotatsu.list.ui.model.ListModel
import org.koitharu.kotatsu.list.ui.model.LoadingState
import org.koitharu.kotatsu.list.ui.model.toErrorState
import org.koitharu.kotatsu.local.data.LocalStorageChanges
import org.koitharu.kotatsu.local.data.index.LocalMangaIndex
import org.koitharu.kotatsu.local.domain.model.LocalManga
import org.koitharu.kotatsu.search.domain.ScreenSearchQuery
import org.koitharu.kotatsu.search.ui.suggestion.SearchSuggestionScope
import javax.inject.Inject

@HiltViewModel
class CollectionAllViewModel @Inject constructor(
	database: MangaDatabase,
	private val mapper: MangaListMapper,
	private val search: ScreenSearchQuery,
	private val index: LocalMangaIndex,
	settings: AppSettings,
	data: MangaDataRepository,
	@LocalStorageChanges changes: SharedFlow<LocalManga?>,
) : MangaListViewModel(settings, data, changes) {
	private val dao = database.getMangaDao()
	private val query = search.query(SearchSuggestionScope.FAVOURITES)
	private val hideNsfw = settings.observeAsFlow(AppSettings.KEY_DISABLE_NSFW) { isNsfwContentDisabled }
	private val limit = MutableStateFlow(32)
	private val reverse = MutableStateFlow(false)
	private val refresh = MutableStateFlow(0)

	override val listMode = settings.observeAsFlow(AppSettings.KEY_LIST_MODE_FAVORITES) { favoritesListMode }
		.stateIn(viewModelScope + Dispatchers.Default, SharingStarted.Eagerly, settings.favoritesListMode)

	val total: StateFlow<Int?> = combine(query, hideNsfw) { q, hide -> q to hide }
		.flatMapLatest { (q, hide) -> dao.observeCollectionCount(q, hide) }
		.map<Int, Int?> { it }
		.catch { emit(null) }
		.stateIn(viewModelScope + Dispatchers.Default, SharingStarted.WhileSubscribed(5_000), null)

	private val entries = combine(query, hideNsfw, limit, reverse, refresh) { q, hide, max, desc, _ ->
		dao.observeCollection(q, hide, desc, max)
	}.flatMapLatest { it }

	override val content: StateFlow<List<ListModel>> = combine(entries, observeListModeWithTriggers(), query) { rows, mode, q ->
		if (rows.isEmpty()) listOf(EmptyState(
			icon = R.drawable.ic_empty_favourites,
			textPrimary = if (q.isBlank()) R.string.yomea_collection_empty else R.string.nothing_found,
			textSecondary = if (q.isBlank()) R.string.yomea_collection_empty_hint else R.string.text_empty_holder_secondary_filtered,
			actionStringRes = if (q.isBlank()) 0 else R.string.reset_filter,
		)) else mapper.toListModelList(rows.toMangaList(), mode)
	}.catch { emit(listOf(it.toErrorState(canRetry = true))) }
		.stateIn(viewModelScope + Dispatchers.Default, SharingStarted.WhileSubscribed(5_000), listOf(LoadingState()))

	fun requestMore() {
		val count = total.value ?: return
		if (limit.value < count && content.value.size >= limit.value) limit.value = (limit.value + 32).coerceAtMost(count)
	}

	fun setReverse(value: Boolean) { reverse.value = value; limit.value = 32 }
	fun clearSearch() = search.clear(SearchSuggestionScope.FAVOURITES)

	override fun onRefresh() {
		launchLoadingJob(Dispatchers.IO) { index.update(); refresh.value++ }
	}
	override fun onRetry() { refresh.value++ }
}
