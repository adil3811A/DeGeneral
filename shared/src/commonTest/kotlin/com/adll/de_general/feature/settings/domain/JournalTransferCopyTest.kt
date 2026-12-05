package com.adll.de_general.feature.settings.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Every number these messages show is one the import or export actually counted. */
class JournalTransferCopyTest {

    @Test
    fun exportCountsAreSpelledForOneAndMany() {
        assertEquals("Exported 1 entry.", exportMessage(1))
        assertEquals("Exported 42 entries.", exportMessage(42))
    }

    @Test
    fun anEmptyExportSaysSoRatherThanCountingZero() {
        assertEquals("Your journal is empty, so the file has no entries in it.", exportMessage(0))
    }

    @Test
    fun aFileThatIsNotAnExportIsNamedAsSuch() {
        assertEquals("That file isn't a DeGeneral export.", importMessage(null))
    }

    /** "Skipped 0" tells nobody anything, so zero parts are left out. */
    @Test
    fun onlyTheNonZeroPartsOfAnImportAreReported() {
        assertEquals("Imported 3.", importMessage(ImportSummary(3, 0, 0)))
        assertEquals(
            "Imported 40. Skipped 2 already in your journal.",
            importMessage(ImportSummary(40, 2, 0)),
        )
        assertEquals(
            "Imported 40. Skipped 2 already in your journal. 3 couldn't be read.",
            importMessage(ImportSummary(40, 2, 3)),
        )
    }

    /** The app encrypts nothing, and its copy must never imply otherwise. */
    @Test
    fun noMessageClaimsEncryption() {
        val all = listOf(
            exportMessage(0),
            exportMessage(5),
            importMessage(null),
            importMessage(ImportSummary(1, 1, 1)),
            TRANSFER_UNAVAILABLE,
        )

        assertFalse(all.any { it.contains("encrypt", ignoreCase = true) })
        assertTrue(all.none { it.isBlank() })
    }
}
