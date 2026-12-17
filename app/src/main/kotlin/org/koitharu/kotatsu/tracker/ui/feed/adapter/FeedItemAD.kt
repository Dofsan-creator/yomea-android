package org.koitharu.kotatsu.tracker.ui.feed.adapter

import android.view.View
import android.text.format.DateUtils
import androidx.core.view.isVisible
import com.hannesdorfmann.adapterdelegates4.dsl.adapterDelegateViewBinding
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.model.getTitle
import org.koitharu.kotatsu.core.ui.list.OnListItemClickListener
import org.koitharu.kotatsu.core.util.ext.getQuantityStringSafe
import org.koitharu.kotatsu.databinding.ItemFeedBinding
import org.koitharu.kotatsu.list.ui.model.ListModel
import org.koitharu.kotatsu.tracker.ui.feed.model.FeedItem

fun feedItemAD(
	clickListener: OnListItemClickListener<FeedItem>,
	onSeen: (FeedItem) -> Unit,
	onRead: (FeedItem, View) -> Unit,
	onDownload: (FeedItem, View) -> Unit,
) = adapterDelegateViewBinding<FeedItem, ListModel, ItemFeedBinding>(
	{ inflater, parent -> ItemFeedBinding.inflate(inflater, parent, false) },
) {
	binding.root.setOnClickListener { clickListener.onItemClick(item, it) }
	binding.feedRead.setOnClickListener { onRead(item, it) }
	binding.feedDownload.setOnClickListener { onDownload(item, it) }
	binding.feedSeen.setOnClickListener { onSeen(item) }
	bind {
		binding.imageViewCover.setImageAsync(item.imageUrl, item.manga.source)
		binding.textViewTitle.text = item.title
		binding.textViewSummary.text = context.resources.getQuantityStringSafe(R.plurals.new_chapters, item.count, item.count)
		binding.feedChapterNames.text = item.chapterNames.take(3).joinToString(" · ")
		binding.feedChapterNames.isVisible = item.chapterNames.isNotEmpty()
		val sourceTitle = item.manga.source.getTitle(context)
		binding.feedSource.text = if (item.detectedAtMillis > 0L) context.getString(
			R.string.yomea_feed_source_date,
			sourceTitle,
			DateUtils.formatDateTime(context, item.detectedAtMillis, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME),
		) else sourceTitle
		binding.feedStatus.setText(if (item.isNew) R.string.yomea_feed_new else R.string.yomea_feed_seen)
		binding.feedSeen.setText(if (item.isNew) R.string.yomea_feed_mark_seen else R.string.yomea_feed_mark_unseen)
		binding.root.strokeColor = context.getColor(if (item.isNew) R.color.yomea_primary else R.color.yomea_rim)
	}
}
