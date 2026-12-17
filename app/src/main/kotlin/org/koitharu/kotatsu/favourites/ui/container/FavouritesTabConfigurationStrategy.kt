package org.koitharu.kotatsu.favourites.ui.container

import com.google.android.material.tabs.TabLayout
import com.google.android.material.tabs.TabLayoutMediator.TabConfigurationStrategy
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.nav.AppRouter
import org.koitharu.kotatsu.core.ui.util.PopupMenuMediator

class FavouritesTabConfigurationStrategy(
	private val adapter: FavouritesContainerAdapter,
	private val viewModel: FavouritesContainerViewModel,
	private val router: AppRouter,
) : TabConfigurationStrategy {

	override fun onConfigureTab(tab: TabLayout.Tab, position: Int) {
		val item = adapter.getItem(position)
		tab.text = item.title ?: tab.view.context.getString(when (item.id) {
			FavouriteTabModel.ALL -> R.string.collection_all
			FavouriteTabModel.OFFLINE -> R.string.collection_downloaded
			else -> R.string.favourites
		})
		tab.tag = item
		if (item.id != FavouriteTabModel.ALL && item.id != FavouriteTabModel.OFFLINE) {
			PopupMenuMediator(
				FavouriteTabPopupMenuProvider(tab.view.context, router, viewModel, item.id)
			).attach(tab.view)
		}
	}
}
