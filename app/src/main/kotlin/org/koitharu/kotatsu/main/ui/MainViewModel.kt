package org.koitharu.kotatsu.main.ui

import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import org.koitharu.kotatsu.core.model.isNsfw
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.plus
import org.koitharu.kotatsu.core.exceptions.EmptyHistoryException
import org.koitharu.kotatsu.core.github.AppUpdateRepository
import org.koitharu.kotatsu.core.github.AppUpdateAlerts
import org.koitharu.kotatsu.core.prefs.AppSettings
import org.koitharu.kotatsu.core.prefs.observeAsFlow
import org.koitharu.kotatsu.core.prefs.observeAsStateFlow
import org.koitharu.kotatsu.core.ui.BaseViewModel
import org.koitharu.kotatsu.core.util.ext.MutableEventFlow
import org.koitharu.kotatsu.core.util.ext.call
import org.koitharu.kotatsu.explore.data.MangaSourcesRepository
import org.koitharu.kotatsu.history.data.HistoryRepository
import org.koitharu.kotatsu.main.domain.ReadingResumeEnabledUseCase
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.tracker.domain.TrackingRepository
import org.koitharu.kotatsu.suggestions.domain.RecommendationFeed
import org.koitharu.kotatsu.discover.domain.DiscoverRanking
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
	private val historyRepository: HistoryRepository,
	private val appUpdateRepository: AppUpdateRepository,
	private val appUpdateAlerts: AppUpdateAlerts,
	trackingRepository: TrackingRepository,
	private val settings: AppSettings,
	readingResumeEnabledUseCase: ReadingResumeEnabledUseCase,
	private val sourcesRepository: MangaSourcesRepository,
	recommendationFeed: RecommendationFeed,
) : BaseViewModel() {

	val onOpenReader = MutableEventFlow<Manga>()
	val onFirstStart = MutableEventFlow<Unit>()

	val isResumeEnabled = readingResumeEnabledUseCase()
		.withErrorHandling()
		.stateIn(
			scope = viewModelScope + Dispatchers.Default,
			started = SharingStarted.WhileSubscribed(5000),
			initialValue = false,
		)

	private val visibility = settings.observe(
		AppSettings.KEY_INCOGNITO_MODE, AppSettings.KEY_INCOGNITO_NSFW, AppSettings.KEY_DISABLE_NSFW,
	)

	private fun mayShow(manga: Manga) = !historyRepository.shouldSkip(manga) &&
		!(settings.isNsfwContentDisabled && manga.isNsfw())

	val resumePreview = combine(isResumeEnabled, historyRepository.observeLastWithProgress(), visibility) { enabled, item, _ ->
		item?.takeIf { enabled && mayShow(it.manga) }
	}.flowOn(Dispatchers.Default).withErrorHandling()
		.shareIn(viewModelScope, SharingStarted.WhileSubscribed(5000), replay = 1)

	// Limit the Room query itself. Opening Home must not scan the full reading history.
	val homeShelf = combine(historyRepository.observeAll(6), resumePreview, visibility) { recent, current, _ ->
		recent.asSequence()
			.filter { it.id != current?.manga?.id && mayShow(it) }
			.distinctBy { it.id }
			.take(5)
			.toList()
	}.distinctUntilChanged().flowOn(Dispatchers.Default).withErrorHandling()

	val homeRecommendationsEnabled = settings.observeAsFlow(AppSettings.KEY_SUGGESTIONS) { isSuggestionsEnabled }
	val homeRecommendations = combine(recommendationFeed.observe(), visibility) { list, _ ->
		DiscoverRanking.distinctWorks(list.filter(::mayShow)).take(5)
	}.distinctUntilChanged().flowOn(Dispatchers.Default).withErrorHandling()

	val appUpdate = appUpdateRepository.observeAvailableUpdate()

	val feedCounter = trackingRepository.observeUnreadUpdatesCount()
		.withErrorHandling()
		.stateIn(viewModelScope + Dispatchers.Default, SharingStarted.Lazily, 0)

	val isBottomNavPinned = settings.observeAsFlow(
		AppSettings.KEY_NAV_PINNED,
	) {
		isNavBarPinned
	}.flowOn(Dispatchers.Default)

	val isIncognitoModeEnabled = settings.observeAsStateFlow(
		scope = viewModelScope + Dispatchers.Default,
		key = AppSettings.KEY_INCOGNITO_MODE,
		valueProducer = { isIncognitoModeEnabled },
	)

	init {
		launchJob(Dispatchers.Default) {
			if (sourcesRepository.isSetupRequired()) {
				onFirstStart.call(Unit)
			}
		}
	}

	fun refreshAppUpdate() {
		launchJob { appUpdateAlerts.check() }
	}

	fun openLastReader() {
		launchLoadingJob(Dispatchers.Default) {
			val manga = historyRepository.getLastOrNull() ?: throw EmptyHistoryException()
			onOpenReader.call(manga)
		}
	}

	fun setIncognitoMode(isEnabled: Boolean) {
		settings.isIncognitoModeEnabled = isEnabled
	}
}
