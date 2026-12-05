package com.adll.de_general.feature.settings.ui

import com.adll.de_general.core.data.ThemePreferences
import com.adll.de_general.core.ui.components.FileOutcome
import com.adll.de_general.feature.settings.domain.ExportedJournal
import com.adll.de_general.feature.settings.domain.ImportSummary
import com.adll.de_general.feature.settings.domain.JournalTransfer
import com.adll.de_general.feature.settings.domain.TRANSFER_UNAVAILABLE
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The export / import card, with the file pickers played by the test: each outcome a real picker
 * can report is handed to the view model directly.
 */
class SettingsViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @BeforeTest
    fun setUp() {
        // viewModelScope runs on Dispatchers.Main.immediate, which has no implementation off
        // Android until a test dispatcher is installed here.
        Dispatchers.setMain(dispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /** Markdown handed to the fake import, so a test can see what reached the journal. */
    private val imported = mutableListOf<String>()

    private fun viewModel(
        importAnswer: ImportSummary? = ImportSummary(imported = 2, skipped = 1, unreadable = 0),
    ) = SettingsViewModel(
        themePreferences = ThemePreferences(
            FakeFileSystem(),
            "/prefs/theme_mode".toPath(),
            EmptyCoroutineContext,
        ),
        transfer = JournalTransfer(
            export = { ExportedJournal(markdown = "# DeGeneral journal", entries = 2) },
            import = { markdown ->
                imported += markdown
                importAnswer
            },
            fileName = { "degeneral-journal-2026-10-31.md" },
        ),
    )

    @Test
    fun anExportThatLandedReportsWhatItCounted() = runTest(dispatcher) {
        val viewModel = viewModel()

        viewModel.onExportRequested()
        assertTrue(viewModel.transferState.value.busy)
        assertEquals("# DeGeneral journal", viewModel.exportText())
        viewModel.onExportFinished(FileOutcome.Done(Unit))

        assertFalse(viewModel.transferState.value.busy)
        assertEquals("Exported 2 entries.", viewModel.transferState.value.message)
    }

    /** Backing out of the picker is a decision, not an error, and deserves silence. */
    @Test
    fun cancellingAnExportSaysNothing() = runTest(dispatcher) {
        val viewModel = viewModel()

        viewModel.onExportRequested()
        viewModel.onExportFinished(FileOutcome.Cancelled)

        assertFalse(viewModel.transferState.value.busy)
        assertNull(viewModel.transferState.value.message)
    }

    @Test
    fun aFailedSaveIsReportedInItsOwnWords() = runTest(dispatcher) {
        val viewModel = viewModel()

        viewModel.onExportRequested()
        viewModel.onExportFinished(FileOutcome.Failed("The disk is full."))

        assertEquals("The disk is full.", viewModel.transferState.value.message)
    }

    @Test
    fun anOpenedFileIsImportedAndSummarised() = runTest(dispatcher) {
        val viewModel = viewModel()

        viewModel.onImportRequested()
        viewModel.onImportOpened(FileOutcome.Done("the file"))
        advanceUntilIdle()

        assertEquals(listOf("the file"), imported)
        assertFalse(viewModel.transferState.value.busy)
        assertEquals(
            "Imported 2. Skipped 1 already in your journal.",
            viewModel.transferState.value.message,
        )
    }

    @Test
    fun aFileThatIsNotAnExportIsNamedAsSuch() = runTest(dispatcher) {
        val viewModel = viewModel(importAnswer = null)

        viewModel.onImportRequested()
        viewModel.onImportOpened(FileOutcome.Done("# shopping"))
        advanceUntilIdle()

        assertEquals("That file isn't a DeGeneral export.", viewModel.transferState.value.message)
    }

    @Test
    fun cancellingAnImportReadsNothing() = runTest(dispatcher) {
        val viewModel = viewModel()

        viewModel.onImportRequested()
        viewModel.onImportOpened(FileOutcome.Cancelled)
        advanceUntilIdle()

        assertTrue(imported.isEmpty())
        assertFalse(viewModel.transferState.value.busy)
        assertNull(viewModel.transferState.value.message)
    }

    /** iOS has no picker yet, and the card says so rather than doing nothing. */
    @Test
    fun aPlatformWithoutPickersSaysSo() = runTest(dispatcher) {
        val viewModel = viewModel()

        viewModel.onExportRequested()
        viewModel.onExportFinished(FileOutcome.Unavailable)

        assertEquals(TRANSFER_UNAVAILABLE, viewModel.transferState.value.message)
    }

    @Test
    fun aMessageCanBeDismissed() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.onExportFinished(FileOutcome.Failed("The disk is full."))

        viewModel.dismissTransferMessage()

        assertNull(viewModel.transferState.value.message)
    }
}
