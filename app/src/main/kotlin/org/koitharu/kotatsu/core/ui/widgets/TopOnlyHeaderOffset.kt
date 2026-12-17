package org.koitharu.kotatsu.core.ui.widgets

/** Positive input hides the header. Only unconsumed reverse scroll at the start reveals it. */
internal object TopOnlyHeaderOffset {
	fun advance(offset: Int, height: Int, dy: Int, atStart: Boolean): Int {
		if (dy < 0 && !atStart) return offset
		return (offset.toLong() + dy).coerceIn(0L, height.coerceAtLeast(0).toLong()).toInt()
	}
}
