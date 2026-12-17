package org.koitharu.kotatsu.main.ui

import android.os.Bundle
import android.view.View
import android.widget.CompoundButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.core.widget.NestedScrollView
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.nav.router
import org.koitharu.kotatsu.core.util.ext.observe
import org.koitharu.kotatsu.image.ui.CoverImageView

/** The landing page reads the local library only. History remains a separate destination. */
class YomeaHomeFragment : Fragment(R.layout.fragment_yomea_home) {

	private val model by activityViewModels<MainViewModel>()

	override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
		super.onViewCreated(view, savedInstanceState)
		val host = requireActivity() as MainActivity
		val group = view.findViewById<View>(R.id.home_shelf_group)
		val books = view.findViewById<LinearLayout>(R.id.home_books)
		val releases = view.findViewById<TextView>(R.id.home_releases_label)
		val privacy = view.findViewById<CompoundButton>(R.id.home_private)
		val upgrade = view.findViewById<View>(R.id.home_upgrade)
		val margin = resources.getDimensionPixelSize(R.dimen.list_spacing_normal)
		ViewCompat.setOnApplyWindowInsetsListener(view) { root, insets ->
			val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
			root.updatePadding(left = bars.left, right = bars.right, bottom = bars.bottom + margin)
			insets
		}
		view.findViewById<View>(R.id.home_all).setOnClickListener { router.openHistory() }
		view.findViewById<View>(R.id.home_journal).setOnClickListener { router.openHistory() }
		view.findViewById<View>(R.id.home_rhythm).setOnClickListener { router.openStatistic() }
		view.findViewById<View>(R.id.home_releases).setOnClickListener { host.bottomNav?.selectedItemId = R.id.nav_feed }
		view.findViewById<View>(R.id.home_discover).setOnClickListener { host.bottomNav?.selectedItemId = R.id.nav_explore }
		upgrade.setOnClickListener { router.openAppUpdate() }
		model.appUpdate.observe(viewLifecycleOwner) { upgrade.isVisible = it != null }
		privacy.isSaveEnabled = false
		privacy.setOnClickListener { model.setIncognitoMode(privacy.isChecked) }
		model.isIncognitoModeEnabled.observe(viewLifecycleOwner) { privacy.isChecked = it }
		model.feedCounter.observe(viewLifecycleOwner) { count ->
			releases.text = if (count > 0) resources.getQuantityString(R.plurals.home_unseen, count, count)
			else getString(R.string.home_none)
		}
		model.homeShelf.observe(viewLifecycleOwner, Lifecycle.State.STARTED) { titles ->
			group.isVisible = titles.isNotEmpty()
			while (books.childCount > titles.size) books.removeViewAt(books.childCount - 1)
			titles.forEachIndexed { index, manga ->
				val tile = books.getChildAt(index) ?: layoutInflater.inflate(R.layout.item_home_book, books, false)
					.also { books.addView(it) }
				if (tile.tag != manga) {
					tile.tag = manga
					tile.findViewById<TextView>(R.id.home_book_title).text = manga.title
					tile.findViewById<CoverImageView>(R.id.home_cover).setImageAsync(manga.coverUrl, manga)
					tile.setOnClickListener { router.openDetails(manga) }
				}
			}
		}
	}

	fun returnToStart() {
		(view as? NestedScrollView)?.smoothScrollTo(0, 0)
		(requireActivity() as MainActivity).appBar.setExpanded(true)
	}
}
