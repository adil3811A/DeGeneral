package com.adll.de_general.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.tappableElement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.adll.de_general.core.ui.icons.AutoStories
import com.adll.de_general.core.ui.icons.ChatBubble
import com.adll.de_general.core.ui.icons.Edit
import com.adll.de_general.core.ui.icons.MindfulIcons
import com.adll.de_general.core.ui.icons.Settings
import com.adll.de_general.core.ui.theme.MindfulScribeTheme
import com.adll.de_general.core.ui.theme.MindfulShapes
import com.adll.de_general.core.ui.theme.MindfulTheme

/**
 * One destination in a [FloatingNavBar], or the bar's single trailing action.
 *
 * Deliberately route-agnostic: `core` never imports `feature`, and a bar that named `Journal` or
 * `Settings` would have to. Whoever knows the routes builds these — see
 * `navigation/MainNavBar.kt`.
 */
@Immutable
data class NavBarItem(
    val icon: ImageVector,
    val label: String,
    val selected: Boolean = false,
    val onClick: () -> Unit,
)

/**
 * The app's bottom navigation: a floating pill of [items] with [action] riding beside it.
 *
 * Material 3's own `HorizontalFloatingToolbar`, dressed in the Mindful Scribe tier. The FAB
 * overload is the one that matches the design: it lays the action button out *beside* the capsule
 * with a gap, rather than inside it, which is how the Stitch showcase draws the pencil button.
 *
 * One implementation for both platforms. `HorizontalFloatingToolbar` is declared in material3's
 * own `commonMain`, so there is nothing for an `expect`/`actual` to buy here — the bar is the same
 * object on Android and iOS, and previewing it on Android previews what iOS will draw.
 *
 * Nothing here needs an experimental opt-in: `HorizontalFloatingToolbar` is plain public API in
 * material3 1.12.0-alpha03.
 *
 * Two limits worth knowing before changing it:
 *
 * - **[modifier] carries position and insets only, never a width.** The toolbar measures itself
 *   from its content and ignores an imposed width; hand it `fillMaxWidth()` and it sits in the
 *   left-hand corner of a full-width node.
 * - **It is not frosted.** The design puts a blurred backdrop behind the capsule, and Compose
 *   Multiplatform has no portable backdrop blur — the gap `MindfulTier.bar` already documents in
 *   `Elevation.kt`. The container is a flat tonal fill instead.
 *
 * The bar floats over content rather than reserving space, so a scrolling screen has to leave
 * [FloatingNavBarDefaults.ContentInset] free at its bottom or the bar will sit on its last row.
 */
@Composable
fun FloatingNavBar(
    items: List<NavBarItem>,
    action: NavBarItem,
    modifier: Modifier = Modifier,
) {
    val barShadow = MindfulTheme.elevation.bar.shadow

    HorizontalFloatingToolbar(
        expanded = true,
        floatingActionButton = {
            FloatingToolbarDefaults.StandardFloatingActionButton(
                onClick = action.onClick,
                shape = MaterialTheme.shapes.small,
            ) {
                Icon(action.icon, contentDescription = action.label)
            }
        },
        modifier = modifier,
        colors = FloatingToolbarDefaults.standardFloatingToolbarColors(
            toolbarContainerColor = MindfulTheme.elevation.bar.container,
            toolbarContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            fabContainerColor = MaterialTheme.colorScheme.primaryFixed,
            fabContentColor = MaterialTheme.colorScheme.onPrimaryFixed,
        ),
        shape = MindfulShapes.full,
        expandedShadowElevation = barShadow,
        collapsedShadowElevation = barShadow,
    ) {
        items.forEach { ToolbarTab(it) }
    }
}

/**
 * One tab: a tinted pill behind the icon when selected, label underneath.
 *
 * Fixed width, never `Modifier.weight` — see [FloatingNavBarDefaults.TabWidth] for why that does
 * not work here. `selectable` rather than `clickable` so TalkBack announces "selected" instead of
 * leaving the user to infer it from a colour.
 */
@Composable
private fun ToolbarTab(item: NavBarItem) {
    val spacing = MindfulTheme.spacing

    Column(
        modifier = Modifier
            .width(FloatingNavBarDefaults.TabWidth)
            .clip(MindfulShapes.full)
            .selectable(
                selected = item.selected,
                role = Role.Tab,
                onClick = item.onClick,
            )
            .padding(vertical = spacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(spacing.xs),
    ) {
        Surface(
            modifier = Modifier.size(
                width = FloatingNavBarDefaults.IndicatorWidth,
                height = FloatingNavBarDefaults.IndicatorHeight,
            ),
            shape = MindfulShapes.full,
            color = if (item.selected) {
                MaterialTheme.colorScheme.primaryFixed
            } else {
                Color.Transparent
            },
            contentColor = if (item.selected) {
                MaterialTheme.colorScheme.onPrimaryFixed
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    item.icon,
                    contentDescription = null,
                    modifier = Modifier.size(FloatingNavBarDefaults.IconSize),
                )
            }
        }
        Text(
            text = item.label,
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center,
            color = if (item.selected) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
    }
}

object FloatingNavBarDefaults {
    /**
     * The row's height. Material lays the toolbar-plus-FAB out at the large FAB's 80dp whatever
     * the content, with the 72dp capsule centred in it — so about 4dp of this is empty above and
     * below the capsule.
     */
    internal val BarHeight: Dp = 80.dp

    /** Room between the bar's top and a screen's last row, so a card never looks pinned to it. */
    internal val ContentGap: Dp = 8.dp

    /** How far above the system's buttons the bar sits on a 3-button phone. */
    val ScreenOffset: Dp = 8.dp

    /**
     * Where the bar's bottom edge sits, measured up from the bottom of the window.
     *
     * Not simply "above the navigation bar", which is what left a band of dead space under it on
     * gesture-navigation phones. The two navigation modes differ in what the bottom strip is:
     *
     *  - **3-button:** the strip holds buttons, so it is a `tappableElement` inset and the bar
     *    must stay off it — [ScreenOffset] above the buttons.
     *  - **Gesture:** the strip holds only the home handle and is not tappable (`tappableElement`
     *    is zero), so the bar comes down to rest directly on top of it. Lower than that and the
     *    handle would be drawn over the bar.
     *
     * Hence the larger of the two. On iOS the home indicator plays the gesture strip's part.
     */
    val BottomOffset: Dp
        @Composable get() {
            val density = LocalDensity.current
            val navigationBars = WindowInsets.navigationBars.getBottom(density)
            val tappable = WindowInsets.tappableElement.getBottom(density)
            return with(density) {
                maxOf(navigationBars, tappable + ScreenOffset.roundToPx()).toDp()
            }
        }

    /**
     * How much bottom padding a screen owes the bar.
     *
     * Screens pad themselves with `safeDrawing`, which already keeps them above the system
     * navigation strip, so this is only what the bar adds above that: its offset, its height and
     * [ContentGap], less the strip the screen has already stepped over. It follows [BottomOffset],
     * so a screen leaves exactly as much room as the bar takes on this phone and no more.
     */
    val ContentInset: Dp
        @Composable get() {
            val navigationBars = with(LocalDensity.current) {
                WindowInsets.navigationBars.getBottom(this).toDp()
            }
            return (BottomOffset + BarHeight + ContentGap - navigationBars).coerceAtLeast(0.dp)
        }

    /**
     * One tab's width.
     *
     * Fixed rather than a `Modifier.weight`, and that is not a style preference. The toolbar puts
     * its content inside a `horizontalScroll`, which measures children with an infinite max width;
     * `RowColumnMeasurePolicy` then falls back to the *minimum* width when dividing weights, which
     * is zero. Weighted tabs come out zero-wide and the capsule vanishes, leaving only the FAB.
     *
     * 72dp across three tabs puts the bar just about at the width of a phone screen between the
     * margins, and leaves it a centred island on anything wider.
     */
    internal val TabWidth: Dp = 72.dp

    /** The tinted pill behind a selected item's icon. */
    internal val IndicatorWidth: Dp = 48.dp
    internal val IndicatorHeight: Dp = 28.dp

    /** Icon size inside that pill. Material Symbols are drawn on a 24dp box. */
    internal val IconSize: Dp = 20.dp
}

/**
 * The bar on its own.
 *
 * Worth having: there is no emulator on the machine this was written on, so the preview pane is
 * the first place the capsule can be seen to have width at all.
 */
@Preview
@Composable
private fun FloatingNavBarPreview() {
    MindfulScribeTheme {
        FloatingNavBar(
            items = listOf(
                NavBarItem(MindfulIcons.ChatBubble, "Chat") {},
                NavBarItem(MindfulIcons.AutoStories, "Journal", selected = true) {},
                NavBarItem(MindfulIcons.Settings, "Settings") {},
            ),
            action = NavBarItem(MindfulIcons.Edit, "New entry") {},
        )
    }
}
