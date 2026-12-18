package org.koitharu.kotatsu.main

import android.content.res.Configuration
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.View
import android.widget.TextView
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.main.ui.HomeShelfLayout

class YomeaAppearanceTest {
	@Test fun smallScreenDay() = verify(Configuration.UI_MODE_NIGHT_NO, 320, 1f)
	@Test fun tabletPortrait() = verify(Configuration.UI_MODE_NIGHT_YES, 768, 1f)
	@Test fun standardDay() = verify(Configuration.UI_MODE_NIGHT_NO, 390, 1f)
	@Test fun nightLargeText() = verify(Configuration.UI_MODE_NIGHT_YES, 360, 1.3f)

	private fun verify(night: Int, widthDp: Int, scale: Float) {
		val instrumentation = InstrumentationRegistry.getInstrumentation()
		val base = instrumentation.targetContext
		val config = Configuration(base.resources.configuration).apply {
			uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or night
			fontScale = scale
			screenWidthDp = widthDp
			orientation = Configuration.ORIENTATION_PORTRAIT
		}
		val context = ContextThemeWrapper(base.createConfigurationContext(config), R.style.Theme_Kotatsu)
		val task = java.util.concurrent.FutureTask<Unit> {
			context.theme.applyStyle(R.style.ThemeOverlay_Kotatsu_Yomea, true)
			check(context.getString(R.string.yomea_theme_name) == "Yomea")
			check(!context.getString(R.string.amethyst_import).contains("Redo", ignoreCase = true))
			check(context.getString(R.string.amethyst_save).isNotBlank())
			val density = context.resources.displayMetrics.density
			// Layout metrics only. Keep the network image loader and Activity injection out of this test.
			val inflater = LayoutInflater.from(context).cloneInContext(context)
			inflater.factory = LayoutInflater.Factory { name, ctx, attrs ->
				when (name) {
					"org.koitharu.kotatsu.image.ui.CoverImageView",
					"org.koitharu.kotatsu.core.ui.image.FaviconView" -> android.widget.ImageView(ctx, attrs)
					"org.koitharu.kotatsu.core.ui.widgets.ChipsView" -> android.widget.LinearLayout(ctx, attrs)
					else -> null
				}
			}
			val root = inflater.inflate(R.layout.activity_main, null)
			check(root.findViewById<View>(R.id.yomea_home_header) != null)
			val home = inflater.inflate(R.layout.fragment_yomea_home, null)
			home.findViewById<View>(R.id.home_loading).visibility = View.GONE
			home.findViewById<View>(R.id.yomea_card).visibility = View.VISIBLE
			val title = home.findViewById<TextView>(R.id.yomea_current_book)
			title.text = "Une aventure au-delà des montagnes de cristal"
			home.findViewById<TextView>(R.id.yomea_position).text = context.getString(R.string.yomea_home_position, 12, 76)
			home.findViewById<View>(R.id.home_shelf_group).visibility = View.VISIBLE
			val shelf = home.findViewById<android.widget.LinearLayout>(R.id.home_books)
			val columns = HomeShelfLayout.columns(widthDp, scale)
			HomeShelfLayout.populate(shelf, inflater, 5, columns) { tile, i ->
				tile.findViewById<TextView>(R.id.home_book_title).text = "Manga ${i + 1}"
				// Factory replaces the real image view, so supply a test height.
				tile.findViewById<View>(R.id.home_cover).minimumHeight = (130 * density).toInt()
			}
			home.measure(View.MeasureSpec.makeMeasureSpec((widthDp * density).toInt(), View.MeasureSpec.EXACTLY),
				View.MeasureSpec.makeMeasureSpec((800 * density).toInt(), View.MeasureSpec.EXACTLY))
			home.layout(0, 0, home.measuredWidth, home.measuredHeight)
			val hero = home.findViewById<View>(R.id.yomea_card)
			check(hero.height >= 310 * density && title.width >= 120 * density && title.lineCount in 1..3)
			for (id in listOf(R.id.home_downloads, R.id.home_profile, R.id.yomea_resume, R.id.home_journal, R.id.home_all, R.id.home_releases, R.id.home_rhythm, R.id.home_discover)) {
				val action = home.findViewById<View>(id)
				check(action.isClickable && action.height >= 48 * density - 1 && action.width >= 48 * density - 1)
			}
			check(shelf.childCount == (5 + columns - 1) / columns)
			val firstRow = shelf.getChildAt(0) as android.widget.LinearLayout
			check(firstRow.childCount == columns && firstRow.getChildAt(0).width >= 84 * density)
			home.findViewById<View>(R.id.yomea_card).visibility = View.GONE
			home.findViewById<View>(R.id.home_empty).visibility = View.VISIBLE
			home.measure(View.MeasureSpec.makeMeasureSpec((widthDp * density).toInt(), View.MeasureSpec.EXACTLY),
				View.MeasureSpec.makeMeasureSpec((800 * density).toInt(), View.MeasureSpec.EXACTLY))
			home.layout(0, 0, home.measuredWidth, home.measuredHeight)
			for (id in listOf(R.id.home_empty_browse, R.id.home_empty_import)) {
				val action = home.findViewById<View>(id)
				check(action.isClickable && action.height >= 48 * density - 1)
			}
			val collection = inflater.inflate(R.layout.fragment_favourites_container, null)
			val tabs = collection.findViewById<com.google.android.material.tabs.TabLayout>(R.id.tabs)
			listOf("Tout", "Favoris", "Téléchargés").forEach { label ->
				tabs.addTab(tabs.newTab().setText(label))
			}
			val total = collection.findViewById<TextView>(R.id.collection_count)
			total.visibility = View.VISIBLE
			total.text = context.resources.getQuantityString(R.plurals.collection_visible_count, 12, 12)
			collection.measure(View.MeasureSpec.makeMeasureSpec((widthDp * density).toInt(), View.MeasureSpec.EXACTLY),
				View.MeasureSpec.makeMeasureSpec((600 * density).toInt(), View.MeasureSpec.EXACTLY))
			collection.layout(0, 0, collection.measuredWidth, collection.measuredHeight)
			for (id in listOf(R.id.collection_search, R.id.collection_options)) {
				val action = collection.findViewById<View>(id)
				check(action.isClickable && action.height >= 48 * density - 1 && action.width >= 48 * density - 1)
			}
			check(tabs.height >= 48 * density - 1 && tabs.tabCount == 3)
			check(total.lineCount >= 1 && total.bottom <= collection.measuredHeight)
			check(collection.findViewById<View>(R.id.pager).height > 0)
			val feed = inflater.inflate(R.layout.fragment_yomea_feed, null)
			feed.measure(View.MeasureSpec.makeMeasureSpec((widthDp * density).toInt(), View.MeasureSpec.EXACTLY),
				View.MeasureSpec.makeMeasureSpec((600 * density).toInt(), View.MeasureSpec.EXACTLY))
			feed.layout(0, 0, feed.measuredWidth, feed.measuredHeight)
			check(feed.findViewById<View>(R.id.recyclerView).height > 0)
			val feedHeader = feed as org.koitharu.kotatsu.core.ui.widgets.TopOnlyHeaderLayout
			val controls = feed.findViewById<View>(R.id.feed_controls)
			val feedList = feed.findViewById<View>(R.id.recyclerView)
			val scrollConsumed = IntArray(2)
			feedHeader.onNestedPreScroll(feedList, 0, controls.height + 100, scrollConsumed,
				androidx.core.view.ViewCompat.TYPE_TOUCH)
			check(controls.bottom <= 0 && scrollConsumed[1] > 0)
			feedHeader.onNestedPreScroll(feedList, 0, -50, IntArray(2), androidx.core.view.ViewCompat.TYPE_TOUCH)
			check(controls.bottom <= 0)
			feedHeader.onNestedScroll(feedList, 0, 0, 0, -controls.height - 100,
				androidx.core.view.ViewCompat.TYPE_TOUCH, IntArray(2))
			check(controls.top == 0)
			check(feed.findViewById<View>(R.id.feed_refresh).isClickable)
			val feedRow = inflater.inflate(R.layout.item_feed, null)
			check(feedRow.findViewById<View>(R.id.feed_read).isClickable)
			val explorer = inflater.inflate(R.layout.fragment_discover, null)
			for (id in listOf(R.id.discover_sources, R.id.discover_pinned, R.id.discover_language, R.id.discover_genres, R.id.discover_formats, R.id.discover_refresh)) {
				check(explorer.findViewById<View>(id) != null)
			}
			check(explorer.findViewById<View>(R.id.discover_refresh_progress) != null)
			check(explorer.findViewById<View>(R.id.discover_refresh_status) != null)
			val options = inflater.inflate(R.layout.sheet_reader_config, null)
			options.measure(View.MeasureSpec.makeMeasureSpec((widthDp * density).toInt(), View.MeasureSpec.EXACTLY),
				View.MeasureSpec.makeMeasureSpec((640 * density).toInt(), View.MeasureSpec.AT_MOST))
			options.layout(0, 0, options.measuredWidth, options.measuredHeight)
			for (id in listOf(R.id.button_save_page, R.id.button_bookmark, R.id.button_standard, R.id.button_reversed,
				R.id.button_vertical, R.id.button_webtoon, R.id.switch_double_reader, R.id.button_settings)) {
				val action = options.findViewById<View>(id)
				check(action != null && action.measuredHeight >= 48 * density - 1 && action.measuredWidth >= 48 * density - 1)
			}
			val card = inflater.inflate(R.layout.preference_yomea_card, null)
			check(card.findViewById<View>(android.R.id.title) != null && card.findViewById<View>(android.R.id.widget_frame) != null)
			val setup = inflater.inflate(R.layout.sheet_welcome, null)
			val pages = listOf(R.id.setup_intro, R.id.setup_theme, R.id.setup_languages, R.id.setup_formats, R.id.setup_import)
			for (id in pages) {
				pages.forEach { page -> setup.findViewById<View>(page).visibility = if (page == id) View.VISIBLE else View.GONE }
				setup.measure(View.MeasureSpec.makeMeasureSpec((widthDp * density).toInt(), View.MeasureSpec.EXACTLY),
					View.MeasureSpec.makeMeasureSpec((750 * density).toInt(), View.MeasureSpec.EXACTLY))
				setup.layout(0, 0, setup.measuredWidth, setup.measuredHeight)
				val next = setup.findViewById<View>(R.id.setup_next)
				check(next.isClickable && next.height >= 48 * density - 1 && next.width >= 48 * density - 1)
				check(setup.findViewById<View>(R.id.scrollView).height > 0)
				check(setup.findViewById<View>(id).height > 0)
				if (id == R.id.setup_theme) {
					val group = setup.findViewById<android.widget.RadioGroup>(R.id.setup_theme_group)
					for (themeId in listOf(R.id.setup_theme_light, R.id.setup_theme_dark, R.id.setup_theme_system)) {
						group.check(themeId)
						val option = group.findViewById<android.widget.RadioButton>(themeId)
						check(option.isChecked && option.height >= 48 * density - 1)
					}
				}
			}
			val sources = inflater.inflate(R.layout.fragment_explore, null)
			sources.measure(View.MeasureSpec.makeMeasureSpec((widthDp * density).toInt(), View.MeasureSpec.EXACTLY),
				View.MeasureSpec.makeMeasureSpec((700 * density).toInt(), View.MeasureSpec.EXACTLY))
			sources.layout(0, 0, sources.measuredWidth, sources.measuredHeight)
			for (id in listOf(R.id.sources_group, R.id.sources_catalog, R.id.sources_language, R.id.sources_pinned, R.id.sources_layout, R.id.sources_groups_manage)) {
				val action = sources.findViewById<View>(id)
				check(action != null && action.height >= 48 * density - 1 && action.width >= 48 * density - 1)
			}
			check(sources.findViewById<View>(R.id.recyclerView).height > 0)
			for (layout in listOf(R.layout.item_explore_source_list, R.layout.item_explore_source_grid)) {
				val tile = inflater.inflate(layout, null)
				val sourceTitle = tile.findViewById<TextView>(R.id.textView_title)
				sourceTitle.text = "Une source de mangas francophones"
				val tileWidth = if (layout == R.layout.item_explore_source_grid) (120 * density).toInt() else ((widthDp - 16) * density).toInt()
				tile.measure(View.MeasureSpec.makeMeasureSpec(tileWidth, View.MeasureSpec.EXACTLY),
					View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
				tile.layout(0, 0, tile.measuredWidth, tile.measuredHeight)
				val pin = tile.findViewById<View>(R.id.source_pin)
				check(pin != null && pin.width >= 48 * density - 1 && pin.height >= 48 * density - 1)
				check(tile.height >= 48 * density - 1 && sourceTitle.lineCount in 1..2)
				check(sourceTitle.width > 0 && sourceTitle.width <= tile.width)
			}

			val detailActions = inflater.inflate(R.layout.layout_yomea_detail_actions, null)
			detailActions.measure(View.MeasureSpec.makeMeasureSpec((widthDp * density).toInt(), View.MeasureSpec.EXACTLY),
				View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
			detailActions.layout(0, 0, detailActions.measuredWidth, detailActions.measuredHeight)
			for (id in listOf(R.id.detail_read, R.id.detail_download)) {
				val action = detailActions.findViewById<View>(id)
				check(action.height >= 48 * density - 1 && action.width >= 48 * density - 1)
			}
			val readerActions = android.widget.LinearLayout(context).apply { orientation = android.widget.LinearLayout.VERTICAL }
			inflater.inflate(R.layout.layout_reader_actions, readerActions, true)
			readerActions.measure(View.MeasureSpec.makeMeasureSpec((widthDp * density).toInt(), View.MeasureSpec.EXACTLY),
				View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
			readerActions.layout(0, 0, readerActions.measuredWidth, readerActions.measuredHeight)
			check(readerActions.findViewById<View>(R.id.slider).width > 0)
			for (id in listOf(R.id.button_prev, R.id.button_next, R.id.button_save, R.id.button_bookmark, R.id.button_options)) {
				check(readerActions.findViewById<View>(id).width >= 48 * density - 1)
			}
			val historyRow = inflater.inflate(R.layout.item_yomea_history, null)
			historyRow.measure(View.MeasureSpec.makeMeasureSpec((widthDp * density).toInt(), View.MeasureSpec.EXACTLY),
				View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
			historyRow.layout(0, 0, historyRow.measuredWidth, historyRow.measuredHeight)
			check(historyRow.findViewById<View>(R.id.history_read).width >= 48 * density - 1)
			val downloads = inflater.inflate(R.layout.activity_downloads, null)
			for (id in listOf(R.id.downloads_pending, R.id.downloads_finished, R.id.downloads_errors, R.id.downloads_pause_all, R.id.downloads_resume_all)) {
				check(downloads.findViewById<View>(id) != null)
			}
			val extensions = inflater.inflate(R.layout.fragment_settings_sources, null)
			extensions.measure(View.MeasureSpec.makeMeasureSpec((widthDp * density).toInt(), View.MeasureSpec.EXACTLY),
				View.MeasureSpec.makeMeasureSpec((700 * density).toInt(), View.MeasureSpec.EXACTLY))
			extensions.layout(0, 0, extensions.measuredWidth, extensions.measuredHeight)
			for (id in listOf(R.id.extension_update, R.id.extension_catalog, R.id.extension_settings)) {
				val action = extensions.findViewById<View>(id)
				check(action != null && action.height >= 48 * density - 1)
			}
			check(extensions.findViewById<View>(R.id.recyclerView).height > 0)
			val restore = inflater.inflate(R.layout.dialog_restore, null)
			check(restore.findViewById<View>(R.id.restore_filename) != null)
			for (screen in listOf(R.layout.preference_yomea_card, R.layout.preference_yomea_intro, R.layout.item_source_config, R.layout.item_download, R.layout.item_source_catalog, R.layout.item_header, R.layout.item_chapter)) {
				inflater.inflate(screen, null)
			}
		}
		instrumentation.runOnMainSync(task)
		task.get()
	}
}
