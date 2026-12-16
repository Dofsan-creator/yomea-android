package org.koitharu.kotatsu.main

import android.content.res.Configuration
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.View
import android.widget.TextView
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.koitharu.kotatsu.R

class YomeaAppearanceTest {
	@Test fun smallScreenDay() = verify(Configuration.UI_MODE_NIGHT_NO, 320, 1f)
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
					else -> null
				}
			}
			val root = inflater.inflate(R.layout.activity_main, null)
			val header = requireNotNull(root.findViewById<View>(R.id.yomea_home_header))
			header.findViewById<View>(R.id.yomea_card).visibility = View.VISIBLE
			val cover = header.findViewById<android.widget.ImageView>(R.id.yomea_current_cover)
			cover.minimumHeight = (800 * density).toInt()
			val title = header.findViewById<TextView>(R.id.yomea_current_book)
			title.text = "Une aventure au-delà des montagnes de cristal"
			header.findViewById<TextView>(R.id.yomea_position).text = context.getString(R.string.yomea_position, 12, 76)
			header.measure(View.MeasureSpec.makeMeasureSpec((widthDp * density).toInt(), View.MeasureSpec.EXACTLY),
				View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
			header.layout(0, 0, header.measuredWidth, header.measuredHeight)
			check(cover.height in (263 * density).toInt()..(460 * density).toInt())
			check(title.width >= 160 * density && title.lineCount in 1..2)
			for (button in listOf(R.id.yomea_downloads, R.id.yomea_settings, R.id.yomea_resume)) {
				val view = header.findViewById<View>(button)
				check(view.height >= 48 * density - 1 && view.width >= 48 * density - 1)
				check(view.isClickable)
			}
			for (screen in listOf(R.layout.item_download, R.layout.item_source_catalog, R.layout.item_header)) {
				inflater.inflate(screen, null)
			}
		}
		instrumentation.runOnMainSync(task)
		task.get()
	}
}
