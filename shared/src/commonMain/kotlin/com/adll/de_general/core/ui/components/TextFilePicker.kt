package com.adll.de_general.core.ui.components

import androidx.compose.runtime.Composable

/**
 * How a trip through the system file picker ended.
 *
 * [Cancelled] is its own case rather than a failure: backing out of the picker is a decision, and
 * it deserves silence, not an error message.
 */
sealed interface FileOutcome<out T> {
    data class Done<T>(val value: T) : FileOutcome<T>
    data object Cancelled : FileOutcome<Nothing>
    data class Failed(val message: String) : FileOutcome<Nothing>

    /** This platform has no picker wired up yet. */
    data object Unavailable : FileOutcome<Nothing>
}

/** Opens the system's own save and open dialogs. Built by [rememberTextFilePicker]. */
class TextFilePicker(
    /** Asks where to save a new file called [suggestedName]. */
    val save: (suggestedName: String) -> Unit,
    /** Asks which file to read. */
    val open: () -> Unit,
)

/**
 * The system file picker, for one text file at a time.
 *
 * In `core` because nothing about it is journal-specific; `expect` because Compose has no file
 * picker of its own and each platform's is a different API. Same shape as `KeepScreenAwake`.
 *
 * The text to save is asked for **after** the person has chosen where it goes, through
 * [textToSave]. The picker can outlive a rotation, and holding a whole journal in a `Bundle` to
 * survive one would risk the platform's transaction size limit; asking at the end does not.
 *
 * Meant for the navigation layer, not a screen: the Android actual needs an activity's result
 * registry, which a preview does not have.
 */
@Composable
expect fun rememberTextFilePicker(
    textToSave: suspend () -> String,
    onSaved: (FileOutcome<Unit>) -> Unit,
    onOpened: (FileOutcome<String>) -> Unit,
): TextFilePicker
