package org.koitharu.kotatsu.main.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import org.koitharu.kotatsu.R
import kotlin.math.roundToInt

/** Bounded editorial grid: no nested scrolling list, no horizontal clipping, no placeholder titles. */
internal object HomeShelfLayout {
	fun columns(widthDp: Int, fontScale: Float): Int = when {
		widthDp >= 840 && fontScale <= 1.3f -> 5
		widthDp >= 600 && fontScale <= 1.3f -> 4
		widthDp >= 350 && fontScale <= 1.15f -> 3
		else -> 2
	}

	fun populate(container: LinearLayout, inflater: LayoutInflater, count: Int, columns: Int, bind: (View, Int) -> Unit) {
		container.removeAllViews()
		val gap = (12 * container.resources.displayMetrics.density).roundToInt()
		val cols = columns.coerceIn(2, 5)
		for (first in 0 until count step cols) {
			val row = LinearLayout(container.context).apply { orientation = LinearLayout.HORIZONTAL }
			container.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
				bottomMargin = gap
			})
			for (column in 0 until cols) {
				val index = first + column
				val tile = if (index < count) inflater.inflate(R.layout.item_home_book, row, false) else View(container.context)
				row.addView(tile, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
					marginEnd = if (column == cols - 1) 0 else gap
				})
				if (index < count) bind(tile, index)
			}
		}
	}
}
