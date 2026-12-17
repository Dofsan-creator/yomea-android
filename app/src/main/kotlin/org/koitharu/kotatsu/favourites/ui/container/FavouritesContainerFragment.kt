package org.koitharu.kotatsu.favourites.ui.container

import android.os.Bundle
import android.widget.EditText
import androidx.core.view.isVisible
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import org.koitharu.kotatsu.search.domain.ScreenSearchQuery
import org.koitharu.kotatsu.search.ui.suggestion.SearchSuggestionScope
import javax.inject.Inject
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.view.ActionMode
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.tabs.TabLayoutMediator
import dagger.hilt.android.AndroidEntryPoint
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.nav.router
import org.koitharu.kotatsu.core.ui.BaseFragment
import org.koitharu.kotatsu.core.ui.util.ActionModeListener
import org.koitharu.kotatsu.core.ui.util.RecyclerViewOwner
import org.koitharu.kotatsu.core.ui.util.ReversibleActionObserver
import org.koitharu.kotatsu.core.util.ext.addMenuProvider
import org.koitharu.kotatsu.core.util.ext.findCurrentPagerFragment
import org.koitharu.kotatsu.core.util.ext.observe
import org.koitharu.kotatsu.core.util.ext.observeEvent
import org.koitharu.kotatsu.core.util.ext.recyclerView
import org.koitharu.kotatsu.core.util.ext.setTabsEnabled
import org.koitharu.kotatsu.databinding.FragmentFavouritesContainerBinding
import org.koitharu.kotatsu.list.ui.MangaListFragment
import org.koitharu.kotatsu.main.ui.MainActivity

@AndroidEntryPoint
class FavouritesContainerFragment : BaseFragment<FragmentFavouritesContainerBinding>(),
	ActionModeListener, RecyclerViewOwner {

	@Inject lateinit var screenSearch: ScreenSearchQuery
	private val viewModel: FavouritesContainerViewModel by viewModels()
	private var tabMediator: TabLayoutMediator? = null
	private val pageCallback = object : ViewPager2.OnPageChangeCallback() {
		override fun onPageSelected(position: Int) {
			refreshCollectionCount()
			viewBinding?.pager?.post {
				refreshCollectionCount()
				viewBinding?.root?.syncWithList(recyclerView)
			}
		}
	}

	override val recyclerView: RecyclerView?
		get() = (findCurrentFragment() as? RecyclerViewOwner)?.recyclerView

	override fun onCreateViewBinding(inflater: LayoutInflater, container: ViewGroup?) =
		FragmentFavouritesContainerBinding.inflate(inflater, container, false)

	override fun onViewBindingCreated(binding: FragmentFavouritesContainerBinding, savedInstanceState: Bundle?) {
		super.onViewBindingCreated(binding, savedInstanceState)
		val pagerAdapter = FavouritesContainerAdapter(this)
		binding.pager.adapter = pagerAdapter
		binding.pager.recyclerView?.isNestedScrollingEnabled = false
		tabMediator = TabLayoutMediator(
			binding.tabs, binding.pager,
			FavouritesTabConfigurationStrategy(pagerAdapter, viewModel, router),
		).also { it.attach() }
		binding.pager.registerOnPageChangeCallback(pageCallback)
		binding.collectionSearch.setOnClickListener {
			showCollectionSearch()
		}
		binding.collectionOptions.setOnClickListener {
			val current = findCurrentFragment()
			if (current is CollectionAllFragment) showAllOptions(it, current)
			else (activity as? MainActivity)?.showCollectionOptions(it)
		}
		screenSearch.query(SearchSuggestionScope.FAVOURITES).observe(viewLifecycleOwner) { query ->
			binding.collectionClearSearch.isVisible = query.isNotBlank()
			binding.collectionSearch.contentDescription = if (query.isBlank()) getString(R.string.search_manga) else getString(R.string.yomea_collection_search) + ": " + query
		}
		binding.collectionClearSearch.setOnClickListener { screenSearch.clear(SearchSuggestionScope.FAVOURITES) }
		actionModeDelegate.addListener(this)
		viewModel.categories.observe(viewLifecycleOwner, pagerAdapter)
		addMenuProvider(FavouritesContainerMenuProvider(router))
		viewModel.onActionDone.observeEvent(viewLifecycleOwner, ReversibleActionObserver(binding.pager))
	}

	// Called by the actual child list after it submits new data; never count adapter headers.
	fun refreshCollectionCount() {
		val binding = viewBinding ?: return
		val current = findCurrentFragment()
		val count = if (current is CollectionAllFragment) current.totalCount() else (current as? MangaListFragment)?.displayedMangaCount()
		binding.collectionCount.text = if (count == null) "" else resources.getQuantityString(
			if (current is CollectionAllFragment) R.plurals.yomea_collection_total else R.plurals.collection_visible_count, count, count)
	}

	private fun showCollectionSearch() {
		val context = requireContext()
		val input = EditText(context).apply {
			isSingleLine = true
			hint = getString(R.string.search_manga)
			setText(screenSearch.query(SearchSuggestionScope.FAVOURITES).value)
			setSelection(text.length)
		}
		val container = android.widget.FrameLayout(context).apply {
			val padding = (20 * resources.displayMetrics.density).toInt()
			setPadding(padding, 0, padding, 0)
			addView(input)
		}
		MaterialAlertDialogBuilder(context).setTitle(R.string.yomea_collection_search)
			.setView(container)
			.setPositiveButton(R.string.search) { _, _ -> screenSearch.set(SearchSuggestionScope.FAVOURITES, input.text.toString()) }
			.setNeutralButton(R.string.reset_filter) { _, _ -> screenSearch.clear(SearchSuggestionScope.FAVOURITES) }
			.setNegativeButton(android.R.string.cancel, null).show()
	}

	private fun showAllOptions(anchor: View, current: CollectionAllFragment) {
		val menu = androidx.appcompat.widget.PopupMenu(requireContext(), anchor)
		menu.menu.add(0, 1, 0, R.string.by_name)
		menu.menu.add(0, 2, 1, R.string.by_name_reverse)
		menu.menu.add(0, 3, 2, R.string.yomea_collection_more_options)
		menu.setOnMenuItemClickListener { item ->
			when (item.itemId) {
				1 -> current.sort(false)
				2 -> current.sort(true)
				3 -> (activity as? MainActivity)?.showCollectionOptions(anchor)
			}
			true
		}
		menu.show()
	}

	override fun onDestroyView() {
		actionModeDelegate.removeListener(this)
		viewBinding?.pager?.unregisterOnPageChangeCallback(pageCallback)
		tabMediator?.detach()
		tabMediator = null
		viewBinding?.pager?.adapter = null
		super.onDestroyView()
	}

	override fun onApplyWindowInsets(v: View, insets: WindowInsetsCompat): WindowInsetsCompat = insets

	override fun onActionModeStarted(mode: ActionMode) = setSelectionEnabled(false)

	override fun onActionModeFinished(mode: ActionMode) = setSelectionEnabled(true)

	private fun setSelectionEnabled(enabled: Boolean) {
		viewBinding?.run {
			pager.isUserInputEnabled = enabled
			tabs.setTabsEnabled(enabled)
			collectionSearch.isEnabled = enabled
			collectionClearSearch.isEnabled = enabled
			collectionOptions.isEnabled = enabled
		}
	}

	private fun findCurrentFragment(): Fragment? {
		return childFragmentManager.findCurrentPagerFragment(viewBinding?.pager ?: return null)
	}
}
