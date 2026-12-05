package com.adll.de_general.core.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState

/**
 * Not built. A `UIDocumentPickerViewController` bridge is real work, and iOS has never been run,
 * so writing one blind would ship code nobody has seen work. Both actions answer
 * [FileOutcome.Unavailable] instead, and the Settings card says so in words.
 */
@Composable
actual fun rememberTextFilePicker(
    textToSave: suspend () -> String,
    onSaved: (FileOutcome<Unit>) -> Unit,
    onOpened: (FileOutcome<String>) -> Unit,
): TextFilePicker {
    val currentOnSaved by rememberUpdatedState(onSaved)
    val currentOnOpened by rememberUpdatedState(onOpened)
    return remember {
        TextFilePicker(
            save = { currentOnSaved(FileOutcome.Unavailable) },
            open = { currentOnOpened(FileOutcome.Unavailable) },
        )
    }
}
