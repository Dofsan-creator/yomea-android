package org.koitharu.kotatsu.favourites.ui.container

import android.os.Bundle
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.fragment.app.viewModels
import dagger.hilt.android.AndroidEntryPoint
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.util.ext.observe
import org.koitharu.kotatsu.databinding.FragmentListBinding
import org.koitharu.kotatsu.list.ui.MangaListFragment

/** Unified view. Favourite removal and file deletion remain in their respective tabs. */
@AndroidEntryPoint
class CollectionAllFragment : MangaListFragment() {
	override val viewModel by viewModels<CollectionAllViewModel>()
	override fun onCreateViewBinding(inflater: LayoutInflater, container: ViewGroup?): FragmentListBinding {
		val theme = ContextThemeWrapper(inflater.context, R.style.ThemeOverlay_Yomea_Collection)
		return FragmentListBinding.inflate(inflater.cloneInContext(theme), container, false)
	}
	override fun onViewBindingCreated(binding: FragmentListBinding, savedInstanceState: Bundle?) {
		super.onViewBindingCreated(binding, savedInstanceState)
		binding.recyclerView.isVP2BugWorkaroundEnabled = true
		viewModel.total.observe(viewLifecycleOwner) { (parentFragment as? FavouritesContainerFragment)?.refreshCollectionCount() }
	}
	fun totalCount(): Int? = viewModel.total.value
	fun sort(reverse: Boolean) = viewModel.setReverse(reverse)
	override fun onScrolledToEnd() = viewModel.requestMore()
	override fun onEmptyActionClick() = viewModel.clearSearch()
}
