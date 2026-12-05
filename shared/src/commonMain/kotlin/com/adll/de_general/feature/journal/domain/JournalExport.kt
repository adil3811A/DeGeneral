package com.adll.de_general.feature.journal.domain

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

/**
 * The journal as a Markdown file a person can read, and that this app can read back.
 *
 * Pure text in, pure text out, so `commonTest` pins the round trip on every target. Since Android
 * backup was turned off (`docs/BUG_FIX_PLAN.md`, B1), this file is the only way a journal moves to
 * a new phone, so the rules below are strict on purpose: a parser that guesses is a parser that
 * quietly loses an entry.
 *
 * ```
 * # DeGeneral journal
 *
 * <!-- degeneral-export v1 -->
 *
 * ## Thursday, Oct 22, 2026, 08:45 PM · A long walk
 * <!-- degeneral-entry timestamp=1792716300000 mood=Calm tag=walking tag=evening -->
 *
 * The body, exactly as saved.
 * ```
 *
 *  - The `v1` marker is required. A file without it is not an export, and import refuses it rather
 *    than half-reading someone's unrelated notes.
 *  - The `##` heading is **for people**. Its date is formatted in the exporting phone's zone, so
 *    import ignores it and reads `timestamp` (epoch millis, exact). The title is whatever follows
 *    the first ` · `; the date part never contains one.
 *  - The metadata line is an HTML comment, so it does not render. Its values are space-separated,
 *    which is safe because neither a mood name nor a tag can contain whitespace (`normalizeTag`
 *    strips it all).
 *  - A body line that would read as structure — `## …` or `<!-- degeneral…` — is written with one
 *    extra leading backslash and read back with one removed. Lines that already began with
 *    backslashes get one more, so the rule round-trips for any input.
 *
 * Exported: timestamp, title, mood, tags, body. Not exported: the three AI columns (nothing fills
 * them yet) and the chat.
 */

private const val FILE_HEADING = "# DeGeneral journal"
private const val VERSION_MARKER = "<!-- degeneral-export v1 -->"
private const val ENTRY_PREFIX = "<!-- degeneral-entry "
private const val COMMENT_END = " -->"
private const val HEADING_PREFIX = "## "
private const val TITLE_SEPARATOR = " · "

/** A body line that would be mistaken for structure, after any backslashes already escaping it. */
private val STRUCTURAL = Regex("""^\\*(## |<!-- degeneral)""")

/** The same, but escaped at least once — what import has to unescape. */
private val ESCAPED = Regex("""^\\+(## |<!-- degeneral)""")

/** [entries], in the order given, as one Markdown file. */
fun exportJournal(entries: List<JournalEntry>, zone: TimeZone): String = buildString {
    append(FILE_HEADING).append("\n\n")
    append(VERSION_MARKER).append('\n')
    entries.forEach { entry ->
        append('\n')
        append(HEADING_PREFIX)
        append(formatDay(entry.timestamp, zone))
        append(", ")
        append(formatTime(entry.timestamp, zone))
        entry.title?.let { title ->
            // A title is single-line in the composer; a stray newline would split the heading.
            append(TITLE_SEPARATOR).append(title.replace('\n', ' '))
        }
        append('\n')

        append(ENTRY_PREFIX).append("timestamp=").append(entry.timestamp)
        journalMoodOrNull(entry.mood)?.let { append(" mood=").append(it.name) }
        decodeTags(entry.tags).forEach { append(" tag=").append(it) }
        append(COMMENT_END).append('\n')

        append('\n')
        entry.rawText.lines().forEach { line ->
            append(if (STRUCTURAL.containsMatchIn(line)) "\\$line" else line).append('\n')
        }
    }
}

/**
 * What a file held: the entries that could be read, and how many could not.
 *
 * Entries come back with `id = 0`, normalised the way `JournalRepository.write` normalises — body
 * trimmed, blank title null, tags through [encodeTags] — so they can be compared with saved rows
 * and inserted as they are.
 */
data class ParsedExport(val entries: List<JournalEntry>, val unreadable: Int)

/**
 * [text] as entries, or null when it is not a DeGeneral v1 export at all.
 *
 * One broken entry does not sink the file: it counts toward [ParsedExport.unreadable] and the rest
 * still import. An entry is broken when its metadata line is missing or has no usable `timestamp`,
 * or when it has no body.
 */
fun parseExport(text: String): ParsedExport? {
    val lines = text.replace("\r\n", "\n").replace('\r', '\n').lines()
    val markerAt = lines.indexOfFirst { it.trim() == VERSION_MARKER }
    if (markerAt < 0) return null

    // Split into blocks at each heading. A body line that looked like a heading was escaped on the
    // way out, so every unescaped `## ` here is a real one.
    val blocks = mutableListOf<MutableList<String>>()
    for (line in lines.drop(markerAt + 1)) {
        if (line.startsWith(HEADING_PREFIX)) {
            blocks += mutableListOf(line)
        } else {
            blocks.lastOrNull()?.add(line)
        }
    }

    val entries = mutableListOf<JournalEntry>()
    var unreadable = 0
    for (block in blocks) {
        val entry = parseBlock(block)
        if (entry == null) unreadable++ else entries += entry
    }
    return ParsedExport(entries, unreadable)
}

private fun parseBlock(block: List<String>): JournalEntry? {
    val heading = block.first().removePrefix(HEADING_PREFIX)
    val meta = block.getOrNull(1)?.trim() ?: return null
    if (!meta.startsWith(ENTRY_PREFIX) || !meta.endsWith(COMMENT_END)) return null

    var timestamp: Long? = null
    var mood: JournalMood? = null
    val tags = mutableListOf<String>()
    meta.removePrefix(ENTRY_PREFIX).removeSuffix(COMMENT_END)
        .split(' ')
        .filter { it.isNotEmpty() }
        .forEach { token ->
            val key = token.substringBefore('=')
            val value = token.substringAfter('=', missingDelimiterValue = "")
            when (key) {
                "timestamp" -> timestamp = value.toLongOrNull()
                // Lenient, like journalMoodOrNull: a mood this build does not know is no mood.
                "mood" -> mood = JournalMood.entries.firstOrNull { it.name == value }
                "tag" -> tags += value
            }
        }
    val stamp = timestamp ?: return null

    val body = block.drop(2)
        .joinToString("\n") { line ->
            if (ESCAPED.containsMatchIn(line)) line.removePrefix("\\") else line
        }
        .trim()
    if (body.isEmpty()) return null

    val title = heading.substringAfter(TITLE_SEPARATOR, missingDelimiterValue = "")
        .trim()
        .takeIf { it.isNotEmpty() }

    return JournalEntry(
        rawText = body,
        title = title,
        mood = mood?.name,
        tags = encodeTags(tags),
        timestamp = stamp,
    )
}

/**
 * The entries in [incoming] that are not already in [existing], in the order they came.
 *
 * Two entries are the same when they share a timestamp **and** a body. Either alone is not enough:
 * two entries can share a millisecond since backdating, and the same words can honestly be written
 * twice. Duplicates within [incoming] are dropped too, so importing one file twice adds nothing the
 * second time.
 */
fun mergeImport(existing: List<JournalEntry>, incoming: List<JournalEntry>): List<JournalEntry> {
    val seen = existing.mapTo(mutableSetOf()) { it.timestamp to it.rawText }
    return incoming.filter { seen.add(it.timestamp to it.rawText) }
}

/** `degeneral-journal-2026-10-31.md` — the day it was exported, so two exports never collide. */
fun exportFileName(date: LocalDate): String = "degeneral-journal-$date.md"
