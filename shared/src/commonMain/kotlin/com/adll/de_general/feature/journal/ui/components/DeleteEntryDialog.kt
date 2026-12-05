package com.adll.de_general.feature.journal.ui.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable

/**
 * Confirms a delete. Shaped like the chat's clear dialog — copied, not imported, because a feature
 * never imports another feature — and a dialog for the same reason: a destructive confirmation must
 * not be swipe-dismissible.
 *
 * Shared by the archive and the entry page, which both offer Delete and must ask the same way.
 */
@Composable
internal fun DeleteEntryDialog(onCancel: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = {
            Text("Delete this entry?", style = MaterialTheme.typography.headlineSmall)
        },
        text = {
            Text(
                "The entry is deleted from this device. This cannot be undone.",
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    "Delete",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel) {
                Text("Keep it", style = MaterialTheme.typography.labelLarge)
            }
        },
    )
}
