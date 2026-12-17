package org.koitharu.kotatsu.history.ui

import android.graphics.Typeface
import android.os.Bundle
import com.google.android.material.appbar.AppBarLayout
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.ui.FragmentContainerActivity

class HistoryActivity : FragmentContainerActivity(HistoryListFragment::class.java) {
	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)
		title = getString(R.string.yomea_history_journal)
		viewBinding.root.setBackgroundColor(getColor(R.color.yomea_background))
		viewBinding.appbar.setBackgroundColor(getColor(R.color.yomea_background))
		viewBinding.collapsingToolbarLayout?.apply {
			setExpandedTitleTypeface(Typeface.SERIF)
			setExpandedTitleColor(getColor(R.color.yomea_onSurface))
			setCollapsedTitleTextColor(getColor(R.color.yomea_onSurface))
			(layoutParams as? AppBarLayout.LayoutParams)?.let { params ->
				params.scrollFlags = AppBarLayout.LayoutParams.SCROLL_FLAG_SCROLL or AppBarLayout.LayoutParams.SCROLL_FLAG_EXIT_UNTIL_COLLAPSED
				layoutParams = params
			}
		}
	}
}
