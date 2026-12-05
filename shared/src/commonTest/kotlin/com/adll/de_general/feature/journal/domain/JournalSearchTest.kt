package com.adll.de_general.feature.journal.domain

import kotlin.test.Test
import kotlin.test.assertEquals

class JournalSearchTest {

    private val walk = JournalEntry(
        id = 1,
        rawText = "Took the long way home past the river.",
        title = "Evening Walk",
        tags = encodeTags(listOf("outdoors", "rain")),
        timestamp = 1L,
    )
    private val work = JournalEntry(id = 2, rawText = "Long day at the office.", timestamp = 2L)
    private val all = listOf(walk, work)

    @Test
    fun aBlankQueryMatchesEverything() {
        assertEquals(all, searchEntries(all, ""))
        assertEquals(all, searchEntries(all, "   "))
    }

    @Test
    fun theBodyIsSearchedIgnoringCase() {
        assertEquals(listOf(walk), searchEntries(all, "RIVER"))
        assertEquals(all, searchEntries(all, "long"))
    }

    @Test
    fun theTitleIsSearched() {
        assertEquals(listOf(walk), searchEntries(all, "evening"))
    }

    @Test
    fun tagsAreSearched() {
        assertEquals(listOf(walk), searchEntries(all, "outdo"))
    }

    /** People type the `#`; the stored tag has none. */
    @Test
    fun aHashFindsATagTheWayItIsTyped() {
        assertEquals(listOf(walk), searchEntries(all, "#rain"))
    }

    /** A lone `#` is not a tag search for everything. */
    @Test
    fun aLoneHashMatchesOnlyTextThatContainsOne() {
        assertEquals(emptyList(), searchEntries(all, "#"))
    }

    @Test
    fun surroundingSpacesAreIgnored() {
        assertEquals(listOf(work), searchEntries(all, "  office  "))
    }

    @Test
    fun theOrderIsKept() {
        assertEquals(listOf(walk, work), searchEntries(all, "the"))
    }
}
