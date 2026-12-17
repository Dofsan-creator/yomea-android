package org.koitharu.kotatsu.tracker.ui.feed

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.combine
import android.text.format.DateUtils
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import org.koitharu.kotatsu.core.nav.ReaderIntent
import org.koitharu.kotatsu.download.ui.worker.permitsDownload
import org.koitharu.kotatsu.core.parser.MangaDataRepository
import org.koitharu.kotatsu.reader.ui.ReaderState
import org.koitharu.kotatsu.tracker.ui.feed.model.FeedItem
import org.koitharu.kotatsu.main.ui.MainActivity
import androidx.fragment.app.viewModels
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import coil3.ImageLoader
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.drop
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.exceptions.resolve.SnackbarErrorObserver
import org.koitharu.kotatsu.core.nav.router
import org.koitharu.kotatsu.core.ui.BaseFragment
import org.koitharu.kotatsu.core.ui.list.PaginationScrollListener
import org.koitharu.kotatsu.core.ui.list.RecyclerScrollKeeper
import org.koitharu.kotatsu.core.ui.util.MenuInvalidator
import org.koitharu.kotatsu.core.ui.util.RecyclerViewOwner
import org.koitharu.kotatsu.core.ui.util.ReversibleActionObserver
import org.koitharu.kotatsu.core.ui.widgets.TipView
import org.koitharu.kotatsu.core.util.ext.addMenuProvider
import org.koitharu.kotatsu.core.util.ext.consumeAll
import org.koitharu.kotatsu.core.util.ext.observe
import org.koitharu.kotatsu.core.util.ext.observeEvent
import org.koitharu.kotatsu.databinding.FragmentYomeaFeedBinding
import org.koitharu.kotatsu.list.domain.ListFilterOption
import org.koitharu.kotatsu.list.ui.adapter.MangaListListener
import org.koitharu.kotatsu.list.ui.adapter.TypedListSpacingDecoration
import org.koitharu.kotatsu.list.ui.model.ListHeader
import org.koitharu.kotatsu.list.ui.model.MangaListModel
import org.koitharu.kotatsu.list.ui.size.StaticItemSizeResolver
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.parsers.model.MangaTag
import org.koitharu.kotatsu.tracker.ui.feed.adapter.FeedAdapter
import org.koitharu.kotatsu.tracker.ui.feed.adapter.FeedItemTouchCallback
import javax.inject.Inject

@AndroidEntryPoint
class FeedFragment :
	BaseFragment<FragmentYomeaFeedBinding>(),
	PaginationScrollListener.Callback,
	RecyclerViewOwner,
	MangaListListener,
	SwipeRefreshLayout.OnRefreshListener {

	@Inject
	lateinit var coil: ImageLoader

	@Inject
	lateinit var mangaData: MangaDataRepository

	private val viewModel by viewModels<FeedViewModel>()

	override val recyclerView: RecyclerView?
		get() = viewBinding?.recyclerView

	override fun onCreateViewBinding(
		inflater: LayoutInflater,
		container: ViewGroup?,
	) = FragmentYomeaFeedBinding.inflate(inflater, container, false)

	override fun onViewBindingCreated(binding: FragmentYomeaFeedBinding, savedInstanceState: Bundle?) {
		super.onViewBindingCreated(binding, savedInstanceState)
		val sizeResolver = StaticItemSizeResolver(resources.getDimensionPixelSize(R.dimen.smaller_grid_width))
		val feedAdapter = FeedAdapter(this, sizeResolver, onSeen = { viewModel.toggleSeen(it) },
			onRead = ::openNewChapter,
			onDownload = ::confirmNewChapterDownload,
		) { item, _ ->
			viewModel.onItemClick(item)
			router.openDetails(item.toMangaWithOverride())
		}
		with(binding.recyclerView) {
			val paddingVertical = resources.getDimensionPixelSize(R.dimen.list_spacing_normal)
			setPadding(0, paddingVertical, 0, paddingVertical)
			layoutManager = LinearLayoutManager(context, RecyclerView.VERTICAL, false)
			adapter = feedAdapter
			setHasFixedSize(false)
			addOnScrollListener(PaginationScrollListener(4, this@FeedFragment))
			addItemDecoration(TypedListSpacingDecoration(context, true))
			RecyclerScrollKeeper(this).attach()
		}
		ItemTouchHelper(FeedItemTouchCallback(viewModel::removeItem))
			.attachToRecyclerView(binding.recyclerView)
		binding.swipeRefreshLayout.setOnRefreshListener(this)
		binding.feedRefresh.setOnClickListener { onRefresh() }
		binding.feedOptions.setOnClickListener { (activity as? MainActivity)?.showCollectionOptions(it) }
		binding.feedFilter.addOnButtonCheckedListener { _, id, checked -> if (checked) viewModel.setUnreadOnly(id == R.id.feed_unread) }
		viewModel.unreadOnly.observe(viewLifecycleOwner) { binding.feedFilter.check(if (it) R.id.feed_unread else R.id.feed_all) }
		val dateLabels = intArrayOf(R.string.yomea_feed_date_all, R.string.yomea_feed_date_today, R.string.yomea_feed_date_yesterday, R.string.yomea_feed_date_week, R.string.yomea_feed_date_month)
		viewModel.dateFilter.observe(viewLifecycleOwner) { filter ->
			binding.feedDateFilter.text = getString(R.string.yomea_feed_date_value, getString(dateLabels[filter.ordinal]))
		}
		binding.feedDateFilter.setOnClickListener {
			MaterialAlertDialogBuilder(requireContext())
				.setTitle(R.string.yomea_feed_date_title)
				.setSingleChoiceItems(dateLabels.map { getString(it) }.toTypedArray(), viewModel.dateFilter.value.ordinal) { dialog, which ->
					viewModel.setDateFilter(FeedDateFilter.entries[which])
					dialog.dismiss()
				}.setNegativeButton(android.R.string.cancel, null).show()
		}
		viewModel.onDownloadResult.observeEvent(viewLifecycleOwner) { message ->
			Snackbar.make(binding.recyclerView, message, Snackbar.LENGTH_LONG).show()
		}
		binding.feedMarkAll.setOnClickListener {
			MaterialAlertDialogBuilder(requireContext()).setTitle(R.string.yomea_feed_mark_all)
				.setMessage(R.string.yomea_feed_mark_all_confirm).setNegativeButton(android.R.string.cancel, null)
				.setPositiveButton(android.R.string.ok) { _, _ -> viewModel.markAllSeen() }.show()
		}
		viewModel.unreadCount.observe(viewLifecycleOwner) { count ->
			binding.feedCount.text = if (count >= 0) count.toString() else "—"
			binding.feedMarkAll.isEnabled = count > 0
		}
		combine(viewModel.lastSuccessfulCheck, viewModel.lastFailedCheck, viewModel.isRunning) { success, failure, running -> Triple(success, failure, running) }
			.observe(viewLifecycleOwner) { (success, failure, running) ->
				binding.feedRefresh.isEnabled = !running
				val latest = maxOf(success ?: 0L, failure ?: 0L)
				binding.feedLastCheck.text = when {
					running -> getString(R.string.yomea_feed_checking)
					latest <= 0L -> getString(R.string.yomea_feed_no_check)
					else -> getString(if ((failure ?: 0L) >= latest) R.string.yomea_feed_last_failed else R.string.yomea_feed_last_success,
						DateUtils.formatDateTime(requireContext(), latest, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME))
				}
			}
		addMenuProvider(FeedMenuProvider(binding.recyclerView, viewModel))

		viewModel.isHeaderEnabled.drop(1).observe(viewLifecycleOwner, MenuInvalidator(requireActivity()))
		viewModel.content.observe(viewLifecycleOwner, feedAdapter)
		viewModel.onError.observeEvent(viewLifecycleOwner, SnackbarErrorObserver(binding.recyclerView, this))
		viewModel.onActionDone.observeEvent(viewLifecycleOwner, ReversibleActionObserver(binding.recyclerView))
		viewModel.isRunning.observe(viewLifecycleOwner, this::onIsTrackerRunningChanged)
	}

	override fun onApplyWindowInsets(v: View, insets: WindowInsetsCompat): WindowInsetsCompat {
		val typeMask = WindowInsetsCompat.Type.systemBars()
		val barsInsets = insets.getInsets(typeMask)
		val paddingVertical = resources.getDimensionPixelSize(R.dimen.list_spacing_normal)
		viewBinding?.feedControls?.updatePadding(left = barsInsets.left + paddingVertical, right = barsInsets.right + paddingVertical)
		viewBinding?.recyclerView?.setPadding(
			barsInsets.left,
			paddingVertical,
			barsInsets.right,
			barsInsets.bottom + paddingVertical,
		)
		return insets.consumeAll(typeMask)
	}

	override fun onRefresh() {
		viewModel.update()
		// The spinner follows the check. That may not start for a while, without a connection say, and with nothing
		// changing yet nothing would ever take down the spinner the pull has just put up.
		requireViewBinding().swipeRefreshLayout.isRefreshing = viewModel.isRunning.value
	}

	override fun onFilterOptionClick(option: ListFilterOption) = viewModel.toggleFilterOption(option)

	override fun onRetryClick(error: Throwable) = viewModel.retryFeed()

	override fun onFilterClick(view: View?) = Unit

	override fun onEmptyActionClick() = Unit

	override fun onPrimaryButtonClick(tipView: TipView) = Unit

	override fun onSecondaryButtonClick(tipView: TipView) = Unit

	override fun onListHeaderClick(item: ListHeader, view: View) {
		router.openMangaUpdates()
	}

	private fun confirmNewChapterDownload(item: FeedItem, anchor: View) {
		if (!permitsDownload(item.manga.source.name) || item.chapterNames.isEmpty()) {
			Snackbar.make(anchor, R.string.yomea_feed_download_unavailable, Snackbar.LENGTH_LONG).show()
			return
		}
		MaterialAlertDialogBuilder(requireContext())
			.setTitle(R.string.yomea_feed_download)
			.setMessage(getString(R.string.yomea_feed_download_confirm, item.chapterNames.size, item.title))
			.setNegativeButton(android.R.string.cancel, null)
			.setPositiveButton(android.R.string.ok) { _, _ ->
				router.askForDownloadOverMeteredNetwork { allow -> viewModel.downloadNewChapters(item, allow) }
			}.show()
	}

	private fun openNewChapter(item: FeedItem, anchor: View) {
		viewLifecycleOwner.lifecycleScope.launch {
			// Logs store names, not IDs. Only use a unique cached chapter identity; otherwise open the real chapter list.
			val cached = try {
				mangaData.findMangaById(item.manga.id, withChapters = true)
			} catch (e: kotlinx.coroutines.CancellationException) {
				throw e
			} catch (_: Exception) {
				null
			}
			if (!isAdded || viewBinding == null) return@launch
			val name = item.chapterNames.singleOrNull()
			val chapter = cached?.chapters?.singleOrNull { name != null && it.name == name }
			viewModel.onItemClick(item)
			if (chapter != null && cached != null) {
					router.openReader(ReaderIntent.Builder(requireContext()).manga(cached)
					.state(ReaderState(chapterId = chapter.id, page = 0, scroll = 0)).build(), anchor)
			} else {
				router.openDetails(item.toMangaWithOverride())
			}
		}
	}

	private fun onIsTrackerRunningChanged(isRunning: Boolean) {
		viewBinding?.swipeRefreshLayout?.isRefreshing = isRunning
	}

	override fun onScrolledToEnd() {
		viewModel.requestMoreItems()
	}

	override fun onItemClick(item: MangaListModel, view: View) {
		router.openDetails(item.toMangaWithOverride())
	}

	override fun onReadClick(manga: Manga, view: View) = Unit

	override fun onTagClick(manga: Manga, tag: MangaTag, view: View) = Unit
}
