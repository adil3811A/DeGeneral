package com.adll.de_general.feature.journal.domain

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The export file is the only way a journal leaves one phone for another, so the round trip is
 * pinned hard: anything that does not come back exactly is an entry someone lost.
 */
class JournalExportTest {

    private val newYork = TimeZone.of("America/New_York")

    /** Thursday 22 October 2026, 08:45 PM in New York. */
    private val now = 1_792_716_300_000L

    private fun entry(
        text: String,
        title: String? = null,
        mood: JournalMood? = null,
        tags: List<String> = emptyList(),
        timestamp: Long = now,
    ) = JournalEntry(
        rawText = text,
        title = title,
        mood = mood?.name,
        tags = encodeTags(tags),
        timestamp = timestamp,
    )

    private fun roundTrip(entries: List<JournalEntry>): ParsedExport? =
        parseExport(exportJournal(entries, newYork))

    @Test
    fun everythingExportedComesBackExactly() {
        val entries = listOf(
            entry("Walked home.", "A long walk", JournalMood.Calm, listOf("walking", "evening")),
            entry("First line.\n\nThird line, after a blank one.", timestamp = now - 86_400_000L),
            entry("No title, no mood, no tags.", timestamp = now - 2 * 86_400_000L),
        )

        assertEquals(ParsedExport(entries, unreadable = 0), roundTrip(entries))
    }

    @Test
    fun theFileReadsAsAJournalToAPerson() {
        val text = exportJournal(listOf(entry("Walked home.", "A long walk")), newYork)

        assertTrue(text.startsWith("# DeGeneral journal\n"))
        assertTrue(text.contains("## Thursday, Oct 22, 2026, 08:45 PM · A long walk\n"))
        assertTrue(text.contains("\nWalked home.\n"))
    }

    /** Lines that look like the file's own structure are escaped out and back. */
    @Test
    fun bodyLinesThatLookLikeStructureSurvive() {
        val body = listOf(
            "## not a heading",
            "<!-- degeneral-entry timestamp=1 -->",
            "<!-- degeneral-export v1 -->",
            "\\## already had a backslash",
            "\\\\## had two",
            "##no space is just text",
        ).joinToString("\n")

        val parsed = roundTrip(listOf(entry(body)))

        assertEquals(listOf(entry(body)), parsed?.entries)
    }

    @Test
    fun anyTextSurvives() {
        val entries = listOf(entry("Ça va 🌧 雨の日 — \"quoted\" & <tagged>", title = "雨 · rain"))

        assertEquals(entries, roundTrip(entries)?.entries)
    }

    @Test
    fun aFileWithoutTheMarkerIsNotAnExport() {
        assertNull(parseExport("# My notes\n\n## Monday\nSomething I wrote.\n"))
        assertNull(parseExport(""))
    }

    /** A file that went through Windows on its way to the new phone. */
    @Test
    fun windowsLineEndingsAreRead() {
        val entries = listOf(entry("Line one.\nLine two.", "Title", JournalMood.Calm, listOf("a")))
        val text = exportJournal(entries, newYork).replace("\n", "\r\n")

        assertEquals(entries, parseExport(text)?.entries)
    }

    /** The heading is for people. A wrong date there changes nothing; the timestamp is exact. */
    @Test
    fun theHeadingDateIsIgnoredAndTheTimestampIsUsed() {
        val text = """
            <!-- degeneral-export v1 -->

            ## Whenever, really · Title
            <!-- degeneral-entry timestamp=1792716300000 -->

            Body.
        """.trimIndent()

        assertEquals(listOf(entry("Body.", "Title")), parseExport(text)?.entries)
    }

    /** Lenient like `journalMoodOrNull`: a mood this build does not know imports as no mood. */
    @Test
    fun anUnknownMoodImportsAsNoMood() {
        val text = """
            <!-- degeneral-export v1 -->

            ## Heading
            <!-- degeneral-entry timestamp=1792716300000 mood=Furious tag=x -->

            Body.
        """.trimIndent()

        assertEquals(listOf(entry("Body.", tags = listOf("x"))), parseExport(text)?.entries)
    }

    @Test
    fun aBrokenEntryIsCountedAndTheRestStillImport() {
        val text = """
            <!-- degeneral-export v1 -->

            ## Good
            <!-- degeneral-entry timestamp=1792716300000 -->

            Kept.

            ## No timestamp
            <!-- degeneral-entry mood=Calm -->

            Lost.

            ## No metadata at all

            Lost too.

            ## No body
            <!-- degeneral-entry timestamp=1792716300001 -->

        """.trimIndent()

        val parsed = parseExport(text)

        assertEquals(listOf(entry("Kept.")), parsed?.entries)
        assertEquals(3, parsed?.unreadable)
    }

    @Test
    fun anEmptyJournalExportsAndReadsBackAsEmpty() {
        assertEquals(ParsedExport(emptyList(), unreadable = 0), roundTrip(emptyList()))
    }

    // mergeImport

    @Test
    fun anEntryAlreadyInTheJournalIsSkipped() {
        val existing = listOf(entry("Walked home."))

        assertEquals(emptyList(), mergeImport(existing, listOf(entry("Walked home."))))
    }

    /** The same words at another time are another entry — people do write the same thing twice. */
    @Test
    fun theSameWordsAtAnotherTimeAreKept() {
        val existing = listOf(entry("Slept badly."))
        val later = entry("Slept badly.", timestamp = now + 1)

        assertEquals(listOf(later), mergeImport(existing, listOf(later)))
    }

    /** Two entries can share a millisecond since backdating; a different body keeps both. */
    @Test
    fun anotherEntryAtTheSameMomentIsKept() {
        val existing = listOf(entry("One."))
        val other = entry("Two.")

        assertEquals(listOf(other), mergeImport(existing, listOf(other)))
    }

    @Test
    fun duplicatesWithinOneFileAreAddedOnce() {
        val twice = listOf(entry("Once."), entry("Once."))

        assertEquals(listOf(entry("Once.")), mergeImport(emptyList(), twice))
    }

    @Test
    fun theFileIsNamedForTheDayItWasExported() {
        assertEquals(
            "degeneral-journal-2026-10-31.md",
            exportFileName(LocalDate(2026, 10, 31)),
        )
    }
}
