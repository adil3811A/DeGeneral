package com.adll.de_general.feature.journal.data

import com.adll.de_general.feature.journal.domain.JournalEntry
import com.adll.de_general.feature.journal.domain.JournalMood
import com.adll.de_general.feature.journal.domain.encodeTags
import com.adll.de_general.feature.journal.domain.mergeImport
import com.adll.de_general.feature.journal.domain.parseExport
import kotlinx.coroutines.flow.Flow

/**
 * The journal, as the rest of the app sees it.
 *
 * Deliberately thin. The only judgement it makes is the two things a view model should not invent
 * and a DAO cannot do: stamping the time an entry was written, and trimming the draft once so three
 * call sites do not each do it differently.
 *
 * [now] is injected rather than read from a global clock, which is what lets this be tested in
 * `commonTest` on every target against a fake [JournalDao] — no Room, no database file, no
 * dependency on what time it happens to be.
 */
class JournalRepository(
    private val dao: JournalDao,
    private val now: () -> Long,
) {

    /** Newest first. Room re-emits on every write to `journal_entries`. */
    fun observeEntries(): Flow<List<JournalEntry>> = dao.observeAll()

    suspend fun entries(): List<JournalEntry> = dao.getAll()

    suspend fun entry(id: Long): JournalEntry? = dao.getById(id)

    /**
     * Writes an entry. Returns the id assigned to the new row.
     *
     * Every parameter after [rawText] is defaulted, which is what keeps the chat screen's
     * `saveInsight` — a bare `write(text)` — meaning exactly what it did before: an insight has no
     * title, no mood the person picked, no tags, and it happened now.
     *
     * Normalisation happens here, once, rather than at each of the call sites:
     *  - the body is trimmed;
     *  - a blank [title] becomes null, never `""`, so "no title" has one representation;
     *  - [tags] go through `encodeTags`, which also de-duplicates and caps them;
     *  - [mood] is stored as the constant's name;
     *  - a null [timestamp] means now.
     *
     * [timestamp] arrives as an already-resolved epoch-milli — `resolveAnchor` does the backdating
     * arithmetic, because that needs a time zone and this class deliberately does not know what one
     * is. [now] still stamps every entry that was not backdated.
     *
     * [fixedText] is here rather than only on `saveAiResult` so a correction can be attached to a
     * row that does not exist yet. The composer does not use it — an accepted refine is applied in
     * the editor, so [rawText] already *is* the corrected text and there is no second version to
     * store. It stays for a batch pass that wants to write both at once.
     */
    suspend fun write(
        rawText: String,
        title: String? = null,
        mood: JournalMood? = null,
        tags: List<String> = emptyList(),
        fixedText: String? = null,
        timestamp: Long? = null,
    ): Long = dao.insert(
        JournalEntry(
            rawText = rawText.trim(),
            fixedText = fixedText.blankToNull(),
            title = title.blankToNull(),
            mood = mood?.name,
            tags = encodeTags(tags),
            timestamp = timestamp ?: now(),
        ),
    )

    /**
     * Rewrites [entry] with what the composer now holds, normalised exactly as [write] normalises
     * a new one — so an edited entry and a fresh one cannot disagree about what "no title" means.
     *
     * [timestamp] is already resolved by `reanchor`, for the same reason [write]'s is: that needs a
     * time zone, and this class does not know what one is.
     *
     * The id stays. The three AI columns stay too — **unless the text changed**. They are the
     * model's reading of the old text (`fixed_text` is literally a corrected copy of it), and
     * keeping them would leave a correction of words that are no longer there. Nothing fills them
     * today, so this only matters once a batch pass does.
     */
    suspend fun edit(
        entry: JournalEntry,
        rawText: String,
        title: String?,
        mood: JournalMood?,
        tags: List<String>,
        timestamp: Long,
    ) {
        val text = rawText.trim()
        val textChanged = text != entry.rawText
        dao.update(
            entry.copy(
                rawText = text,
                title = title.blankToNull(),
                mood = mood?.name,
                tags = encodeTags(tags),
                timestamp = timestamp,
                fixedText = if (textChanged) null else entry.fixedText,
                feelingColor = if (textChanged) null else entry.feelingColor,
                aiQuestion = if (textChanged) null else entry.aiQuestion,
            ),
        )
    }

    suspend fun update(entry: JournalEntry) = dao.update(entry)

    /**
     * Reads a DeGeneral export and adds the entries this journal does not already have.
     *
     * Returns null when [markdown] is not an export at all. Otherwise the counts: added, skipped as
     * already present (same timestamp and body — see `mergeImport`), and unreadable.
     *
     * Inserted oldest first, so ids rise with time the way they would have if the entries had been
     * written here — the `id DESC` tiebreak in [JournalDao.observeAll] then means what it says.
     */
    suspend fun importMarkdown(markdown: String): ImportCounts? {
        val parsed = parseExport(markdown) ?: return null
        val fresh = mergeImport(dao.getAll(), parsed.entries)
        if (fresh.isNotEmpty()) {
            dao.insertAll(fresh.sortedBy { it.timestamp })
        }
        return ImportCounts(
            imported = fresh.size,
            skipped = parsed.entries.size - fresh.size,
            unreadable = parsed.unreadable,
        )
    }

    suspend fun delete(entry: JournalEntry) = dao.delete(entry)

    /** Entries the model has not processed yet. Nothing calls this until `LlmEngine` is real. */
    suspend fun unprocessed(): List<JournalEntry> = dao.getUnprocessed()

    suspend fun saveAiResult(
        id: Long,
        fixedText: String,
        feelingColor: String,
        aiQuestion: String,
    ) = dao.saveAiResult(id, fixedText, feelingColor, aiQuestion)

    suspend fun deleteAll() = dao.deleteAll()
}

/** Trimmed, and null when nothing is left, so "absent" has one representation in the database. */
private fun String?.blankToNull(): String? = this?.trim()?.takeIf { it.isNotEmpty() }

/** What an import did. See [JournalRepository.importMarkdown]. */
data class ImportCounts(val imported: Int, val skipped: Int, val unreadable: Int)
