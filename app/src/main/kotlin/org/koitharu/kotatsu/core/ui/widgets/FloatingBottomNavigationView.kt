package org.koitharu.kotatsu.core.ui.widgets

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.view.MenuItem
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.annotation.IdRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.dp
import com.google.android.material.R as materialR
import kotlinx.coroutines.flow.MutableStateFlow
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.util.ext.getThemeColor
import org.koitharu.kotatsu.main.ui.nav.FloatingNavBar
import org.koitharu.kotatsu.main.ui.nav.FloatingNavTheme

/**
 * A [SlidingBottomNavigationView] whose visible face is drawn with Compose as a floating,
 * pill-shaped bar.
 *
 * Material's own [com.google.android.material.navigation.NavigationBarView] cannot produce this
 * layout: its menu view divides the available width evenly between items, so an item carrying both
 * an icon and a label never gets enough room and its text collapses to an ellipsis. Rather than
 * fight that, the inherited menu view is hidden and a sibling ComposeView draws the bar instead.
 *
 * The NavigationBarView underneath is still the source of truth for the menu, so
 * MainNavigationDelegate keeps driving this through the ordinary menu / selectedItemId / listener
 * APIs and does not need to know the face is Compose.
 */
class FloatingBottomNavigationView @JvmOverloads constructor(
	context: Context,
	attrs: AttributeSet? = null,
) : SlidingBottomNavigationView(context, attrs) {

	private val selectedIdState = MutableStateFlow(0)
	private val updates = MutableStateFlow(0)
	var onIndex: (() -> Unit)? = null
	private val legacyBackground: Drawable = ColorDrawable(context.getThemeColor(materialR.attr.colorSurfaceContainer))
	private val legacyElevation = elevation
	private var useLegacyNavigation = false
	private var reselectedListener: ((MenuItem) -> Unit)? = null

	private val composeView: ComposeView = ComposeView(context).apply {
		setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
		setContent {
			FloatingNavTheme {
				val selectedId by selectedIdState.collectAsState()
				val count by updates.collectAsState()
				Box(
					modifier = Modifier
						.fillMaxWidth()
						.padding(horizontal = 12.dp, vertical = 8.dp),
					contentAlignment = Alignment.Center,
				) {
					FloatingNavBar(selectedId, count) { id ->
						when (id) {
							R.id.amethyst_index -> onIndex?.invoke()
							selectedId -> menu.findItem(id)?.let { reselectedListener?.invoke(it) }
							else -> this@FloatingBottomNavigationView.selectedItemId = id
						}
					}
				}
			}
		}
	}

	init {
		// The parent paints a solid surface across the whole width - clear it so the pill can float.
		background = null
		elevation = 0f
		// Hide what the superclass added, before composeView joins the tree so it is not caught too.
		syncChildVisibility()
		addView(
			composeView,
			ViewGroup.LayoutParams(
				ViewGroup.LayoutParams.MATCH_PARENT,
				ViewGroup.LayoutParams.WRAP_CONTENT,
			),
		)
	}

	override val maxItemCountOverride: Int
		get() = MAX_RENDERED_ITEMS

	/**
	 * Beside the pill there is only the list showing through, so a tap there is for the list. The pill and its buttons take
	 * their own touches, as Compose surfaces do.
	 */
	@SuppressLint("ClickableViewAccessibility")
	override fun onTouchEvent(event: MotionEvent): Boolean =
		if (useLegacyNavigation) super.onTouchEvent(event) else false

	override fun setSelectedItemId(@IdRes itemId: Int) {
		super.setSelectedItemId(itemId)
		selectedIdState.value = selectedItemId
	}

	override fun setOnItemReselectedListener(listener: OnItemReselectedListener?) {
		super.setOnItemReselectedListener(listener)
		reselectedListener = listener?.let { l -> { item -> l.onNavigationItemReselected(item) } }
	}

	/** Falls back to Material's own bar, for when the floating setting is off. */
	fun setUseLegacyNavigation(value: Boolean) {
		selectedIdState.value = selectedItemId
		if (useLegacyNavigation == value) return
		useLegacyNavigation = value
		composeView.visibility = if (value) View.GONE else View.VISIBLE
		syncChildVisibility()
		background = if (value) legacyBackground else null
		elevation = if (value) legacyElevation else 0f
	}

	fun setComposeBadge(@IdRes itemId: Int, count: Int) {
		if (itemId == R.id.nav_feed) updates.value = count
	}

	private fun syncChildVisibility() {
		// BottomNavigationMenuView is @RestrictTo, so it is identified by exclusion instead.
		for (i in 0 until childCount) {
			val child = getChildAt(i)
			if (child !== composeView) {
				child.visibility = if (useLegacyNavigation) View.VISIBLE else View.GONE
			}
		}
	}

	companion object {

		const val MAX_RENDERED_ITEMS = 6
	}
}
