package com.adll.de_general.feature.chat.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The prompt is the only part of the chat pipeline that can be proved correct before an engine
 * exists, so it is worth pinning hard. Every rule here is one that would be invisible on screen and
 * only show up as the model answering strangely.
 */
class ChatPromptTest {

    private fun user(text: String, id: Long = 0) =
        ChatMessage(id = id, role = ChatRole.User.column, text = text, timestamp = id)

    private fun model(text: String, id: Long = 0) =
        ChatMessage(id = id, role = ChatRole.Model.column, text = text, timestamp = id)

    @Test
    fun anEmptyConversationHasNothingToAsk() {
        assertEquals("", buildPrompt(journalContext = emptyList(), turns = emptyList()))
    }

    @Test
    fun aSingleTurnCarriesTheFramingAndOpensAModelTurn() {
        val prompt = buildPrompt(emptyList(), listOf(user("hello")))

        assertEquals(
            "<start_of_turn>user\n" +
                SYSTEM_FRAMING + "\n\n" +
                "hello<end_of_turn>\n" +
                "<start_of_turn>model\n",
            prompt,
        )
    }

    /**
     * Gemma has no system role. Inventing one would produce a turn the model has never been
     * trained on, so the framing has to ride inside the first user turn.
     */
    @Test
    fun thereIsNoSystemTurn() {
        val prompt = buildPrompt(emptyList(), listOf(user("hello")))

        assertFalse(prompt.contains("<start_of_turn>system"))
        assertTrue(prompt.startsWith("<start_of_turn>user\n"))
    }

    @Test
    fun journalEntriesAppearOnceInTheFirstTurnOnly() {
        val prompt = buildPrompt(
            journalContext = listOf("walked the cedar trail", "slept badly"),
            turns = listOf(user("morning", 1), model("steady now", 2), user("evening", 3)),
        )

        assertEquals(1, prompt.split(CONTEXT_HEADING).size - 1)
        assertTrue(prompt.contains("- walked the cedar trail"))
        assertTrue(prompt.contains("- slept badly"))
        // The heading belongs to the opening turn, before anything the model said.
        assertTrue(prompt.indexOf(CONTEXT_HEADING) < prompt.indexOf("steady now"))
    }

    /** An empty section reads to a model as "there are entries and they are blank". */
    @Test
    fun noEntriesMeansNoHeadingAtAll() {
        val prompt = buildPrompt(emptyList(), listOf(user("hello")))

        assertFalse(prompt.contains(CONTEXT_HEADING))
    }

    @Test
    fun everyTurnIsReplayedInOrderWithItsOwnRole() {
        val prompt = buildPrompt(
            emptyList(),
            listOf(user("first", 1), model("second", 2), user("third", 3)),
        )

        assertEquals(
            listOf("user", "model", "user", "model"),
            Regex("<start_of_turn>(\\w+)").findAll(prompt).map { it.groupValues[1] }.toList(),
        )
        assertTrue(prompt.indexOf("first") < prompt.indexOf("second"))
        assertTrue(prompt.indexOf("second") < prompt.indexOf("third"))
    }

    /** The last thing in the prompt must be an open model turn, or there is nothing to complete. */
    @Test
    fun thePromptEndsWaitingForTheModel() {
        val prompt = buildPrompt(emptyList(), listOf(user("hello"), model("steady now")))

        assertTrue(prompt.endsWith("<start_of_turn>model\n"))
        // Open, not closed: the final turn has no <end_of_turn> after it.
        assertEquals(2, prompt.split("<end_of_turn>").size - 1)
    }

    @Test
    fun surroundingWhitespaceIsTrimmedOffEveryTurn() {
        val prompt = buildPrompt(listOf("  an entry  "), listOf(user("  hello  ")))

        assertTrue(prompt.contains("- an entry\n"))
        assertTrue(prompt.contains("hello<end_of_turn>"))
    }

    // fitPrompt — the transcript lives in the database and only grows, so these pin what the model
    // is still handed once it no longer fits.

    /** A long, distinctive turn: easy to spot in a prompt, and big enough to force a drop. */
    private fun long(tag: String) = tag + " " + "x".repeat(400)

    @Test
    fun aConversationThatFitsIsLeftExactlyAsBuilt() {
        val context = listOf("walked the cedar trail")
        val turns = listOf(user("morning", 1), model("steady now", 2), user("evening", 3))

        val fitted = fitPrompt(context, turns, budgetChars = 10_000)

        assertEquals(buildPrompt(context, turns), fitted.prompt)
        assertEquals(0, fitted.droppedTurns)
    }

    @Test
    fun anOverlongConversationIsCutToTheBudget() {
        val turns = (1L..21L).map {
            if (it % 2 == 1L) user(long("u$it"), it) else model(long("m$it"), it)
        }
        val budget = 2_000

        val fitted = fitPrompt(emptyList(), turns, budget)

        assertTrue(fitted.prompt.length <= budget)
        assertTrue(fitted.droppedTurns > 0)
    }

    @Test
    fun theOldestTurnsGoFirstAndTheNewestAlwaysStays() {
        val turns = listOf(
            user(long("oldest"), 1),
            model(long("older"), 2),
            user(long("newest"), 3),
        )

        val fitted = fitPrompt(emptyList(), turns, budgetChars = 800)

        assertTrue(fitted.prompt.contains("newest"))
        assertFalse(fitted.prompt.contains("oldest"))
        assertTrue(fitted.prompt.contains(SYSTEM_FRAMING))
        assertTrue(fitted.prompt.endsWith("<start_of_turn>model\n"))
    }

    /** The framing rides in the first user turn, so the kept transcript must open on one. */
    @Test
    fun aTrimmedConversationNeverOpensOnTheModel() {
        val turns = listOf(
            user(long("a"), 1),
            model(long("b"), 2),
            user(long("c"), 3),
            model(long("d"), 4),
            user("now", 5),
        )

        val fitted = fitPrompt(emptyList(), turns, budgetChars = 1_000)

        assertTrue(fitted.prompt.startsWith("<start_of_turn>user\n$SYSTEM_FRAMING"))
        assertEquals(
            "user",
            Regex("<start_of_turn>(\\w+)").find(fitted.prompt)?.groupValues?.get(1),
        )
    }

    @Test
    fun droppedTurnsCountsExactlyWhatWasLeftOut() {
        val turns = listOf(
            user(long("a"), 1),
            model(long("b"), 2),
            user(long("c"), 3),
            model(long("d"), 4),
            user("now", 5),
        )

        val fitted = fitPrompt(emptyList(), turns, budgetChars = 1_000)
        val kept = Regex("<start_of_turn>").findAll(fitted.prompt).count() - 1 // minus the open turn

        assertEquals(turns.size - kept, fitted.droppedTurns)
    }

    /** One long entry should cost its own length, not the whole conversation. */
    @Test
    fun longJournalEntriesAreCappedBeforeAnyTurnIsDropped() {
        val entry = "e".repeat(CONTEXT_ENTRY_MAX_CHARS * 4)
        val turns = listOf(user("morning", 1), model("steady now", 2), user("evening", 3))
        val budget = buildPrompt(listOf("e".repeat(CONTEXT_ENTRY_MAX_CHARS) + "…"), turns).length

        val fitted = fitPrompt(listOf(entry), turns, budget)

        assertEquals(0, fitted.droppedTurns)
        assertTrue(fitted.prompt.contains(CONTEXT_HEADING))
        assertFalse(fitted.prompt.contains("e".repeat(CONTEXT_ENTRY_MAX_CHARS + 1)))
        assertTrue(fitted.prompt.contains("…"))
    }

    @Test
    fun journalContextGoesOnceEveryEarlierTurnHasGone() {
        val turns = listOf(user(long("old"), 1), model(long("older"), 2), user("now", 3))
        val budget = buildPrompt(emptyList(), listOf(user("now", 3))).length

        val fitted = fitPrompt(listOf("e".repeat(500)), turns, budget)

        assertFalse(fitted.prompt.contains(CONTEXT_HEADING))
        assertTrue(fitted.prompt.contains("now"))
        assertEquals(2, fitted.droppedTurns)
    }

    /** Last resort: a single message bigger than the window keeps its end, the newest words. */
    @Test
    fun aSingleHugeMessageKeepsItsEnd() {
        val text = "start " + "x".repeat(5_000) + " the end"
        val budget = 1_000

        val fitted = fitPrompt(emptyList(), listOf(user(text, 1)), budget)

        assertTrue(fitted.prompt.length <= budget)
        assertTrue(fitted.prompt.contains("the end<end_of_turn>"))
        assertFalse(fitted.prompt.contains("start"))
        assertTrue(fitted.prompt.contains(SYSTEM_FRAMING))
    }

    @Test
    fun fittingAnEmptyConversationStillHasNothingToAsk() {
        assertEquals(FittedPrompt("", 0), fitPrompt(listOf("an entry"), emptyList(), 100))
    }
}
