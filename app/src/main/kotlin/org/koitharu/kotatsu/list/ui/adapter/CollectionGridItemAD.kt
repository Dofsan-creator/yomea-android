package org.koitharu.kotatsu.list.ui.adapter

import androidx.core.view.isVisible
import com.hannesdorfmann.adapterdelegates4.dsl.adapterDelegateViewBinding
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.model.getTitle
import org.koitharu.kotatsu.core.ui.list.AdapterDelegateClickListenerAdapter
import org.koitharu.kotatsu.core.util.ext.setTooltipCompat
import org.koitharu.kotatsu.databinding.ItemYomeaCollectionBookBinding
import org.koitharu.kotatsu.list.ui.ListModelDiffCallback.Companion.PAYLOAD_PROGRESS_CHANGED
import org.koitharu.kotatsu.list.ui.model.ListModel
import org.koitharu.kotatsu.list.ui.model.MangaGridModel
import org.koitharu.kotatsu.list.ui.size.ItemSizeResolver

/** Dedicated V3 composition: real 2:3 cover, editorial overlay, title and metadata. */
fun collectionGridItemAD(sizeResolver: ItemSizeResolver, listener: MangaListListener) =
	adapterDelegateViewBinding<MangaGridModel, ListModel, ItemYomeaCollectionBookBinding>(
		{ inflater, parent -> ItemYomeaCollectionBookBinding.inflate(inflater, parent, false) },
	) {
		AdapterDelegateClickListenerAdapter(this, listener).attach(itemView)
		sizeResolver.attachToView(itemView, null, binding.progressView)
		binding.viewScrim.isVisible = true
		binding.viewScrim.setBackgroundResource(R.drawable.yomea_collection_scrim)
		binding.textViewTitleOverlay.isVisible = true
		bind { payloads ->
			itemView.setTooltipCompat(item.getSummary(context))
			binding.textViewTitle.text = item.title
			binding.textViewTitleOverlay.text = item.title
			binding.collectionBookMeta.text = listOfNotNull(
				item.manga.tags.firstOrNull()?.title,
				item.manga.source.getTitle(context).toString(),
			).joinToString(" · ")
			binding.imageViewCover.setImageAsync(item.coverUrl, item.manga)
			binding.progressView.setProgress(item.progress, PAYLOAD_PROGRESS_CHANGED in payloads)
			binding.imageViewFavourite.isVisible = item.isFavorite
			binding.badge.number = item.counter
			binding.badge.isVisible = item.counter > 0
			with(binding.iconsView) {
				clearIcons()
				if (item.isPinned) addIcon(R.drawable.ic_pin_small)
				if (item.isSaved) addIcon(R.drawable.ic_storage)
				isVisible = iconsCount > 0
			}
		}
	}
