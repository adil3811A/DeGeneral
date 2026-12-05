package com.adll.de_general.feature.chat.domain

/**
 * How a conversation is spelled for Gemma.
 *
 * Pure text in, pure text out — no Compose, no platform types, no engine — so `commonTest` covers
 * every rule on every target. That is the same reason `Compatibility.kt` and `InstallCopy.kt` are
 * shaped this way, and it matters more here than usual: there is no engine yet, so this file is
 * the only part of the pipeline that can be *proved* correct before one exists.
 */

/**
 * Gemma's turn markers.
 *
 * The template is `<start_of_turn>{role}\n{text}<end_of_turn>`, with roles `user` and `model`, and
 * a trailing open `model` turn for the answer to land in. Worth knowing: **Gemma has no system
 * role.** The framing below is folded into the first user turn instead, which is what the model
 * card prescribes — inventing a `<start_of_turn>system` would produce a turn the model has never
 * been trained on.
 */
private const val TURN_START = "<start_of_turn>"
private const val TURN_END = "<end_of_turn>"

/**
 * What the companion is for.
 *
 * Deliberately modest. It is not told it has memory, tools, or any knowledge of this person beyond
 * the entries actually handed to it.
 */
internal const val SYSTEM_FRAMING: String =
    "You are Mindful Scribe, a private journalling companion running on this person's own " +
        "device. Be warm, brief and concrete. Ask at most one question. Never invent details " +
        "about their life that they have not told you."

/** Introduces the entries inside the first user turn. */
internal const val CONTEXT_HEADING = "Recent journal entries, newest first:"

/**
 * The prompt for the whole conversation so far.
 *
 * [turns] is every message in the transcript, oldest first, **including the one just sent** — by
 * the time this is called the new message is already a row in the database, so there is no
 * separate "pending message" argument to get out of step with it.
 *
 * [journalContext] is the raw text of the person's most recent entries, newest first — however
 * many exist, up to `CONTEXT_ENTRY_COUNT`. An empty list
 * omits the heading entirely rather than sending an empty section, which reads to a model as
 * "there are entries and they are blank".
 *
 * Everything it is given goes in. Deciding what to leave out so the prompt fits the model's window
 * is [fitPrompt]'s job; this function only spells the turns.
 *
 * Returns an empty string for an empty [turns] — there is nothing to ask.
 */
internal fun buildPrompt(
    journalContext: List<String>,
    turns: List<ChatMessage>,
): String {
    if (turns.isEmpty()) return ""

    return buildString {
        val first = turns.first()
        appendTurn(first.chatRole, opening(journalContext, first.text.trim()))
        turns.drop(1).forEach { appendTurn(it.chatRole, it.text.trim()) }

        // The open turn the model is expected to complete.
        append(TURN_START)
        append(ChatRole.Model.column)
        append('\n')
    }
}

/** The framing, the entries and the first thing the person said, as one turn's worth of text. */
private fun opening(journalContext: List<String>, firstMessage: String): String = buildString {
    append(SYSTEM_FRAMING)
    if (journalContext.isNotEmpty()) {
        append("\n\n")
        append(CONTEXT_HEADING)
        journalContext.forEach { entry ->
            append("\n- ")
            append(entry.trim())
        }
    }
    append("\n\n")
    append(firstMessage)
}

private fun StringBuilder.appendTurn(role: ChatRole, text: String) {
    append(TURN_START)
    append(role.column)
    append('\n')
    append(text)
    append(TURN_END)
    append('\n')
}

/** The longest a journal entry may be once it has to share the window with a long conversation. */
internal const val CONTEXT_ENTRY_MAX_CHARS = 600

/**
 * A prompt that fits, and how many of the oldest turns had to be left out of it.
 *
 * [droppedTurns] is what the chat screen reads to say "earlier messages are beyond what the model
 * can see". Nothing is deleted — the turns are still in the database and on screen; they are only
 * missing from what the model is handed.
 */
data class FittedPrompt(val prompt: String, val droppedTurns: Int)

/**
 * [buildPrompt], trimmed until it is no longer than [budgetChars].
 *
 * The transcript lives in the database and grows across days, so replaying it whole eventually
 * outgrows the model's window. This sheds in a fixed order, stopping the moment the prompt fits:
 *
 *  1. cap each journal entry at [CONTEXT_ENTRY_MAX_CHARS];
 *  2. drop the oldest turns, one at a time;
 *  3. drop the journal entries altogether;
 *  4. last resort — keep only the **end** of the newest message, the part most recently typed.
 *
 * What always survives: [SYSTEM_FRAMING], and the newest turn. After dropping, the first kept turn
 * is always a `user` turn — the framing is folded into the first user turn, so a transcript that
 * opened on the model's words would have nowhere to put it.
 *
 * Earlier turns go before journal context because the person can see the conversation and can
 * clear it; the entries are the only thing that tells the model who it is talking to.
 */
internal fun fitPrompt(
    journalContext: List<String>,
    turns: List<ChatMessage>,
    budgetChars: Int,
): FittedPrompt {
    val full = buildPrompt(journalContext, turns)
    if (full.length <= budgetChars) return FittedPrompt(full, droppedTurns = 0)

    var context = journalContext.map(::capEntry)
    var kept = turns
    fun current() = buildPrompt(context, kept)
    fun fitted() = FittedPrompt(current(), droppedTurns = turns.size - kept.size)

    if (current().length <= budgetChars) return fitted()

    while (kept.size > 1) {
        kept = dropOldest(kept)
        if (current().length <= budgetChars) return fitted()
    }

    context = emptyList()
    if (current().length <= budgetChars) return fitted()

    val newest = kept.last()
    val overhead = buildPrompt(context, listOf(newest.copy(text = ""))).length
    val room = (budgetChars - overhead).coerceAtLeast(0)
    kept = listOf(newest.copy(text = newest.text.trim().takeLast(room)))
    return fitted()
}

/** One entry, cut to [CONTEXT_ENTRY_MAX_CHARS] with an ellipsis so the model can tell it was cut. */
private fun capEntry(entry: String): String {
    val trimmed = entry.trim()
    if (trimmed.length <= CONTEXT_ENTRY_MAX_CHARS) return trimmed
    return trimmed.take(CONTEXT_ENTRY_MAX_CHARS).trimEnd() + "…"
}

/**
 * [turns] without its oldest turn, and without any `model` turns that would then lead it.
 *
 * Never empties the list: the newest turn is what is being answered.
 */
private fun dropOldest(turns: List<ChatMessage>): List<ChatMessage> {
    var rest = turns.drop(1)
    while (rest.size > 1 && rest.first().chatRole != ChatRole.User) rest = rest.drop(1)
    return rest
}
