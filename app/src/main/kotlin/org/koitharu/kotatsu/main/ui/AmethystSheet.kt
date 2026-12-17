package org.koitharu.kotatsu.main.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.widget.AppCompatImageButton
import androidx.core.view.ViewCompat
import androidx.core.widget.NestedScrollView
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.card.MaterialCardView
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.combine
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.db.MangaDatabase
import org.koitharu.kotatsu.core.nav.router
import org.koitharu.kotatsu.core.util.ext.observe
import javax.inject.Inject
import kotlin.math.roundToInt

@AndroidEntryPoint
class AmethystSheet : BottomSheetDialogFragment() {
	@Inject lateinit var database: MangaDatabase
	private class Link(val title: Int, val subtitle: Int, val glyph: Int, val open: () -> Unit)
	private var favouriteMetric: TextView? = null
	private var savedMetric: TextView? = null

	private fun dp(n: Int) = (n * resources.displayMetrics.density).roundToInt()

	override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
		val host = requireActivity() as MainActivity
		val ctx = inflater.context
		val profile = requireArguments().getBoolean(PROFILE)
		val links = listOf(
			Link(R.string.history, R.string.yomea_index_history_hint, R.drawable.ic_history) { host.router.openHistory() },
			Link(R.string.amethyst_extensions, R.string.yomea_index_sources_hint, R.drawable.ic_manga_source) { host.router.openManageSources() },
			Link(R.string.statistics, R.string.yomea_index_stats_hint, R.drawable.ic_chart) { host.router.openStatistic() },
			Link(R.string.settings, R.string.yomea_index_settings_hint, R.drawable.ic_settings) { host.router.openSettings() },
			Link(R.string.amethyst_import, R.string.yomea_index_import_hint, R.drawable.ic_backup_restore) { host.chooseBackup() },
			Link(R.string.amethyst_save, R.string.yomea_index_backup_hint, R.drawable.ic_save) { host.saveBackup() },
		)
		val content = LinearLayout(ctx).apply {
			orientation = LinearLayout.VERTICAL
			setPadding(dp(18), dp(12), dp(18), dp(28))
			setBackgroundColor(ctx.getColor(R.color.yomea_background))
		}
		content.addView(View(ctx).apply {
			setBackgroundResource(R.drawable.amethyst_round)
		}, LinearLayout.LayoutParams(dp(36), dp(4)).apply { gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = dp(14) })
		content.addView(text(ctx, if (profile) R.string.yomea_profile_eyebrow else R.string.yomea_index_eyebrow, 11f, R.color.yomea_primary).apply {
			letterSpacing = 0.12f
			setTypeface(typeface, Typeface.BOLD)
		})
		val heading = LinearLayout(ctx).apply { gravity = Gravity.CENTER_VERTICAL }
		heading.addView(text(ctx, if (profile) R.string.amethyst_profile else R.string.amethyst_index, 31f, R.color.yomea_onSurface).apply {
			typeface = Typeface.SERIF
			ViewCompat.setAccessibilityHeading(this, true)
		}, LinearLayout.LayoutParams(0, -2, 1f))
		heading.addView(AppCompatImageButton(ctx).apply {
			setImageResource(R.drawable.ic_text_close)
			imageTintList = ColorStateList.valueOf(ctx.getColor(R.color.yomea_onSurface))
			contentDescription = getString(R.string.close)
			setBackgroundResource(R.drawable.amethyst_round)
			setOnClickListener { dismiss() }
		}, LinearLayout.LayoutParams(dp(48), dp(48)))
		content.addView(heading)
		content.addView(text(ctx, if (profile) R.string.amethyst_local_profile else R.string.yomea_index_intro, 14f, R.color.yomea_onSurfaceVariant).apply {
			setPadding(0, 0, 0, dp(16))
		})

		if (profile) {
			val identity = LinearLayout(ctx).apply {
				orientation = LinearLayout.VERTICAL
				setPadding(dp(16), dp(16), dp(16), dp(16))
				setBackgroundResource(R.drawable.home_panel)
			}
			val identityRow = LinearLayout(ctx).apply { gravity = Gravity.CENTER_VERTICAL }
			identityRow.addView(icon(ctx, R.drawable.amethyst_profile), LinearLayout.LayoutParams(dp(58), dp(58)))
			val labels = LinearLayout(ctx).apply {
				orientation = LinearLayout.VERTICAL
				setPadding(dp(12), 0, 0, 0)
				addView(text(ctx, R.string.yomea_profile_reader, 22f, R.color.yomea_onSurface).apply { typeface = Typeface.SERIF })
				addView(text(ctx, R.string.yomea_profile_private, 12f, R.color.yomea_onSurfaceVariant))
			}
			identityRow.addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
			identity.addView(identityRow)
			val metrics = LinearLayout(ctx).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(14), 0, 0) }
			favouriteMetric = addMetric(metrics, R.string.favourites)
			savedMetric = addMetric(metrics, R.string.collection_downloaded)
			identity.addView(metrics)
			content.addView(identity, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) })
			addSection(content, R.string.yomea_profile_library, listOf(
				Link(R.string.downloads, R.string.yomea_profile_download_hint, R.drawable.ic_download) { host.router.openDownloads() },
				Link(R.string.bookmarks, R.string.yomea_profile_bookmark_hint, R.drawable.ic_bookmark) { host.router.openBookmarks() },
				links[0], links[2],
			), 1, host)
			addSection(content, R.string.yomea_profile_data, listOf(links[1], links[3], links[4], links[5]), 1, host)
		} else {
			val columns = if (resources.configuration.fontScale > 1.15f || resources.configuration.screenWidthDp < 350) 1 else 2
			addSection(content, 0, links, columns, host)
		}
		return NestedScrollView(ctx).apply {
			isFillViewport = false
			clipToPadding = false
			addView(content)
		}
	}

	override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
		super.onViewCreated(view, savedInstanceState)
		if (requireArguments().getBoolean(PROFILE)) {
			combine(database.getFavouritesDao().observeMangaCount(), database.getLocalMangaIndexDao().observeCount(), ::Pair)
				.observe(viewLifecycleOwner) { (favourites, saved) ->
					favouriteMetric?.text = favourites.toString()
					savedMetric?.text = saved.toString()
				}
		}
	}

	private fun addMetric(row: LinearLayout, label: Int): TextView {
		val ctx = row.context
		val box = LinearLayout(ctx).apply {
			orientation = LinearLayout.VERTICAL
			setPadding(dp(12), dp(8), dp(12), dp(8))
			setBackgroundResource(R.drawable.amethyst_round)
		}
		val value = TextView(ctx).apply {
			text = "…"; textSize = 24f; typeface = Typeface.SERIF
			setTextColor(ctx.getColor(R.color.yomea_primary))
		}
		box.addView(value)
		box.addView(text(ctx, label, 12f, R.color.yomea_onSurfaceVariant))
		row.addView(box, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(4), 0, dp(4), 0) })
		return value
	}

	private fun addSection(content: LinearLayout, label: Int, links: List<Link>, columns: Int, host: MainActivity) {
		val ctx = content.context
		if (label != 0) content.addView(text(ctx, label, 21f, R.color.yomea_onSurface).apply {
			typeface = Typeface.SERIF
			setPadding(dp(4), dp(14), 0, dp(4))
			ViewCompat.setAccessibilityHeading(this, true)
		})
		for (group in links.chunked(columns)) {
			val row = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
			for (link in group) {
				val card = MaterialCardView(ctx).apply {
					radius = dp(18).toFloat()
					cardElevation = 0f
					strokeWidth = dp(1)
					strokeColor = ctx.getColor(R.color.yomea_rim)
					setCardBackgroundColor(ctx.getColor(R.color.yomea_surfaceContainer))
					isClickable = true
					isFocusable = true
					contentDescription = getString(link.title) + ". " + getString(link.subtitle)
					minimumHeight = dp(if (columns == 1) 76 else 124)
					setOnClickListener {
						if (!isStateSaved && !isRemoving) {
							isEnabled = false
							dismissNow()
							if (!host.isFinishing && !host.isDestroyed) link.open()
						}
					}
				}
				val layout = LinearLayout(ctx).apply {
					orientation = if (columns == 1) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
					gravity = if (columns == 1) Gravity.CENTER_VERTICAL else Gravity.TOP
					setPadding(dp(12), dp(12), dp(12), dp(12))
					importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
				}
				layout.addView(icon(ctx, link.glyph), LinearLayout.LayoutParams(dp(40), dp(40)))
				val texts = LinearLayout(ctx).apply {
					orientation = LinearLayout.VERTICAL
					setPadding(if (columns == 1) dp(12) else 0, if (columns == 1) 0 else dp(8), 0, 0)
					addView(text(ctx, link.title, 16f, R.color.yomea_onSurface).apply { setTypeface(typeface, Typeface.BOLD) })
					addView(text(ctx, link.subtitle, 12f, R.color.yomea_onSurfaceVariant).apply { setPadding(0, dp(4), 0, 0) })
				}
				layout.addView(texts, if (columns == 1) LinearLayout.LayoutParams(0, -2, 1f) else LinearLayout.LayoutParams(-1, -2))
				card.addView(layout)
				row.addView(card, LinearLayout.LayoutParams(0, -1, 1f).apply { setMargins(dp(4), dp(4), dp(4), dp(4)) })
			}
			content.addView(row, LinearLayout.LayoutParams(-1, -2))
		}
	}

	private fun text(ctx: Context, label: Int, size: Float, color: Int) = TextView(ctx).apply {
		setText(label)
		textSize = size
		setTextColor(ctx.getColor(color))
	}

	private fun icon(ctx: Context, glyph: Int) = ImageView(ctx).apply {
		setImageResource(glyph)
		setBackgroundResource(R.drawable.amethyst_round)
		imageTintList = ColorStateList.valueOf(ctx.getColor(R.color.yomea_primary))
		setPadding(dp(9), dp(9), dp(9), dp(9))
		importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
	}

	override fun onStart() {
		super.onStart()
		(dialog as? com.google.android.material.bottomsheet.BottomSheetDialog)?.behavior?.state =
			com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED
	}

	override fun onDestroyView() {
		favouriteMetric = null
		savedMetric = null
		super.onDestroyView()
	}

	companion object {
		private const val PROFILE = "profile"
		fun open(host: MainActivity, profile: Boolean) {
			val manager = host.supportFragmentManager
			if (manager.isStateSaved || manager.findFragmentByTag(PROFILE) != null) return
			AmethystSheet().apply { arguments = Bundle().apply { putBoolean(PROFILE, profile) } }.showNow(manager, PROFILE)
		}
	}
}
