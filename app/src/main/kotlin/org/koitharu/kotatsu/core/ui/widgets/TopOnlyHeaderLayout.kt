package org.koitharu.kotatsu.core.ui.widgets

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.widget.FrameLayout
import androidx.core.view.NestedScrollingChild3
import androidx.core.view.NestedScrollingChildHelper
import androidx.core.view.NestedScrollingParent3
import androidx.core.view.NestedScrollingParentHelper
import androidx.core.view.ViewCompat

/**
 * Two children: a header (wrap content) and a full-size scrolling body.
 * Collapse on upward input; expand only on reverse input that the actual list cannot consume.
 * Forward nested scrolling to the activity's AppBar, so its header and this header form one chain.
 * The body is measured once at viewport size; moving the two children does not remeasure a list per frame.
 */
class TopOnlyHeaderLayout @JvmOverloads constructor(
	context: Context,
	attrs: AttributeSet? = null,
) : FrameLayout(context, attrs), NestedScrollingParent3, NestedScrollingChild3 {

	private val parentHelper = NestedScrollingParentHelper(this)
	private val childHelper = NestedScrollingChildHelper(this).apply { isNestedScrollingEnabled = true }
	private val upstream = IntArray(2)
	private var offset = 0
	private var lastHeaderHeight = 0
	private val header: View? get() = getChildAt(0)
	private val body: View? get() = getChildAt(1)

	override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
		super.onLayout(changed, left, top, right, bottom)
		val height = header?.measuredHeight ?: 0
		if (lastHeaderHeight > 0 && offset == lastHeaderHeight) offset = height
		offset = offset.coerceIn(0, height)
		lastHeaderHeight = height
		applyOffset()
	}

	private fun applyOffset() {
		val h = header ?: return
		val b = body ?: return
		ViewCompat.offsetTopAndBottom(h, paddingTop - offset - h.top)
		ViewCompat.offsetTopAndBottom(b, paddingTop + h.measuredHeight - offset - b.top)
		val hidden = h.measuredHeight > 0 && offset >= h.measuredHeight
		h.importantForAccessibility = if (hidden) View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
			else View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
		if (h.visibility != if (hidden) View.INVISIBLE else View.VISIBLE) {
			h.visibility = if (hidden) View.INVISIBLE else View.VISIBLE
		}
	}

	/** A restored or newly selected list can already be away from its start. */
	fun syncWithList(list: View?) {
		if (list == null || !list.isLaidOut || header == null) return
		offset = if (list.canScrollVertically(-1)) header!!.measuredHeight else 0
		applyOffset()
	}

	private fun consumeHeader(dy: Int, atStart: Boolean): Int {
		val next = TopOnlyHeaderOffset.advance(offset, header?.measuredHeight ?: 0, dy, atStart)
		val used = next - offset
		if (used != 0) {
			offset = next
			applyOffset()
		}
		return used
	}

	override fun onStartNestedScroll(child: View, target: View, axes: Int, type: Int): Boolean =
		axes and ViewCompat.SCROLL_AXIS_VERTICAL != 0

	override fun onNestedScrollAccepted(child: View, target: View, axes: Int, type: Int) {
		parentHelper.onNestedScrollAccepted(child, target, axes, type)
		startNestedScroll(axes and ViewCompat.SCROLL_AXIS_VERTICAL, type)
	}

	override fun onStopNestedScroll(target: View, type: Int) {
		parentHelper.onStopNestedScroll(target, type)
		stopNestedScroll(type)
	}

	override fun onNestedPreScroll(target: View, dx: Int, dy: Int, consumed: IntArray, type: Int) {
		upstream.fill(0)
		dispatchNestedPreScroll(dx, dy, upstream, null, type)
		consumed[0] += upstream[0]
		consumed[1] += upstream[1]
		val remaining = dy - upstream[1]
		if (remaining > 0) consumed[1] += consumeHeader(remaining, atStart = false)
	}

	override fun onNestedScroll(target: View, dxConsumed: Int, dyConsumed: Int,
		dxUnconsumed: Int, dyUnconsumed: Int, type: Int, consumed: IntArray) {
		val used = consumeHeader(dyUnconsumed, atStart = !target.canScrollVertically(-1))
		consumed[1] += used
		dispatchNestedScroll(dxConsumed, dyConsumed + used, dxUnconsumed, dyUnconsumed - used,
			null, type, consumed)
	}

	override fun onStartNestedScroll(child: View, target: View, axes: Int) =
		onStartNestedScroll(child, target, axes, ViewCompat.TYPE_TOUCH)
	override fun onNestedScrollAccepted(child: View, target: View, axes: Int) =
		onNestedScrollAccepted(child, target, axes, ViewCompat.TYPE_TOUCH)
	override fun onStopNestedScroll(target: View) = onStopNestedScroll(target, ViewCompat.TYPE_TOUCH)
	override fun onNestedPreScroll(target: View, dx: Int, dy: Int, consumed: IntArray) =
		onNestedPreScroll(target, dx, dy, consumed, ViewCompat.TYPE_TOUCH)
	override fun onNestedScroll(target: View, dxConsumed: Int, dyConsumed: Int,
		dxUnconsumed: Int, dyUnconsumed: Int) =
		onNestedScroll(target, dxConsumed, dyConsumed, dxUnconsumed, dyUnconsumed, ViewCompat.TYPE_TOUCH)
	override fun onNestedScroll(target: View, dxConsumed: Int, dyConsumed: Int,
		dxUnconsumed: Int, dyUnconsumed: Int, type: Int) =
		onNestedScroll(target, dxConsumed, dyConsumed, dxUnconsumed, dyUnconsumed, type, IntArray(2))
	override fun getNestedScrollAxes() = parentHelper.nestedScrollAxes
	override fun onNestedFling(target: View, velocityX: Float, velocityY: Float, consumed: Boolean) =
		dispatchNestedFling(velocityX, velocityY, consumed)
	override fun onNestedPreFling(target: View, velocityX: Float, velocityY: Float) =
		dispatchNestedPreFling(velocityX, velocityY)

	override fun setNestedScrollingEnabled(enabled: Boolean) { childHelper.isNestedScrollingEnabled = enabled }
	override fun isNestedScrollingEnabled() = childHelper.isNestedScrollingEnabled
	override fun startNestedScroll(axes: Int) = childHelper.startNestedScroll(axes)
	override fun startNestedScroll(axes: Int, type: Int) = childHelper.startNestedScroll(axes, type)
	override fun stopNestedScroll() = childHelper.stopNestedScroll()
	override fun stopNestedScroll(type: Int) = childHelper.stopNestedScroll(type)
	override fun hasNestedScrollingParent() = childHelper.hasNestedScrollingParent()
	override fun hasNestedScrollingParent(type: Int) = childHelper.hasNestedScrollingParent(type)
	override fun dispatchNestedPreScroll(dx: Int, dy: Int, consumed: IntArray?, offsetInWindow: IntArray?) =
		childHelper.dispatchNestedPreScroll(dx, dy, consumed, offsetInWindow)
	override fun dispatchNestedPreScroll(dx: Int, dy: Int, consumed: IntArray?, offsetInWindow: IntArray?, type: Int) =
		childHelper.dispatchNestedPreScroll(dx, dy, consumed, offsetInWindow, type)
	override fun dispatchNestedScroll(dxConsumed: Int, dyConsumed: Int, dxUnconsumed: Int,
		dyUnconsumed: Int, offsetInWindow: IntArray?) =
		childHelper.dispatchNestedScroll(dxConsumed, dyConsumed, dxUnconsumed, dyUnconsumed, offsetInWindow)
	override fun dispatchNestedScroll(dxConsumed: Int, dyConsumed: Int, dxUnconsumed: Int,
		dyUnconsumed: Int, offsetInWindow: IntArray?, type: Int) =
		childHelper.dispatchNestedScroll(dxConsumed, dyConsumed, dxUnconsumed, dyUnconsumed, offsetInWindow, type)
	override fun dispatchNestedScroll(dxConsumed: Int, dyConsumed: Int, dxUnconsumed: Int,
		dyUnconsumed: Int, offsetInWindow: IntArray?, type: Int, consumed: IntArray) =
		childHelper.dispatchNestedScroll(dxConsumed, dyConsumed, dxUnconsumed, dyUnconsumed, offsetInWindow, type, consumed)
	override fun dispatchNestedFling(velocityX: Float, velocityY: Float, consumed: Boolean) =
		childHelper.dispatchNestedFling(velocityX, velocityY, consumed)
	override fun dispatchNestedPreFling(velocityX: Float, velocityY: Float) =
		childHelper.dispatchNestedPreFling(velocityX, velocityY)

	override fun onDetachedFromWindow() {
		stopNestedScroll(ViewCompat.TYPE_TOUCH)
		stopNestedScroll(ViewCompat.TYPE_NON_TOUCH)
		super.onDetachedFromWindow()
	}
}
