package org.koitharu.kotatsu.main.ui

import android.content.res.ColorStateList
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.button.MaterialButton
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.nav.router
import kotlin.math.roundToInt

class AmethystSheet : BottomSheetDialogFragment() {
	private class Link(val title: Int, val glyph: Int, val open: () -> Unit)

	override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
		val host = requireActivity() as MainActivity
		val ctx = inflater.context
		val profile = requireArguments().getBoolean(PROFILE)
		val config = resources.configuration
		fun dp(n: Int) = (n * resources.displayMetrics.density).roundToInt()
		val links = mutableListOf(
			Link(R.string.history, R.drawable.ic_history) { host.router.openHistory() },
			Link(R.string.amethyst_extensions, R.drawable.ic_manga_source) { host.router.openManageSources() },
			Link(R.string.statistics, R.drawable.ic_chart) { host.router.openStatistic() },
			Link(R.string.settings, R.drawable.ic_settings) { host.router.openSettings() },
			Link(R.string.amethyst_import, R.drawable.ic_backup_restore) { host.chooseBackup() },
			Link(R.string.amethyst_save, R.drawable.ic_save) { host.saveBackup() },
		)
		if (profile) {
			if (host.bottomNav?.menu?.findItem(R.id.nav_local) != null) {
				links.add(0, Link(R.string.on_device, R.drawable.yomea_nav_local) {
					host.bottomNav?.selectedItemId = R.id.nav_local
				})
			}
			links += Link(R.string.bookmarks, R.drawable.yomea_nav_favorites) { host.router.openBookmarks() }
			if (host.settings.isSuggestionsEnabled) {
				links += Link(R.string.suggestions, R.drawable.yomea_nav_explore) { host.router.openSuggestions() }
			}
		}
		val content = LinearLayout(ctx).apply {
			orientation = LinearLayout.VERTICAL
			setPadding(dp(16), dp(22), dp(16), dp(32))
			setBackgroundColor(ctx.getColor(R.color.yomea_surface))
		}
		content.addView(TextView(ctx).apply {
			text = if (profile) getString(R.string.amethyst_local_profile) else getString(R.string.yomea_theme_name)
			setTextColor(ctx.getColor(R.color.yomea_primary))
			textSize = 13f
			setPadding(dp(6), 0, dp(6), dp(4))
		})
		val heading = LinearLayout(ctx).apply { gravity = Gravity.CENTER_VERTICAL }
		heading.addView(TextView(ctx).apply {
			setText(if (profile) R.string.amethyst_profile else R.string.amethyst_index)
			textSize = 28f
			setTextColor(ctx.getColor(R.color.yomea_onSurface))
			setTypeface(typeface, Typeface.BOLD)
			setPadding(dp(6), 0, 0, 0)
			ViewCompat.setAccessibilityHeading(this, true)
		}, LinearLayout.LayoutParams(0, -2, 1f))
		heading.addView(androidx.appcompat.widget.AppCompatImageButton(ctx).apply {
			setImageResource(R.drawable.ic_text_close)
			imageTintList = ColorStateList.valueOf(ctx.getColor(R.color.yomea_onSurface))
			contentDescription = getString(R.string.close)
			setBackgroundResource(R.drawable.amethyst_round)
			setOnClickListener { dismiss() }
		}, dp(48), dp(48))
		content.addView(heading)
		val columns = if (profile || config.fontScale > 1.15f || config.screenWidthDp < 350) 1 else 2
		for (group in links.chunked(columns)) {
			val row = LinearLayout(ctx)
			for (link in group) {
				val button = MaterialButton(ctx).apply {
					setText(link.title)
					setIconResource(link.glyph)
					iconTint = ColorStateList.valueOf(ctx.getColor(R.color.yomea_primary))
					iconSize = dp(22)
					iconGravity = if (profile) MaterialButton.ICON_GRAVITY_START else MaterialButton.ICON_GRAVITY_TOP
					gravity = if (profile) Gravity.START or Gravity.CENTER_VERTICAL else Gravity.CENTER
					isAllCaps = false
					textSize = 15f
					minHeight = dp(if (profile) 62 else 88)
					cornerRadius = dp(18)
					insetTop = 0
					insetBottom = 0
					setPadding(dp(12), dp(12), dp(12), dp(12))
					backgroundTintList = ColorStateList.valueOf(ctx.getColor(R.color.yomea_surfaceContainer))
					setTextColor(ctx.getColor(R.color.yomea_onSurface))
					strokeColor = ColorStateList.valueOf(ctx.getColor(R.color.yomea_rim))
					strokeWidth = dp(1)
					setOnClickListener {
						if (!isStateSaved && !isRemoving) {
							isEnabled = false
							dismissNow()
							if (!host.isFinishing && !host.isDestroyed) link.open()
						}
					}
				}
				row.addView(button, LinearLayout.LayoutParams(0, -2, 1f).apply {
					setMargins(dp(4), dp(6), dp(4), dp(4))
				})
			}
			content.addView(row)
		}
		return androidx.core.widget.NestedScrollView(ctx).apply { addView(content) }
	}

	override fun onStart() {
		super.onStart()
		(dialog as? com.google.android.material.bottomsheet.BottomSheetDialog)?.behavior?.state =
			com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED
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
