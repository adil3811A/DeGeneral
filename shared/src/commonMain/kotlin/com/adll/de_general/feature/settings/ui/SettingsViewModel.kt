package com.adll.de_general.feature.settings.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.adll.de_general.core.data.ThemePreferences
import com.adll.de_general.core.ui.components.FileOutcome
import com.adll.de_general.core.ui.theme.ThemeMode
import com.adll.de_general.feature.settings.domain.JournalTransfer
import com.adll.de_general.feature.settings.domain.TRANSFER_UNAVAILABLE
import com.adll.de_general.feature.settings.domain.exportMessage
import com.adll.de_general.feature.settings.domain.importMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The "Your journal" card: whether an export or import is under way, and what the last one did. */
data class TransferUiState(
    /** A picker is open or a file is being read or written. Both buttons wait for it. */
    val busy: Boolean = false,
    val message: String? = null,
)

/**
 * Drives the Settings tab: the theme choice, and exporting and importing the journal.
 *
 * Thin on purpose: [ThemePreferences] already holds the theme as a [StateFlow] and updates it
 * before it writes, so there is nothing to mirror here. The screen never sees the preferences
 * object or [JournalTransfer]; it gets values and callbacks.
 *
 * The file pickers themselves live in the navigation layer (see `rememberTextFilePicker`), which
 * reports back through [onExportFinished] and [onImportOpened]. That keeps the screen previewable.
 */
class SettingsViewModel(
    private val themePreferences: ThemePreferences,
    private val transfer: JournalTransfer,
) : ViewModel() {

    val themeMode: StateFlow<ThemeMode> = themePreferences.mode

    private val _transferState = MutableStateFlow(TransferUiState())
    val transferState: StateFlow<TransferUiState> = _transferState.asStateFlow()

    /** Counted by [exportText], reported once the file has actually landed. */
    private var exportedEntries = 0

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { themePreferences.setMode(mode) }
    }

    /** What the save dialog suggests. Read at the tap, so it carries that day's date. */
    fun exportFileName(): String = transfer.fileName()

    /** Export was tapped and the save dialog is opening. */
    fun onExportRequested() {
        _transferState.value = TransferUiState(busy = true)
    }

    /**
     * The file's contents, asked for once the person has chosen where it goes. Failures propagate
     * to the picker, which reports them through [onExportFinished] as a [FileOutcome.Failed].
     */
    suspend fun exportText(): String {
        val exported = transfer.export()
        exportedEntries = exported.entries
        return exported.markdown
    }

    fun onExportFinished(outcome: FileOutcome<Unit>) {
        _transferState.value = TransferUiState(
            message = when (outcome) {
                is FileOutcome.Done -> exportMessage(exportedEntries)
                FileOutcome.Cancelled -> null
                is FileOutcome.Failed -> outcome.message
                FileOutcome.Unavailable -> TRANSFER_UNAVAILABLE
            },
        )
    }

    /** Import was tapped and the open dialog is opening. */
    fun onImportRequested() {
        _transferState.value = TransferUiState(busy = true)
    }

    /**
     * The open dialog came back. A file's text is handed to the journal, which adds what is new
     * and reports what it did.
     */
    fun onImportOpened(outcome: FileOutcome<String>) {
        when (outcome) {
            is FileOutcome.Done -> viewModelScope.launch { importText(outcome.value) }
            FileOutcome.Cancelled -> _transferState.value = TransferUiState()
            is FileOutcome.Failed ->
                _transferState.value = TransferUiState(message = outcome.message)
            FileOutcome.Unavailable ->
                _transferState.value = TransferUiState(message = TRANSFER_UNAVAILABLE)
        }
    }

    fun dismissTransferMessage() {
        _transferState.update { it.copy(message = null) }
    }

    private suspend fun importText(markdown: String) {
        val message = try {
            importMessage(transfer.import(markdown))
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failure: Exception) {
            failure.message ?: "That file could not be imported."
        }
        _transferState.value = TransferUiState(message = message)
    }
}
