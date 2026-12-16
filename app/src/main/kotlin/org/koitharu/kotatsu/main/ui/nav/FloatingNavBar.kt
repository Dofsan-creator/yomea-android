package org.koitharu.kotatsu.main.ui.nav

import android.content.res.ColorStateList
import androidx.compose.foundation.border
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import android.widget.ImageView
import androidx.annotation.DrawableRes
import androidx.annotation.IdRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import org.koitharu.kotatsu.R

data class FloatingNavBarItem(
	@IdRes val id: Int,
	@StringRes val titleRes: Int,
	@DrawableRes val icon: Int,
	val badgeCount: Int = 0,
)

data class FloatingNavBarColors(
	val container: Int,
	val selectedContainer: Int,
	val selectedContent: Int,
	val unselectedContent: Int,
)

// Apply selection colours immediately. Only the label and continue button change width.
private val NavFade = tween<Float>(durationMillis = 100)
private val NavSize = tween<IntSize>(durationMillis = 150)

@Composable
fun FloatingNavBar(
	items: List<FloatingNavBarItem>,
	selectedId: Int,
	showLabels: Boolean,
	colors: FloatingNavBarColors,
	onItemSelected: (Int) -> Unit,
	onItemReselected: (Int) -> Unit,
	modifier: Modifier = Modifier,
	showContinue: Boolean = false,
	onContinueClick: () -> Unit = {},
) {
	if (items.isEmpty()) return
	val selectedTitle = stringResource(items.firstOrNull { it.id == selectedId }?.titleRes ?: items.first().titleRes)
	val labelStyle = MaterialTheme.typography.labelMedium
	val textMeasurer = rememberTextMeasurer()
	val density = LocalDensity.current
	val selectedLabelExtra = if (!showLabels) 0.dp else with(density) {
		textMeasurer.measure(text = selectedTitle, style = labelStyle).size.width.toDp()
	} + 8.dp

	BoxWithConstraints(
		modifier = modifier.fillMaxWidth(),
		contentAlignment = Alignment.Center,
	) {
		// 48dp per destination is the minimum accessible touch target. Calculate before composing
		// the children so a long translated label cannot consume the Continue button's width.
		val iconOnlyBarWidth = 16.dp +
			(48.dp * items.size) +
			(4.dp * (items.size - 1).coerceAtLeast(0))
		val continueWidth = 56.dp + 8.dp
		val stackContinue = showContinue && iconOnlyBarWidth + continueWidth > maxWidth
		val availableBarWidth = if (showContinue && !stackContinue) {
			maxWidth - continueWidth
		} else {
			maxWidth
		}
		val showSelectedLabel = showLabels &&
			iconOnlyBarWidth + selectedLabelExtra <= availableBarWidth

		if (stackContinue) {
			Column(
				horizontalAlignment = Alignment.End,
				verticalArrangement = Arrangement.spacedBy(4.dp),
			) {
				FloatingContinueVisibility(
					visible = true,
					colors = colors,
					onContinueClick = onContinueClick,
				)
				FloatingNavItemsSurface(
					items = items,
					selectedId = selectedId,
					showSelectedLabel = showSelectedLabel,
					colors = colors,
					onItemSelected = onItemSelected,
					onItemReselected = onItemReselected,
				)
			}
		} else {
			Row(
				modifier = Modifier.wrapContentWidth(),
				horizontalArrangement = Arrangement.spacedBy(8.dp),
				verticalAlignment = Alignment.CenterVertically,
			) {
				FloatingNavItemsSurface(
					items = items,
					selectedId = selectedId,
					showSelectedLabel = showSelectedLabel,
					colors = colors,
					onItemSelected = onItemSelected,
					onItemReselected = onItemReselected,
				)
				FloatingContinueVisibility(
					visible = showContinue,
					colors = colors,
					onContinueClick = onContinueClick,
				)
			}
		}
	}
}

@Composable
private fun FloatingNavItemsSurface(
	items: List<FloatingNavBarItem>,
	selectedId: Int,
	showSelectedLabel: Boolean,
	colors: FloatingNavBarColors,
	onItemSelected: (Int) -> Unit,
	onItemReselected: (Int) -> Unit,
) {
	val shape = RoundedCornerShape(32.dp)
	val glass = remember(colors.container) {
		Brush.linearGradient(listOf(Color(0xF441365C), Color(colors.container), Color(0xF3302852)))
	}
	val rim = remember {
		Brush.verticalGradient(listOf(Color(0xBCFFFFFF), Color(0x33968CD5), Color(0x887F6CBE)))
	}
	Surface(
		modifier = Modifier.wrapContentWidth().shadow(7.dp, shape)
			.background(glass, shape).border(1.dp, rim, shape),
		shape = shape,
		color = Color.Transparent,
		contentColor = Color.White,
	) {
		Row(
			modifier = Modifier
				.heightIn(min = 64.dp)
				.padding(horizontal = 8.dp, vertical = 8.dp),
			horizontalArrangement = Arrangement.spacedBy(4.dp),
			verticalAlignment = Alignment.CenterVertically,
		) {
			items.forEach { item ->
				FloatingNavItem(
					item = item,
					selected = item.id == selectedId,
					showLabel = showSelectedLabel,
					colors = colors,
					onClick = {
						if (item.id == selectedId) {
							onItemReselected(item.id)
						} else {
							onItemSelected(item.id)
						}
					},
				)
			}
		}
	}
}

@Composable
private fun FloatingContinueVisibility(
	visible: Boolean,
	colors: FloatingNavBarColors,
	onContinueClick: () -> Unit,
) {
	AnimatedVisibility(
		visible = visible,
		enter = fadeIn(animationSpec = NavFade) +
			expandHorizontally(animationSpec = NavSize, expandFrom = Alignment.Start),
		exit = fadeOut(animationSpec = NavFade) +
			shrinkHorizontally(animationSpec = NavSize, shrinkTowards = Alignment.Start),
	) {
		FloatingContinueButton(colors = colors, onClick = onContinueClick)
	}
}

@Composable
private fun FloatingContinueButton(
	colors: FloatingNavBarColors,
	onClick: () -> Unit,
) {
	val container = Color(0xFFB3F7EA)
	val content = Color(colors.container).copy(alpha = 1f)
	val label = stringResource(R.string._continue)
	Surface(
		onClick = onClick,
		shape = CircleShape,
		color = container,
		contentColor = content,
		modifier = Modifier
			.size(56.dp)
			.semantics { contentDescription = label },
	) {
		Box(contentAlignment = Alignment.Center) {
			Icon(
				painter = painterResource(R.drawable.ic_read),
				contentDescription = null,
				tint = content,
				modifier = Modifier.size(24.dp),
			)
		}
	}
}

@Composable
private fun FloatingNavItem(
	item: FloatingNavBarItem,
	selected: Boolean,
	showLabel: Boolean,
	colors: FloatingNavBarColors,
	onClick: () -> Unit,
) {
	val content = Color(if (selected) colors.selectedContent else colors.unselectedContent)
	val lens = remember(colors.selectedContainer) {
		Brush.linearGradient(listOf(Color(0xFFAB92FF), Color(colors.selectedContainer), Color(0xFF532CB7)))
	}
	val title = stringResource(item.titleRes)
	val interactionSource = remember { MutableInteractionSource() }

	Box(
		modifier = Modifier
			.height(48.dp)
			.widthIn(min = 48.dp)
			.then(if (selected) Modifier.background(lens, CircleShape)
				.border(1.dp, Color(0x66FFFFFF), CircleShape) else Modifier)
			.clickable(
				interactionSource = interactionSource,
				indication = null,
				onClick = onClick,
			)
			.semantics {
				this.selected = selected
				role = Role.Tab
				contentDescription = title
			},
		contentAlignment = Alignment.Center,
	) {
		Row(
			modifier = Modifier.padding(horizontal = 12.dp),
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.Center,
		) {
			BadgedBox(
				badge = {
					if (item.badgeCount > 0) {
						Badge { Text(text = if (item.badgeCount > 99) "99+" else item.badgeCount.toString()) }
					} else if (item.badgeCount < 0) {
						Badge()
					}
				},
			) {
				NavIcon(
					resId = item.icon,
					selected = selected,
					tint = content,
					modifier = Modifier.size(24.dp),
				)
			}
			AnimatedVisibility(
				visible = selected && showLabel,
				enter = expandHorizontally(animationSpec = NavSize, expandFrom = Alignment.Start) +
					fadeIn(animationSpec = NavFade),
				exit = shrinkHorizontally(animationSpec = NavSize, shrinkTowards = Alignment.Start) +
					fadeOut(animationSpec = NavFade),
			) {
				Text(
					text = title,
					color = content,
					style = MaterialTheme.typography.labelMedium,
					maxLines = 1,
					// The badge hangs off the icon without taking up any room of its own, so a wide one needs the gap
						modifier = Modifier.padding(
							start = when {
								item.badgeCount > 99 -> 22.dp
								item.badgeCount > 9 -> 16.dp
								else -> 8.dp
							},
						),
				)
			}
		}
	}
}

private val StateChecked = intArrayOf(android.R.attr.state_checked)
private val StateUnchecked = intArrayOf(-android.R.attr.state_checked)

/**
 * Hosts a real [ImageView] so the nav icons' `<animated-selector>` transitions actually run.
 * Painting an AnimatedVectorDrawable through a Compose Painter does not reliably drive the platform
 * animator; an ImageView does, because that is the path the native BottomNavigationView uses.
 * [selected] drives the drawable state, which is what triggers the morph between the two items.
 */
@Composable
private fun NavIcon(
	@DrawableRes resId: Int,
	selected: Boolean,
	tint: Color,
	modifier: Modifier = Modifier,
) {
	AndroidView(
		modifier = modifier,
		factory = { ctx ->
			ImageView(ctx).apply {
				scaleType = ImageView.ScaleType.FIT_CENTER
				setImageResource(resId)
				// Prime the state without a transition, so the morph does not fire on first paint.
				setImageState(IntArray(0), false)
				jumpDrawablesToCurrentState()
			}
		},
		update = { imageView ->
			val targetResId = when {
				resId == R.drawable.ic_explore_selector && selected -> R.drawable.ic_explore_checked
				resId == R.drawable.ic_explore_selector -> R.drawable.ic_explore_normal
				else -> resId
			}
			val resourceChanged = imageView.tag != targetResId
			if (resourceChanged) {
				imageView.setImageResource(targetResId)
				imageView.tag = targetResId
			}
			if (resourceChanged || imageView.isSelected != selected) {
				imageView.isSelected = selected
				imageView.isActivated = selected
				imageView.setImageState(if (selected) StateChecked else StateUnchecked, false)
			}
			val tintColor = tint.toArgb()
			if (resourceChanged || imageView.imageTintList?.defaultColor != tintColor) {
				imageView.imageTintList = ColorStateList.valueOf(tintColor)
			}
		},
	)
}
