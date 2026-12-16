package org.koitharu.kotatsu.main.ui.nav

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.koitharu.kotatsu.R

private data class Destination(val id: Int, val title: Int, val icon: Int)

private val dock = listOf(
	Destination(R.id.nav_history, R.string.amethyst_home, R.drawable.amethyst_home),
	Destination(R.id.nav_explore, R.string.amethyst_browse, R.drawable.amethyst_browse),
	Destination(R.id.amethyst_index, R.string.amethyst_index, R.drawable.amethyst_index),
	Destination(R.id.nav_feed, R.string.amethyst_updates, R.drawable.amethyst_updates),
	Destination(R.id.nav_favorites, R.string.amethyst_collection, R.drawable.amethyst_collection),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FloatingNavBar(selectedId: Int, updates: Int, onSelect: (Int) -> Unit) {
	val night = isSystemInDarkTheme()
	val ink = if (night) Color(0xFFF5F1FF) else Color(0xFF211733)
	val accent = if (night) Color(0xFFCFBEFF) else Color(0xFF57319F)
	val fill = if (night) Color(0xF1211A2E) else Color(0xF5F5F2FA)
	val rim = Brush.verticalGradient(listOf(Color(0xAEFFFFFF), Color(0x524F4075), Color(0x807963B4)))
	Row(
		Modifier.width(282.dp).height(58.dp).shadow(6.dp, CircleShape)
			.background(fill, CircleShape).border(1.dp, rim, CircleShape).padding(horizontal = 6.dp),
		verticalAlignment = Alignment.CenterVertically,
	) {
		dock.forEach { item ->
			val hub = item.id == R.id.amethyst_index
			val active = item.id == selectedId
			val label = stringResource(item.title)
			val indicator by animateColorAsState(
				if (active) accent.copy(alpha = 0.17f) else Color.Transparent,
				tween(180), label = "selection",
			)
			Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
				TooltipBox(
					positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
					tooltip = { PlainTooltip { Text(label) } },
					state = rememberTooltipState(),
				) {
					Box(
						Modifier.fillMaxWidth().height(52.dp)
							.semantics {
								contentDescription = label
								if (!hub) selected = active
							}
							.clickable(role = if (hub) Role.Button else Role.Tab) { onSelect(item.id) },
						contentAlignment = Alignment.Center,
					) {
						val disc = if (hub) {
							Modifier.size(42.dp).shadow(4.dp, CircleShape)
								.background(Brush.linearGradient(listOf(Color(0xFFA983FF), Color(0xFF5B2BC6))), CircleShape)
								.border(1.dp, rim, CircleShape)
						} else Modifier.size(40.dp).background(indicator, CircleShape)
						Box(disc, contentAlignment = Alignment.Center) {
							Icon(painterResource(item.icon), null, Modifier.size(22.dp),
								tint = if (hub) Color.White else if (active) accent else ink)
						}
						if (item.id == R.id.nav_feed && updates > 0) {
							Badge(Modifier.align(Alignment.TopEnd).padding(top = 2.dp),
								containerColor = Color(0xFF6840B7), contentColor = Color.White) {
								Text(if (updates > 99) "99+" else updates.toString(), fontSize = 10.sp, maxLines = 1)
							}
						}
					}
				}
			}
		}
	}
}
