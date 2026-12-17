package org.koitharu.kotatsu.tracker.ui.feed

import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.plus
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.parser.MangaRepository
import org.koitharu.kotatsu.download.ui.worker.DownloadTask
import org.koitharu.kotatsu.download.ui.worker.DownloadWorker
import org.koitharu.kotatsu.download.ui.worker.permitsDownload
import org.koitharu.kotatsu.core.prefs.AppSettings
import org.koitharu.kotatsu.core.prefs.ListMode
import org.koitharu.kotatsu.core.prefs.observeAsFlow
import org.koitharu.kotatsu.core.prefs.observeAsStateFlow
import org.koitharu.kotatsu.core.ui.BaseViewModel
import org.koitharu.kotatsu.core.ui.model.DateTimeAgo
import org.koitharu.kotatsu.core.ui.util.ReversibleAction
import org.koitharu.kotatsu.core.util.ext.MutableEventFlow
import org.koitharu.kotatsu.core.util.ext.call
import org.koitharu.kotatsu.list.domain.ListFilterOption
import org.koitharu.kotatsu.list.domain.MangaListMapper
import org.koitharu.kotatsu.list.domain.QuickFilterListener
import org.koitharu.kotatsu.list.ui.model.EmptyState
import org.koitharu.kotatsu.list.ui.model.ListHeader
import org.koitharu.kotatsu.list.ui.model.ListModel
import org.koitharu.kotatsu.list.ui.model.LoadingState
import org.koitharu.kotatsu.list.ui.model.toErrorState
import org.koitharu.kotatsu.tracker.domain.TrackingRepository
import org.koitharu.kotatsu.tracker.domain.UpdatesListQuickFilter
import org.koitharu.kotatsu.tracker.domain.model.TrackingLogItem
import org.koitharu.kotatsu.tracker.ui.feed.model.FeedItem
import org.koitharu.kotatsu.tracker.ui.feed.model.UpdatedMangaHeader
import org.koitharu.kotatsu.tracker.work.TrackWorker
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject

private const val PAGE_SIZE = 20

@HiltViewModel
class FeedViewModel @Inject constructor(
	private val settings: AppSettings,
	private val repository: TrackingRepository,
	private val scheduler: TrackWorker.Scheduler,
	private val mangaListMapper: MangaListMapper,
	private val quickFilter: UpdatesListQuickFilter,
	private val mangaRepositoryFactory: MangaRepository.Factory,
	private val downloadScheduler: DownloadWorker.Scheduler,
) : BaseViewModel(), QuickFilterListener by quickFilter {

	private val limit = MutableStateFlow(PAGE_SIZE)
	private val isReady = AtomicBoolean(false)
	private val retryGeneration = MutableStateFlow(0)
	val unreadOnly = MutableStateFlow(false)
	val dateFilter = MutableStateFlow(FeedDateFilter.ALL)
	private val downloadPending = AtomicBoolean(false)
	val onDownloadResult = MutableEventFlow<Int>()
	val unreadCount = repository.observeUnreadUpdatesCount().catch { emit(-1) }
		.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), -1)
	val lastSuccessfulCheck = repository.observeLastSuccessfulCheck().catch { emit(null) }
	val lastFailedCheck = repository.observeLastFailedCheck().catch { emit(null) }

	fun setUnreadOnly(value: Boolean) {
		if (unreadOnly.value == value) return
		limit.value = PAGE_SIZE
		unreadOnly.value = value
	}

	fun setDateFilter(value: FeedDateFilter) {
		if (dateFilter.value == value) return
		limit.value = PAGE_SIZE
		isReady.set(false)
		dateFilter.value = value
	}

	fun downloadNewChapters(item: FeedItem, allowMetered: Boolean) {
		if (!downloadPending.compareAndSet(false, true)) return
		launchLoadingJob(Dispatchers.Default) {
			try {
				if (!permitsDownload(item.manga.source.name) || item.chapterNames.isEmpty()) {
					onDownloadResult.call(R.string.yomea_feed_download_unavailable)
					return@launchLoadingJob
				}
				val manga = mangaRepositoryFactory.create(item.manga.source).getDetails(item.manga)
				val ids = resolveFeedChapterIds(item.chapterNames, manga.chapters.orEmpty().map { it.name to it.id })
				if (manga.id != item.manga.id || manga.source.name != item.manga.source.name || ids == null || ids.isEmpty()) {
					onDownloadResult.call(R.string.yomea_feed_download_unavailable)
					return@launchLoadingJob
				}
				downloadScheduler.schedule(listOf(manga to DownloadTask(
					mangaId = manga.id,
					isPaused = false,
					isSilent = false,
					chaptersIds = ids.toLongArray(),
					destination = null,
					format = settings.preferredDownloadFormat,
					allowMeteredNetwork = allowMetered,
				)))
				onDownloadResult.call(R.string.download_started)
			} finally {
				downloadPending.set(false)
			}
		}
	}

	fun markAllSeen() = launchLoadingJob(Dispatchers.Default) { repository.markAllLogsRead() }
	fun toggleSeen(item: FeedItem) = launchJob(Dispatchers.Default) { repository.setLogUnread(item.id, !item.isNew) }

	val isRunning = scheduler.observeIsRunning()
		.catch { emit(false) }
		.stateIn(viewModelScope + Dispatchers.Default, SharingStarted.Lazily, false)

	val isHeaderEnabled = settings.observeAsStateFlow(
		scope = viewModelScope + Dispatchers.Default,
		key = AppSettings.KEY_FEED_HEADER,
		valueProducer = { isFeedHeaderVisible },
	)

	val onActionDone = MutableEventFlow<ReversibleAction>()

	@Suppress("USELESS_CAST")
	val content = retryGeneration.flatMapLatest { combine(
		observeHeader(),
		quickFilter.appliedOptions,
		combine(limit, quickFilter.appliedOptions.combineWithSettings(), unreadOnly, dateFilter) { count, filters, unread, date ->
			val zone = ZoneId.systemDefault()
			val bounds = date.bounds(LocalDate.now(zone), zone)
			repository.observeTrackingLog(count, filters, unread, bounds?.first, bounds?.second)
		}.flatMapLatest { it },
	) { header, filters, list ->
		val result = ArrayList<ListModel>((list.size * 1.4).toInt().coerceAtLeast(3))
		quickFilter.filterItem(filters)?.let(result::add)
		if (header != null) {
			result += header
		}
		if (list.isEmpty()) {
			result += EmptyState(
				icon = R.drawable.ic_empty_feed,
				textPrimary = R.string.text_empty_holder_primary,
				textSecondary = if (dateFilter.value != FeedDateFilter.ALL) R.string.yomea_feed_date_empty else if (unreadOnly.value) R.string.yomea_feed_no_unread else R.string.text_feed_holder,
				actionStringRes = 0,
			)
		} else {
			isReady.set(true)
			list.mapListTo(result)
		}
		result as List<ListModel>
	}.catch { e ->
		emit(listOf(e.toErrorState(canRetry = true)))
	} }.stateIn(viewModelScope + Dispatchers.Default, SharingStarted.Eagerly, listOf(LoadingState()))

	init {
		launchJob(Dispatchers.Default) {
			repository.gc()
		}
	}

	fun clearFeed(clearCounters: Boolean) {
		launchLoadingJob(Dispatchers.Default) {
			repository.clearLogs()
			if (clearCounters) {
				repository.clearCounters()
			}
			onActionDone.call(ReversibleAction(R.string.updates_feed_cleared, null))
		}
	}

	fun requestMoreItems() {
		if (isReady.compareAndSet(true, false)) {
			limit.value += PAGE_SIZE
		}
	}

	fun retryFeed() { retryGeneration.value += 1 }

	fun update() {
		retryFeed()
		scheduler.startNow()
	}

	fun setHeaderEnabled(value: Boolean) {
		settings.isFeedHeaderVisible = value
	}

	fun removeItem(item: FeedItem) {
		launchJob(Dispatchers.Default) {
			val removed = repository.removeLog(item.id) ?: return@launchJob
			onActionDone.call(
				ReversibleAction(R.string.update_removed) {
					repository.restoreLog(removed)
				},
			)
		}
	}

	fun onItemClick(item: FeedItem) {
		launchJob(Dispatchers.Default, CoroutineStart.ATOMIC) {
			repository.markAsRead(item.id)
		}
	}

	private suspend fun List<TrackingLogItem>.mapListTo(destination: MutableList<ListModel>) {
		val zone = ZoneId.systemDefault()
		val today = LocalDate.now(zone)
		var prevDate: LocalDate? = null
		for (item in this) {
			val date = item.createdAt.atZone(zone).toLocalDate()
			if (prevDate != date) {
				destination += ListHeader(when (date) {
					today -> DateTimeAgo.Today
					today.minusDays(1) -> DateTimeAgo.Yesterday
					else -> DateTimeAgo.Absolute(date)
				})
			}
			prevDate = date
			destination += mangaListMapper.toFeedItem(item)
		}
	}

	private fun observeHeader() = combine(isHeaderEnabled, dateFilter) { enabled, date -> enabled && date == FeedDateFilter.ALL }.flatMapLatest { hasHeader ->
		if (hasHeader) {
			quickFilter.appliedOptions.combineWithSettings().flatMapLatest {
				repository.observeUpdatedManga(10, it)
			}.map { mangaList ->
				if (mangaList.isEmpty()) {
					null
				} else {
					UpdatedMangaHeader(
						mangaList.map { mangaListMapper.toListModel(it.manga, ListMode.GRID) },
					)
				}
			}
		} else {
			flowOf(null)
		}
	}

	private fun Flow<Set<ListFilterOption>>.combineWithSettings(): Flow<Set<ListFilterOption>> = combine(
		settings.observeAsFlow(AppSettings.KEY_DISABLE_NSFW) { isNsfwContentDisabled },
	) { filters, skipNsfw ->
		if (skipNsfw) {
			filters + ListFilterOption.SFW
		} else {
			filters
		}
	}
}
