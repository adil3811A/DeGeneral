package com.adll.de_general.feature.settings.ui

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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.adll.de_general.core.ui.components.FloatingNavBarDefaults
import com.adll.de_general.core.ui.components.SectionCard
import com.adll.de_general.core.ui.theme.MindfulScribeTheme
import com.adll.de_general.core.ui.theme.MindfulShapes
import com.adll.de_general.core.ui.theme.MindfulTheme
import com.adll.de_general.core.ui.theme.ThemeMode
import com.adll.de_general.feature.settings.ui.components.ThemeModeSelector

/**
 * Settings. Appearance and the journal's export / import are real; the rest is still a
 * placeholder, and it says so.
 *
 * The design sketches biometrics, offline keys and an NPU readout behind this tab. None of the
 * three exists, and two of them the app cannot honestly claim at all, so this screen promises
 * nothing until there is something to promise.
 */
@Composable
fun SettingsScreen(
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    transfer: TransferUiState,
    onExport: () -> Unit,
    onImport: () -> Unit,
    onDismissTransferMessage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = MindfulTheme.spacing

    Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier
                .safeDrawingPadding()
                // Scrolls now that there are three cards: a small phone with large text would
                // otherwise push the last one under the floating bar with no way to reach it.
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.margin, vertical = spacing.lg)
                .padding(bottom = FloatingNavBarDefaults.ContentInset),
            verticalArrangement = Arrangement.spacedBy(spacing.lg),
        ) {
            Text("Settings", style = MaterialTheme.typography.displayMedium)

            SectionCard {
                Text("Appearance", style = MaterialTheme.typography.titleMedium)
                Text(
                    "System follows your phone's dark mode setting.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ThemeModeSelector(selected = themeMode, onSelect = onThemeModeChange)
            }

            JournalTransferCard(transfer, onExport, onImport, onDismissTransferMessage)

            SectionCard {
                Text(
                    "More to come.",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    "Model management, storage and the privacy details belong here. Until they " +
                        "are built there is nothing to show, so there is nothing shown.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * Export and import.
 *
 * The export caption is the honest half of this feature: the file is plain Markdown, and once it
 * leaves the app nothing here protects it. No word about encryption — the app encrypts nothing.
 */
@Composable
private fun JournalTransferCard(
    state: TransferUiState,
    onExport: () -> Unit,
    onImport: () -> Unit,
    onDismissMessage: () -> Unit,
) {
    val spacing = MindfulTheme.spacing

    SectionCard {
        Text("Your journal", style = MaterialTheme.typography.titleMedium)

        Text(
            "Export saves every entry to a Markdown file you choose. The file is plain text and " +
                "is not protected by the app — anyone who has it can read it.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(onClick = onExport, enabled = !state.busy, shape = MindfulShapes.full) {
            Text("Export journal", style = MaterialTheme.typography.labelLarge)
        }

        Text(
            "Import adds entries from a DeGeneral export. Entries you already have are skipped.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedButton(onClick = onImport, enabled = !state.busy, shape = MindfulShapes.full) {
            Text("Import journal", style = MaterialTheme.typography.labelLarge)
        }

        if (state.message != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    state.message,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onDismissMessage) {
                    Text("Dismiss", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Preview
@Composable
private fun SettingsScreenPreview() {
    MindfulScribeTheme(darkTheme = false) {
        SettingsScreen(
            themeMode = ThemeMode.System,
            onThemeModeChange = {},
            transfer = TransferUiState(),
            onExport = {},
            onImport = {},
            onDismissTransferMessage = {},
        )
    }
}

@Preview
@Composable
private fun SettingsScreenDarkPreview() {
    MindfulScribeTheme(darkTheme = true) {
        SettingsScreen(
            themeMode = ThemeMode.Dark,
            onThemeModeChange = {},
            transfer = TransferUiState(message = "Imported 40. Skipped 2 already in your journal."),
            onExport = {},
            onImport = {},
            onDismissTransferMessage = {},
        )
    }
}
