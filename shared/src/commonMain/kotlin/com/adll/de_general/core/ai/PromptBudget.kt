package com.adll.de_general.core.ai

/**
 * How much text a prompt may carry.
 *
 * The two limits [LlamatikEngine] configures live here rather than as private constants beside it,
 * because the features building prompts have to respect them and a feature must not guess at a
 * number the engine owns. One definition, read by both sides.
 */

/** Long enough for a thoughtful paragraph, short enough that a slow phone still finishes. */
internal const val MAX_TOKENS = 512

/**
 * The KV window. Gemma 3 handles far more, but every token of context costs memory on a device
 * that also has to hold the weights.
 */
internal const val CONTEXT_LENGTH = 4096

/** Tokens a prompt may use and still leave room for a full answer. */
internal const val PROMPT_TOKEN_BUDGET: Int = CONTEXT_LENGTH - MAX_TOKENS

/**
 * There is no tokenizer in this app, so the budget is enforced in characters.
 *
 * Three characters per token is deliberately pessimistic for English, where the usual figure is
 * nearer four. Erring short costs an older turn; erring long costs the whole reply. This is an
 * internal estimate that never reaches the screen — if Llamatik ever exposes a tokenize call, count
 * real tokens and delete it.
 */
internal const val CHARS_PER_TOKEN_ESTIMATE = 3

/** The longest prompt, in characters, that the model is expected to hold. */
internal const val PROMPT_CHAR_BUDGET: Int = PROMPT_TOKEN_BUDGET * CHARS_PER_TOKEN_ESTIMATE
