package org.koitharu.kotatsu.core.ui.image

import android.animation.TimeAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.PixelFormat
import android.graphics.drawable.Animatable
import android.graphics.drawable.Drawable
import android.view.View
import androidx.core.graphics.ColorUtils
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import com.google.android.material.animation.ArgbEvaluatorCompat
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.util.ext.getAnimationDuration
import org.koitharu.kotatsu.core.util.ext.getThemeColor
import kotlin.math.abs
import com.google.android.material.R as materialR

class AnimatedPlaceholderDrawable(context: Context) : Drawable(), Animatable, TimeAnimator.TimeListener {

	private val colorLow = context.getThemeColor(materialR.attr.colorSurfaceContainerLowest)
	private val colorHigh = context.getThemeColor(materialR.attr.colorSurfaceContainerHighest)
	private var currentColor: Int = colorLow
	private val interpolator = FastOutSlowInInterpolator()
	private val period = context.getAnimationDuration(R.integer.config_longAnimTime) * 2
	private val timeAnimator = TimeAnimator()
	private var currentAlpha: Int = 255

	init {
		timeAnimator.setTimeListener(this)
		updateColor()
	}

	private var lastFrameTime = -PLACEHOLDER_FRAME_INTERVAL_MS

	override fun draw(canvas: Canvas) {
		if (!isRunning && period > 0 && isVisible) {
			updateColor()
			start()
		}
		canvas.drawColor(currentColor)
	}

	override fun setVisible(visible: Boolean, restart: Boolean): Boolean {
		val changed = super.setVisible(visible, restart)
		if (!visible) {
			stop()
		}
		return changed
	}

	override fun setAlpha(alpha: Int) {
		currentAlpha = alpha
		updateColor()
	}

	@Suppress("DeprecatedCallableAddReplaceWith")
	@Deprecated("Deprecated in Java")
	override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

	override fun getAlpha(): Int = currentAlpha

	override fun setColorFilter(colorFilter: ColorFilter?) = Unit

	override fun onTimeUpdate(animation: TimeAnimator?, totalTime: Long, deltaTime: Long) {
		if (!isDisplayed()) {
			stop()
			return
		}
		if (totalTime - lastFrameTime < PLACEHOLDER_FRAME_INTERVAL_MS) {
			return
		}
		lastFrameTime = totalTime
		updateColor()
		invalidateSelf()
	}

	override fun start() {
		lastFrameTime = -PLACEHOLDER_FRAME_INTERVAL_MS
		timeAnimator.start()
	}

	override fun stop() {
		timeAnimator.end()
	}

	override fun isRunning(): Boolean = timeAnimator.isStarted

	private fun updateColor() {
		if (period <= 0f) {
			return
		}
		val ph = period / 2
		val fraction = abs((System.currentTimeMillis() % period) - ph) / ph.toFloat()
		currentColor = ColorUtils.setAlphaComponent(
			ArgbEvaluatorCompat.getInstance()
				.evaluate(interpolator.getInterpolation(fraction), colorLow, colorHigh),
			currentAlpha
		)
	}
}

/** A slow colour pulse needs no more than about 20 frames per second. */
internal const val PLACEHOLDER_FRAME_INTERVAL_MS = 50L

/**
 * Whether anybody can see this drawable: visible itself, inside visible wrappers, and hosted by a view that is
 * attached and shown. Hidden fragments, recycled rows and detached views keep their callback, so without this
 * check every pending cover kept pulsing and redrawing its parents each frame, which starved the main thread
 * once covers stopped loading (no network).
 */
internal fun Drawable.isDisplayed(): Boolean {
	if (!isVisible) return false
	var cb: Drawable.Callback? = callback
	while (cb is Drawable) {
		if (!cb.isVisible) return false
		cb = cb.callback
	}
	return when (cb) {
		null -> false
		is View -> cb.isAttachedToWindow && cb.isShown
		else -> true
	}
}
