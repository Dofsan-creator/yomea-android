package org.koitharu.kotatsu.favourites.ui.container

import org.koitharu.kotatsu.list.ui.model.ListModel

data class FavouriteTabModel(
	val id: Long,
	val title: String?,
) : ListModel {

	companion object {
		const val ALL = Long.MIN_VALUE
		const val OFFLINE = Long.MIN_VALUE + 1
	}

	override fun areItemsTheSame(other: ListModel): Boolean {
		return other is FavouriteTabModel && other.id == id
	}
}
