package com.adll.de_general.feature.journal.domain

/**
 * Entries whose title, body or tags contain [query], ignoring case. A blank query matches
 * everything.
 *
 * A plain substring scan over the entries already in memory — the archive observes every row, and
 * a personal journal is small enough that this is instant. SQLite full-text search is the next
 * step only if a real journal ever makes this slow; nothing here would need to change but the body.
 *
 * A leading `#` matches tags the way people type them: the chip draws its own `#`, so the stored
 * tag has none (see `normalizeTag`), and "#rain" should still find "rain". It is not stripped for
 * the body or title, where a `#` is just a character someone wrote.
 */
fun searchEntries(entries: List<JournalEntry>, query: String): List<JournalEntry> {
    val needle = query.trim()
    if (needle.isEmpty()) return entries
    val tagNeedle = needle.removePrefix("#")

    return entries.filter { entry ->
        entry.rawText.contains(needle, ignoreCase = true) ||
            entry.title?.contains(needle, ignoreCase = true) == true ||
            (tagNeedle.isNotEmpty() &&
                decodeTags(entry.tags).any { it.contains(tagNeedle, ignoreCase = true) })
    }
}
