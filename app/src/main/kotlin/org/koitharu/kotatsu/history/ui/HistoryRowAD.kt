package org.koitharu.kotatsu.history.ui

import androidx.core.view.isVisible
import com.hannesdorfmann.adapterdelegates4.dsl.adapterDelegateViewBinding
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.model.getTitle
import org.koitharu.kotatsu.core.ui.list.AdapterDelegateClickListenerAdapter
import org.koitharu.kotatsu.databinding.ItemYomeaHistoryBinding
import org.koitharu.kotatsu.list.ui.adapter.MangaListListener
import org.koitharu.kotatsu.list.ui.model.ListModel
import org.koitharu.kotatsu.list.ui.model.MangaCompactListModel
import org.koitharu.kotatsu.list.ui.model.MangaDetailedListModel
import org.koitharu.kotatsu.list.ui.model.MangaListModel

internal fun historyRowAD(listener: MangaListListener, compact: Boolean) =
	adapterDelegateViewBinding<MangaListModel, ListModel, ItemYomeaHistoryBinding>(
		viewBinding = { inflater, parent -> ItemYomeaHistoryBinding.inflate(inflater, parent, false) },
		on = { item, _, _ -> if (compact) item is MangaCompactListModel else item is MangaDetailedListModel },
	) {
		AdapterDelegateClickListenerAdapter(this, listener).attach(itemView)
		binding.historyRead.setOnClickListener { listener.onReadClick(item.toMangaWithOverride(), it) }
		bind {
			binding.historyTitle.text = item.title
			binding.historySource.text = item.source.getTitle(context)
			val position = when (val model = item) {
				is MangaCompactListModel -> model.subtitle
				is MangaDetailedListModel -> model.subtitle
				else -> null
			}
			binding.historyPosition.text = position
			binding.historyPosition.isVisible = !position.isNullOrBlank()
			binding.historyCover.setImageAsync(item.coverUrl, item.manga)
			binding.historyRead.contentDescription = context.getString(R.string._continue) + ": " + item.title
		}
	}
