package org.koitharu.kotatsu.favourites.ui.container

import android.os.Bundle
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
			(activity as? MainActivity)?.openCollectionSearch()
		}
		binding.collectionOptions.setOnClickListener {
			(activity as? MainActivity)?.showCollectionOptions(it)
		}
		actionModeDelegate.addListener(this)
		viewModel.categories.observe(viewLifecycleOwner, pagerAdapter)
		addMenuProvider(FavouritesContainerMenuProvider(router))
		viewModel.onActionDone.observeEvent(viewLifecycleOwner, ReversibleActionObserver(binding.pager))
	}

	// Called by the actual child list after it submits new data; never count adapter headers.
	fun refreshCollectionCount() {
		val binding = viewBinding ?: return
		val count = (findCurrentFragment() as? MangaListFragment)?.displayedMangaCount()
		binding.collectionCount.text = if (count == null) "" else
			resources.getQuantityString(R.plurals.collection_visible_count, count, count)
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
			collectionOptions.isEnabled = enabled
		}
	}

	private fun findCurrentFragment(): Fragment? {
		return childFragmentManager.findCurrentPagerFragment(viewBinding?.pager ?: return null)
	}
}
