package org.koitharu.kotatsu.explore.ui

import androidx.core.view.updateLayoutParams
import org.koitharu.kotatsu.core.ui.FragmentContainerActivity

/** "Source", as its own screen, for readers whose bottom bar has no room for it as a tab. */
class SourcesActivity : FragmentContainerActivity(ExploreFragment::class.java) {
	override fun onCreate(savedInstanceState: android.os.Bundle?) {
		super.onCreate(savedInstanceState)
		setTitle(org.koitharu.kotatsu.R.string.yomea_sources_title)
		// One title, in the bar: ExploreFragment leaves out its own here, and the bar takes a single row
		viewBinding.collapsingToolbarLayout?.let { layout ->
			layout.isTitleEnabled = false
			// No white band behind the title, which nothing collapses into any more
			layout.contentScrim = null
			viewBinding.appbar.setBackgroundColor(android.graphics.Color.TRANSPARENT)
			viewBinding.appbar.isLiftOnScroll = false
			layout.updateLayoutParams { height = viewBinding.toolbar.layoutParams.height }
		}
	}
}
