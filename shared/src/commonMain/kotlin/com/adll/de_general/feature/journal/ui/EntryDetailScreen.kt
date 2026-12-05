package com.adll.de_general.feature.journal.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.adll.de_general.core.ui.theme.MindfulScribeTheme
import com.adll.de_general.core.ui.theme.MindfulShapes
import com.adll.de_general.core.ui.theme.MindfulTheme
import com.adll.de_general.feature.journal.domain.JournalEntry
import com.adll.de_general.feature.journal.domain.decodeTags
import com.adll.de_general.feature.journal.domain.formatDay
import com.adll.de_general.feature.journal.domain.formatTime
import com.adll.de_general.feature.journal.domain.journalMoodOrNull
import com.adll.de_general.feature.journal.ui.components.DeleteEntryDialog
import com.adll.de_general.feature.journal.ui.components.MoodDotLabel
import kotlinx.datetime.TimeZone

/**
 * One entry, in full.
 *
 * The archive cuts every body at six lines, so before this screen existed anything longer could be
 * written and never read again. Here nothing is cut.
 *
 * Takes state and callbacks, never a `NavController` — the same contract as every screen in this
 * app. There is no view model of its own: the graph hands it an entry out of the archive's
 * [JournalViewModel], which observes the database, so an edit made in the composer shows up here
 * the moment it is saved.
 *
 * [entry] is null while the archive is still loading, and after the entry has been deleted; the
 * graph pops this screen in the second case, and the page draws nothing for the moment either
 * lasts.
 *
 * Text buttons in the top bar, for the reason `CreateJournalScreen` gives: `MindfulIcons` has no
 * back glyph, and Edit and Delete read more plainly as words.
 */
@Composable
fun EntryDetailScreen(
    entry: JournalEntry?,
    zone: TimeZone,
    confirmingDelete: Boolean,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onRequestDelete: () -> Unit,
    onCancelDelete: () -> Unit,
    onConfirmDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = MindfulTheme.spacing

    Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        // safeDrawing, not safeContent: the latter unions in systemGestures and silently adds
        // ~40dp per side on gesture-navigation phones. No FloatingNavBar reserve either — the bar
        // is not drawn on this route (`selectedTab` matches nothing).
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            TopBar(
                canAct = entry != null,
                onBack = onBack,
                onEdit = onEdit,
                onDelete = onRequestDelete,
            )

            if (entry != null) {
                EntryBody(
                    entry = entry,
                    zone = zone,
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = spacing.margin, vertical = spacing.lg),
                )
            }
        }
    }

    if (confirmingDelete) {
        DeleteEntryDialog(onCancel = onCancelDelete, onConfirm = onConfirmDelete)
    }
}

/** Back on the left; Delete and Edit on the right, Edit as the one filled pill. */
@Composable
private fun TopBar(
    canAct: Boolean,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val spacing = MindfulTheme.spacing

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = spacing.sm, vertical = spacing.sm),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = onBack) {
            Text("Back", style = MaterialTheme.typography.labelLarge)
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onDelete, enabled = canAct) {
                Text("Delete", style = MaterialTheme.typography.labelLarge)
            }
            Button(onClick = onEdit, enabled = canAct, shape = MindfulShapes.full) {
                Text("Edit", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun EntryBody(
    entry: JournalEntry,
    zone: TimeZone,
    modifier: Modifier = Modifier,
) {
    val spacing = MindfulTheme.spacing
    val mood = journalMoodOrNull(entry.mood)
    val tags = decodeTags(entry.tags)

    Column(modifier, verticalArrangement = Arrangement.spacedBy(spacing.lg)) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            // The full date, not "Today": this page is about one entry, and is read long after.
            Text(
                "${formatDay(entry.timestamp, zone)} · ${formatTime(entry.timestamp, zone)}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.secondary,
            )
            // No "Untitled" stand-in: a title is the person's own label, and the archive card
            // simply leaves it out too.
            if (entry.title != null) {
                Text(entry.title, style = MaterialTheme.typography.displayMedium)
            }
            if (mood != null) {
                MoodDotLabel(mood)
            }
        }

        // headlineSmall, the composer's body style, so an entry reads back the way it was written.
        Text(entry.rawText, style = MaterialTheme.typography.headlineSmall)

        if (tags.isNotEmpty()) {
            Text(
                tags.joinToString(" ") { "#$it" },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 08:45 PM on Thursday 22 October 2026 in `America/New_York`, as in `JournalScreen`'s preview. */
private const val PREVIEW_NOW = 1_792_716_300_000L

@Preview
@Composable
private fun EntryDetailScreenPreview() {
    MindfulScribeTheme {
        EntryDetailScreen(
            entry = JournalEntry(
                id = 2,
                rawText = "Slept badly, but the walk helped. Took the long way past the river " +
                    "and stopped to watch the herons for a while.\n\nHome by eight.",
                timestamp = PREVIEW_NOW,
                title = "The long way home",
                mood = "Calm",
                tags = "walking\nquiet",
            ),
            zone = TimeZone.of("America/New_York"),
            confirmingDelete = false,
            onBack = {},
            onEdit = {},
            onRequestDelete = {},
            onCancelDelete = {},
            onConfirmDelete = {},
        )
    }
}
