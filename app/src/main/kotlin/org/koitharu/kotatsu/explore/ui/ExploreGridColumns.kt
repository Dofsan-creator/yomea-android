package org.koitharu.kotatsu.explore.ui

import kotlin.math.roundToInt

/** All item widths must fit inside the padded RecyclerView, including larger text. */
internal fun exploreGridColumnCount(contentWidth: Int, minItemWidth: Int, fontScale: Float): Int {
	val textAllowance = 1f + (fontScale.coerceAtLeast(1f) - 1f) * 0.5f
	val width = (minItemWidth.coerceAtLeast(1) * textAllowance).roundToInt().coerceAtLeast(1)
	return (contentWidth.coerceAtLeast(0) / width).coerceAtLeast(1)
}
