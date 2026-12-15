@file:Suppress("FunctionName")

package dev.ririxi.bunnylock.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.WideNavigationRail
import androidx.compose.material3.WideNavigationRailItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
fun TabRail(
    selected: Tab,
    onSelect: (Tab) -> Unit,
    windowInsets: WindowInsets,
) {
    WideNavigationRail(windowInsets = windowInsets) {
        Tab.entries.forEach { tab ->
            WideNavigationRailItem(
                selected = selected == tab,
                onClick = { onSelect(tab) },
                icon = { Icon(tab.icon, contentDescription = null) },
                label = { Text(stringResource(tab.label)) },
                railExpanded = false,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun FloatingTabBar(
    selected: Tab,
    onSelect: (Tab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier.pointerInput(Unit) {}.padding(FLOATING_BAR_TOUCH_GUARD)) {
        HorizontalFloatingToolbar(
            expanded = true,
            contentPadding = PaddingValues(horizontal = BAR_EDGE_PADDING),
            modifier = Modifier.height(FLOATING_BAR_HEIGHT).selectableGroup(),
        ) {
            Tab.entries.forEach { tab ->
                FloatingTabItem(tab, selected = tab == selected, onSelect = { onSelect(tab) })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RowScope.FloatingTabItem(
    tab: Tab,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val shapes = ToggleButtonDefaults.shapesFor(PILL_HEIGHT).copy(checkedShape = CircleShape)
    val label = stringResource(tab.label)
    val select by rememberUpdatedState(onSelect)
    val interactions = remember { MutableInteractionSource() }
    val pill = remember { mutableStateOf<LayoutCoordinates?>(null) }
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier
                .then(if (selected) Modifier.weight(1f, fill = false) else Modifier)
                .fillMaxHeight()
                .clearAndSetSemantics {
                    role = Role.Tab
                    this.selected = selected
                    contentDescription = label
                    onClick(label) {
                        select()
                        true
                    }
                },
    ) {
        ToggleButton(
            checked = selected,
            onCheckedChange = { select() },
            shapes = shapes,
            colors =
                ToggleButtonDefaults.colors(
                    containerColor = Color.Transparent,
                    contentColor = scheme.onSurfaceVariant,
                    checkedContainerColor = scheme.secondaryContainer,
                    checkedContentColor = scheme.onSecondaryContainer,
                ),
            contentPadding = PaddingValues(horizontal = PILL_PADDING),
            interactionSource = interactions,
            modifier = Modifier.padding(horizontal = PILL_GAP).onPlaced { pill.value = it }.height(PILL_HEIGHT),
        ) {
            Icon(tab.icon, contentDescription = null)
            AnimatedVisibility(
                visible = selected,
                enter = expandHorizontally(motion.defaultSpatialSpec()) + fadeIn(motion.defaultEffectsSpec()),
                exit = shrinkHorizontally(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec()),
            ) {
                Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 8.dp))
            }
        }
        Spacer(
            Modifier.matchParentSize().pointerInput(interactions) {
                detectTapGestures(
                    onPress = { position ->
                        val press = PressInteraction.Press(pill.value?.pressPosition(position) ?: position)
                        interactions.emit(press)
                        interactions.emit(if (tryAwaitRelease()) PressInteraction.Release(press) else PressInteraction.Cancel(press))
                    },
                    onTap = { select() },
                )
            },
        )
    }
}

private fun LayoutCoordinates.pressPosition(slotPosition: Offset): Offset {
    val slot = parentLayoutCoordinates
    if (slot === null || !isAttached) return slotPosition
    val local = localPositionOf(slot, slotPosition)
    return Offset(local.x.coerceIn(0f, size.width.toFloat()), local.y.coerceIn(0f, size.height.toFloat()))
}

internal val FLOATING_BAR_HEIGHT = 68.dp
internal val FLOATING_BAR_TOUCH_GUARD = 8.dp
private val BAR_EDGE_PADDING = 4.dp
private val PILL_HEIGHT = 44.dp
private val PILL_PADDING = 10.dp
private val PILL_GAP = 2.dp
