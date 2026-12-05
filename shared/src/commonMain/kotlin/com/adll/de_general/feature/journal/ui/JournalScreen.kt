package com.adll.de_general.feature.journal.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.adll.de_general.core.ui.components.FloatingNavBarDefaults
import com.adll.de_general.core.ui.components.SectionCard
import com.adll.de_general.core.ui.icons.ErrorCircle
import com.adll.de_general.core.ui.icons.MindfulIcons
import com.adll.de_general.core.ui.icons.Search
import com.adll.de_general.core.ui.theme.MindfulScribeTheme
import com.adll.de_general.core.ui.theme.MindfulShapes
import com.adll.de_general.core.ui.theme.MindfulTheme
import com.adll.de_general.feature.journal.domain.DateAnchor
import com.adll.de_general.feature.journal.domain.JournalEntry
import com.adll.de_general.feature.journal.domain.decodeTags
import com.adll.de_general.feature.journal.domain.formatDayLabel
import com.adll.de_general.feature.journal.domain.formatShortDay
import com.adll.de_general.feature.journal.domain.formatTime
import com.adll.de_general.feature.journal.domain.journalMoodOrNull
import com.adll.de_general.feature.journal.ui.components.DeleteEntryDialog
import com.adll.de_general.feature.journal.ui.components.JournalDatePickerDialog
import com.adll.de_general.feature.journal.ui.components.MoodDotLabel
import com.adll.de_general.feature.journal.ui.components.PresetChip
import kotlinx.datetime.TimeZone

private val ErrorIconSize: Dp = 20.dp

/** Matches the error icon: a glyph that sits beside a line of body text. */
private val SearchIconSize: Dp = 20.dp

/**
 * What has been written.
 *
 * Takes state and callbacks, never a `NavController` and never the repository — which is what keeps
 * it previewable. Writing is not here: the pencil button pushes
 * [com.adll.de_general.navigation.CreateJournal], a full screen of its own.
 *
 * Rows carry a real date, read from the entry's own timestamp against the zone and clock on the
 * state. Nothing here is derived from what time it happens to be when a composable runs.
 */
@Composable
fun JournalScreen(
    state: JournalUiState,
    onOpen: (Long) -> Unit,
    onRequestDelete: (JournalEntry) -> Unit,
    onCancelDelete: () -> Unit,
    onConfirmDelete: () -> Unit,
    onDismissError: () -> Unit,
    onFilterChange: (DateAnchor?) -> Unit,
    onQueryChange: (String) -> Unit,
    onShowAll: () -> Unit,
    onOpenDatePicker: () -> Unit,
    onDismissDatePicker: () -> Unit,
    onDatePicked: (Long?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = MindfulTheme.spacing

    Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier
                // safeDrawing, not safeContent: safeContent unions in systemGestures and
                // silently doubles the horizontal inset on gesture-navigation phones.
                .safeDrawingPadding()
                .padding(horizontal = spacing.margin, vertical = spacing.lg),
            verticalArrangement = Arrangement.spacedBy(spacing.lg),
        ) {
            Text("Your journal", style = MaterialTheme.typography.displayMedium)

            if (state.errorMessage != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        MindfulIcons.ErrorCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(ErrorIconSize),
                    )
                    Text(
                        state.errorMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onDismissError) {
                        Text("Dismiss", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            // Only once there is something to narrow down. An empty journal gets its own message
            // and no controls that would filter nothing.
            if (!state.loading && !state.isEmpty) {
                SearchField(query = state.query, onQueryChange = onQueryChange)
                DateFilterRow(
                    filter = state.filter,
                    onFilterChange = onFilterChange,
                    onPickDate = onOpenDatePicker,
                )
            }

            when {
                state.loading -> Unit

                state.isEmpty -> Text(
                    "Nothing written yet. The first entry is the hardest.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                state.isFilteredEmpty -> Column(
                    verticalArrangement = Arrangement.spacedBy(spacing.sm),
                ) {
                    Text(
                        state.filteredEmptyMessage.orEmpty(),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = onShowAll) {
                        Text("Show all", style = MaterialTheme.typography.labelLarge)
                    }
                }

                else -> LazyColumn(
                    // The bottom bar floats over this screen rather than reserving space, so the
                    // last card has to be told to stop short of it.
                    contentPadding = PaddingValues(
                        bottom = FloatingNavBarDefaults.ContentInset,
                    ),
                    verticalArrangement = Arrangement.spacedBy(spacing.md),
                ) {
                    items(state.visibleEntries, key = { it.id }) { entry ->
                        EntryCard(
                            entry = entry,
                            nowMillis = state.nowMillis,
                            zone = state.zone,
                            onOpen = { onOpen(entry.id) },
                            onDelete = { onRequestDelete(entry) },
                        )
                    }
                }
            }
        }
    }

    if (state.pickingDate) {
        JournalDatePickerDialog(
            initialDate = state.pickerDate,
            nowMillis = state.nowMillis,
            zone = state.zone,
            confirmLabel = "Show this day",
            onDismiss = onDismissDatePicker,
            onPicked = onDatePicked,
        )
    }

    if (state.pendingDelete != null) {
        DeleteEntryDialog(onCancel = onCancelDelete, onConfirm = onConfirmDelete)
    }
}

/**
 * The search pill. Same construction as the chat composer — a `BasicTextField` in a full-radius
 * surface with a hand-rolled placeholder — at the card tier rather than the floating one, because
 * it sits in the page rather than over it.
 *
 * Clear is always drawn and only enabled when there is something to clear, so the field does not
 * change height the moment someone starts typing. The keyboard's search key just closes the
 * keyboard: the list already filters as each letter is typed.
 */
@Composable
private fun SearchField(query: String, onQueryChange: (String) -> Unit) {
    val spacing = MindfulTheme.spacing
    val tier = MindfulTheme.elevation.card
    val focusManager = LocalFocusManager.current

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MindfulShapes.full,
        color = tier.container,
        shadowElevation = tier.shadow,
    ) {
        Row(
            modifier = Modifier.padding(start = spacing.md, end = spacing.xs),
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                MindfulIcons.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(SearchIconSize),
            )
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) {
                    Text(
                        "Search your journal",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.outline,
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = LocalTextStyle.current.merge(
                        MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                )
            }
            TextButton(onClick = { onQueryChange("") }, enabled = query.isNotEmpty()) {
                Text("Clear", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/**
 * All · Today · Yesterday · Pick a date — the composer's date pills plus a way back to everything.
 *
 * Once a date is picked, the last pill names it, so the active filter is readable without opening
 * anything; tapping it again reopens the picker on that day. Scrolls sideways rather than wrapping,
 * so a narrow phone or large font keeps the row one line tall.
 */
@Composable
private fun DateFilterRow(
    filter: DateAnchor?,
    onFilterChange: (DateAnchor?) -> Unit,
    onPickDate: () -> Unit,
) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(MindfulTheme.spacing.sm),
    ) {
        PresetChip("All", selected = filter == null, onClick = { onFilterChange(null) })
        PresetChip(
            "Today",
            selected = filter == DateAnchor.Today,
            onClick = { onFilterChange(DateAnchor.Today) },
        )
        PresetChip(
            "Yesterday",
            selected = filter == DateAnchor.Yesterday,
            onClick = { onFilterChange(DateAnchor.Yesterday) },
        )
        PresetChip(
            if (filter is DateAnchor.On) formatShortDay(filter.date) else "Pick a date",
            selected = filter is DateAnchor.On,
            onClick = onPickDate,
        )
    }
}

@Composable
private fun EntryCard(
    entry: JournalEntry,
    nowMillis: Long,
    zone: TimeZone,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    val spacing = MindfulTheme.spacing
    val mood = journalMoodOrNull(entry.mood)
    val tags = decodeTags(entry.tags)

    // The whole card opens the entry — the body is cut at six lines here, so this is the only way
    // to read the rest. Clipped first so the ripple follows the card's corners; safe because the
    // card tier has no shadow for the clip to cut off.
    SectionCard(
        Modifier
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClickLabel = "Open entry", onClick = onOpen),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "${formatDayLabel(entry.timestamp, nowMillis, zone)} · " +
                    formatTime(entry.timestamp, zone),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            if (mood != null) {
                MoodDotLabel(mood)
            }
        }

        if (entry.title != null) {
            Text(entry.title, style = MaterialTheme.typography.headlineSmall)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            verticalAlignment = Alignment.Top,
        ) {
            Text(
                entry.rawText,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 6,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            // Its own click target inside the clickable card, so a tap here deletes (after asking)
            // rather than opening the entry.
            //
            // A text button. MindfulIcons now has a trash glyph (Delete, added for the chat's
            // clear button); switching this card to it is a design choice left for later.
            TextButton(onClick = onDelete) {
                Text("Delete", style = MaterialTheme.typography.labelLarge)
            }
        }

        if (tags.isNotEmpty()) {
            Text(
                tags.joinToString(" ") { "#$it" },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * 08:45 PM on Thursday 22 October 2026 in `America/New_York` — a real instant, checked, so the
 * preview renders a weekday that actually matches the date. `0L` would have read "Jan 1, 1970".
 */
private const val PREVIEW_NOW = 1_792_716_300_000L

private val PreviewZone = TimeZone.of("America/New_York")

@Preview
@Composable
private fun JournalScreenPreview() {
    MindfulScribeTheme {
        JournalScreen(
            state = JournalUiState(
                loading = false,
                nowMillis = PREVIEW_NOW,
                zone = PreviewZone,
                entries = listOf(
                    JournalEntry(
                        id = 2,
                        rawText = "Slept badly, but the walk helped.",
                        timestamp = PREVIEW_NOW,
                        title = "The long way home",
                        mood = "Calm",
                        tags = "walking\nquiet",
                    ),
                    JournalEntry(id = 1, rawText = "First entry.", timestamp = PREVIEW_NOW - 86_400_000L),
                ),
            ),
            onOpen = {},
            onRequestDelete = {},
            onCancelDelete = {},
            onConfirmDelete = {},
            onDismissError = {},
            onFilterChange = {},
            onQueryChange = {},
            onShowAll = {},
            onOpenDatePicker = {},
            onDismissDatePicker = {},
            onDatePicked = {},
        )
    }
}
