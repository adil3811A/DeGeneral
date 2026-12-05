package com.adll.de_general.feature.settings.domain

/**
 * Export and import, as Settings sees them.
 *
 * `feature/settings` must not import `feature/journal`, so the journal reaches this screen as three
 * lambdas and two plain types — the same seam `ChatRepository` uses for `recentJournalEntries` and
 * `saveInsight`. `AppContainer` builds it and is the only place that knows about both sides.
 */
class JournalTransfer(
    /** The whole journal as an export file, and how many entries are in it. */
    val export: suspend () -> ExportedJournal,

    /** Adds what [markdown] holds. Null when it is not a DeGeneral export. */
    val import: suspend (markdown: String) -> ImportSummary?,

    /** What the save dialog suggests, e.g. `degeneral-journal-2026-10-31.md`. */
    val fileName: () -> String,
)

data class ExportedJournal(val markdown: String, val entries: Int)

data class ImportSummary(val imported: Int, val skipped: Int, val unreadable: Int)

/** What the card says after an export landed. Counted, so every number here is real. */
fun exportMessage(entries: Int): String = when (entries) {
    0 -> "Your journal is empty, so the file has no entries in it."
    1 -> "Exported 1 entry."
    else -> "Exported $entries entries."
}

/**
 * What the card says after an import. Null [summary] means the file was not an export.
 *
 * The skipped and unreadable parts appear only when they are not zero — "Skipped 0" is a number
 * that tells nobody anything.
 */
fun importMessage(summary: ImportSummary?): String {
    if (summary == null) return "That file isn't a DeGeneral export."
    return buildString {
        append("Imported ${summary.imported}.")
        if (summary.skipped > 0) append(" Skipped ${summary.skipped} already in your journal.")
        if (summary.unreadable > 0) append(" ${summary.unreadable} couldn't be read.")
    }
}

/** iOS has never run, so the file pickers there are not written yet — and the card says so. */
const val TRANSFER_UNAVAILABLE = "Export and import aren't available on iOS yet."
