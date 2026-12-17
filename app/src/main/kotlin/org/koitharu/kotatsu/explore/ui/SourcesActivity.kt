package org.koitharu.kotatsu.explore.ui

import org.koitharu.kotatsu.core.ui.FragmentContainerActivity

/** "Source", as its own screen, for readers whose bottom bar has no room for it as a tab. */
class SourcesActivity : FragmentContainerActivity(ExploreFragment::class.java) {
	override fun onCreate(savedInstanceState: android.os.Bundle?) {
		super.onCreate(savedInstanceState)
		setTitle(org.koitharu.kotatsu.R.string.yomea_sources_title)
	}
}
