package org.koitharu.kotatsu.main.ui

import android.os.Bundle
import android.view.View
import android.widget.CompoundButton
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.ProgressBar
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.core.widget.NestedScrollView
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.model.getTitle
import org.koitharu.kotatsu.core.nav.router
import org.koitharu.kotatsu.core.util.ext.observe
import org.koitharu.kotatsu.image.ui.CoverImageView

/** Amethyst home owns its scroll, hero, library shelf and reading timeline on phones and tablets. */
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
		for (id in listOf(R.id.home_heading, R.id.home_shelf_title, R.id.home_feed_title, R.id.home_recommendations_title)) {
			ViewCompat.setAccessibilityHeading(view.findViewById(id), true)
		}
		view.findViewById<View>(R.id.home_donate).setOnClickListener { router.openDonations() }
		view.findViewById<View>(R.id.home_downloads).setOnClickListener { router.openDownloads() }
		view.findViewById<View>(R.id.home_profile).setOnClickListener { AmethystSheet.open(host, true) }
		view.findViewById<View>(R.id.home_all).setOnClickListener { router.openHistory() }
		view.findViewById<View>(R.id.home_journal).setOnClickListener { router.openHistory() }
		view.findViewById<View>(R.id.home_rhythm).setOnClickListener { router.openStatistic() }
		view.findViewById<View>(R.id.home_releases).setOnClickListener { host.openHomeDestination(R.id.nav_feed) }
		view.findViewById<View>(R.id.home_discover).setOnClickListener { host.openHomeDestination(R.id.nav_explore) }
		view.findViewById<View>(R.id.home_empty_browse).setOnClickListener { host.openHomeDestination(R.id.nav_explore) }
		view.findViewById<View>(R.id.home_empty_import).setOnClickListener { host.chooseBackup() }
		upgrade.setOnClickListener { router.openAppUpdate() }
		model.appUpdate.observe(viewLifecycleOwner) { upgrade.isVisible = it != null }
		privacy.isSaveEnabled = false
		privacy.setOnClickListener { model.setIncognitoMode(privacy.isChecked) }
		model.isIncognitoModeEnabled.observe(viewLifecycleOwner) { privacy.isChecked = it }
		model.feedCounter.observe(viewLifecycleOwner) { count ->
			releases.text = if (count > 0) resources.getQuantityString(R.plurals.home_unseen, count, count)
			else getString(R.string.home_none)
		}

		val hero = view.findViewById<View>(R.id.yomea_card)
		val empty = view.findViewById<View>(R.id.home_empty)
		val loading = view.findViewById<View>(R.id.home_loading)
		val title = view.findViewById<TextView>(R.id.yomea_current_book)
		val position = view.findViewById<TextView>(R.id.yomea_position)
		val cover = view.findViewById<CoverImageView>(R.id.yomea_current_cover)
		val progress = view.findViewById<ProgressBar>(R.id.yomea_read_progress)
		val resume = view.findViewById<View>(R.id.yomea_resume)
		model.resumePreview.observe(viewLifecycleOwner, Lifecycle.State.STARTED) { item ->
			loading.isVisible = false
			hero.isVisible = item != null
			empty.isVisible = item == null
			hero.setOnClickListener { item?.let { router.openDetails(it.manga) } }
			resume.setOnClickListener { item?.let { router.openReader(it.manga) } }
			resume.isEnabled = item != null
			if (item != null) {
				title.text = item.manga.title
				val key = item.manga.id to item.manga.coverUrl
				if (cover.tag != key) {
					cover.tag = key
					cover.setImageAsync(item.manga.coverUrl, item.manga)
				}
				val fraction = item.history.percent.takeIf { it.isFinite() && it >= 0f }
				progress.isVisible = fraction != null
				progress.progress = ((fraction ?: 0f).coerceIn(0f, 1f) * 100).toInt()
				position.text = if (fraction != null) getString(R.string.yomea_home_position, (item.history.page + 1).coerceAtLeast(1), progress.progress)
					else getString(R.string.yomea_home_page, (item.history.page + 1).coerceAtLeast(1))
			} else {
				// Do not retain a previous private cover in a hidden view.
				cover.tag = null
				cover.setImageAsync(null, null)
				title.text = null
				position.text = null
				progress.progress = 0
			}
		}
		val recommendationGroup = view.findViewById<View>(R.id.home_recommendations_group)
		val recommendations = view.findViewById<LinearLayout>(R.id.home_recommendations_books)
		val recommendationsEmpty = view.findViewById<View>(R.id.home_recommendations_empty)
		view.findViewById<View>(R.id.home_recommendations_all).setOnClickListener { router.openSuggestions() }
		model.homeRecommendationsEnabled.observe(viewLifecycleOwner, Lifecycle.State.STARTED) { enabled ->
			recommendationGroup.isVisible = enabled
		}
		model.homeRecommendations.observe(viewLifecycleOwner, Lifecycle.State.STARTED) { titles ->
			val config = resources.configuration
			val columns = HomeShelfLayout.columns(config.screenWidthDp, config.fontScale)
			val preview = titles.take(columns)
			recommendationsEmpty.isVisible = preview.isEmpty()
			HomeShelfLayout.populate(recommendations, layoutInflater, preview.size, columns) { tile, index ->
				val manga = preview[index]
				tile.findViewById<TextView>(R.id.home_book_title).text = manga.title
				tile.findViewById<TextView>(R.id.home_book_overlay).text = manga.title
				tile.findViewById<TextView>(R.id.home_book_meta).text = manga.source.getTitle(tile.context)
				tile.findViewById<CoverImageView>(R.id.home_cover).setImageAsync(manga.coverUrl, manga)
				tile.setOnClickListener { router.openDetails(manga) }
			}
		}
		model.homeShelf.observe(viewLifecycleOwner, Lifecycle.State.STARTED) { titles ->
			group.isVisible = titles.isNotEmpty()
			val config = resources.configuration
			val columns = HomeShelfLayout.columns(config.screenWidthDp, config.fontScale)
			HomeShelfLayout.populate(books, layoutInflater, titles.size, columns) { tile, index ->
				val manga = titles[index]
				tile.findViewById<TextView>(R.id.home_book_title).text = manga.title
				tile.findViewById<TextView>(R.id.home_book_overlay).text = manga.title
				tile.findViewById<TextView>(R.id.home_book_meta).text = manga.source.getTitle(tile.context)
				tile.findViewById<CoverImageView>(R.id.home_cover).setImageAsync(manga.coverUrl, manga)
				tile.setOnClickListener { router.openDetails(manga) }
			}
		}
	}

	fun returnToStart() {
		(view as? NestedScrollView)?.smoothScrollTo(0, 0)
		(requireActivity() as MainActivity).appBar.setExpanded(true)
	}
}
