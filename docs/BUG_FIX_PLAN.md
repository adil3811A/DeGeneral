# Bug fixes — before any new feature

A plan, not a record. Nothing in here is built yet.

Three bugs and two pieces of housekeeping, found by reading the tree at `1f02a7b`. Do them in this
order: B1 breaks the product's one promise, B2 breaks the chat for anyone who uses it for a week,
B3 can lose an entry to a mis-tap. `docs/FEATURE_PLAN.md` comes after all of this.

Decisions already made, so they do not get re-litigated mid-fix:

| Question | Decision |
|---|---|
| Android cloud backup | **Off** |
| Device-to-device transfer to a new phone | **Off as well** — nothing leaves the device by any route |
| Chat longer than the model can see | Drop the oldest turns **and** say so on screen |
| Journal delete | **Confirm dialog**, the same pattern Clear chat already uses |

---

## B1. The journal leaves the device through Android backup

**Severity: ship-blocker.** It contradicts `CLAUDE.md` ("entries never leave it") and `privacy.html`
("DeGeneral does not provide cloud synchronization").

### What is wrong

`androidApp/src/main/AndroidManifest.xml:10`:

```xml
android:allowBackup="true"
```

and no `android:dataExtractionRules`. With that, Android's Auto Backup is free to copy everything
under the app's private storage to the user's Google Drive, and device-to-device transfer copies it
to a new phone during setup:

- the Room database (`getDatabasePath(...)`) — every journal entry and every chat message;
- `files/preferences/` — the theme file;
- `files/models/` — the ~770 MB weights. Auto Backup has a 25 MB per-app quota, so in practice a
  cloud backup with the model present *fails*, and one taken before the download finished
  *succeeds* with the journal in it. Neither is something the app chose.

The app never asked for any of this; it is the template default.

### Fix

Two attributes and one new XML file. Both halves are needed, because the platform changed the rules
at Android 12:

- **API 26–30:** `allowBackup="false"` turns off cloud backup *and* device transfer.
- **API 31+ (targetSdk 31+, and we target 37):** `allowBackup="false"` turns off cloud backup only.
  Device-to-device transfer **still happens** unless `dataExtractionRules` excludes it.

`AndroidManifest.xml`, on `<application>`:

```xml
android:allowBackup="false"
android:dataExtractionRules="@xml/data_extraction_rules"
```

New file `androidApp/src/main/res/xml/data_extraction_rules.xml`:

```xml
<?xml version="1.0" encoding="utf-8"?>
<!--
    The journal never leaves this device. Not to Google Drive, and not to a new phone.
    Moving a journal between phones is Export / Import (docs/FEATURE_PLAN.md, F2), which the
    person starts on purpose.
-->
<data-extraction-rules>
    <cloud-backup>
        <exclude domain="root" path="." />
        <exclude domain="file" path="." />
        <exclude domain="database" path="." />
        <exclude domain="sharedpref" path="." />
        <exclude domain="device_root" path="." />
        <exclude domain="device_file" path="." />
        <exclude domain="device_database" path="." />
        <exclude domain="device_sharedpref" path="." />
    </cloud-backup>
    <device-transfer>
        <exclude domain="root" path="." />
        <exclude domain="file" path="." />
        <exclude domain="database" path="." />
        <exclude domain="sharedpref" path="." />
        <exclude domain="device_root" path="." />
        <exclude domain="device_file" path="." />
        <exclude domain="device_database" path="." />
        <exclude domain="device_sharedpref" path="." />
    </device-transfer>
</data-extraction-rules>
```

**Unverified:** the domain list is written from the platform documentation, not checked against
lint here. If lint flags a domain as redundant or unknown, follow lint — the intent is "exclude
everything", and the exact spelling is the platform's call, not ours.

### Consequences — say these out loud, do not discover them later

- **A lost or replaced phone now means a lost journal**, until F2 (Export / Import) ships. That is
  the price of the promise, and it is why F2 is in the feature plan rather than "later".
- **Testers on earlier alphas may already have a Drive backup.** It lives in their Google account
  until Google expires it (backups of a device unused for a while are deleted by Google, on Google's
  schedule). The app cannot delete it and the fix does not reach back in time. If you want, tell
  testers in the release notes; the user can remove it from Google Drive → Backups themselves.
- **`privacy.html`** — add one line to "Privacy at a glance": *"DeGeneral opts out of Android
  backup and device-to-device transfer, so your journal is not copied to Google Drive or to a new
  phone."* That is a claim the manifest now makes true; it was false until this fix.

### Verify

On a device or emulator with this build installed:

```
adb shell bmgr enabled
adb shell bmgr backupnow com.adll.de_general
adb shell dumpsys backup | grep -A3 de_general
```

Expected: `backupnow` reports the package as not eligible / backup disabled, and nothing is
uploaded. **Device-to-device transfer cannot be tested without two phones** — the manifest change is
the whole fix, and it stays unverified until someone moves a phone.

---

## B2. Prompts outgrow the model's context — chat stops working

**Severity: high.** Every chat user hits it eventually, and the only way out today is Clear chat.

### What is wrong

- `feature/chat/domain/ChatPrompt.kt` → `buildPrompt` replays **the whole persisted transcript** on
  every turn. The transcript lives in Room, so it grows across days and app restarts. The KDoc
  admits it: *"truncating is a decision that belongs where the token count is known, and nothing
  counts tokens today."*
- It also prepends `CONTEXT_ENTRY_COUNT` (3) journal entries, **uncapped** — one long entry can
  fill the window by itself.
- `core/ai/LlamatikEngine.kt`: `CONTEXT_LENGTH = 4096`, `MAX_TOKENS = 512`. So the prompt has
  roughly 3,584 tokens to fit in, and nothing makes sure it does.
- **The same bug exists in Refine.** `feature/journal/domain/PolishPrompt.kt` puts the whole body
  into the prompt with no cap, so a very long entry overflows the composer's polish pass too.

**Unverified: what Llamatik does on overflow.** It might return an error through `onError`, silently
drop the start of the prompt (which would cut off the framing), or crash in native code. Before
fixing, reproduce it once — paste ~20,000 characters into the chat and send — and note the result
in this section. It decides how urgent B2 is, not whether to fix it.

### Fix

**1. A budget, in `core/ai`.** Make the numbers features need public, next to where they are
defined, so they cannot drift:

```kotlin
// core/ai/LlamatikEngine.kt (or a small core/ai/PromptBudget.kt)
const val CONTEXT_LENGTH = 4096
const val MAX_TOKENS = 512

/** Tokens a prompt may use and still leave room for a full answer. */
const val PROMPT_TOKEN_BUDGET: Int = CONTEXT_LENGTH - MAX_TOKENS

/**
 * There is no tokenizer in this app, so the budget is enforced in characters. Three characters per
 * token is deliberately pessimistic for English (the usual figure is nearer four) — erring short
 * costs an older turn; erring long costs the whole reply.
 */
const val CHARS_PER_TOKEN_ESTIMATE = 3

const val PROMPT_CHAR_BUDGET: Int = PROMPT_TOKEN_BUDGET * CHARS_PER_TOKEN_ESTIMATE
```

This is an internal estimate. It is **never shown on screen**, so the honesty rule ("never show a
number the app did not measure") is not in play. If Llamatik turns out to expose a tokenize call,
switch to real counts and delete the estimate.

`feature/` importing `core/` is allowed by the layout rules.

**2. A pure function that fits the prompt**, in `ChatPrompt.kt`, beside `buildPrompt`:

```kotlin
data class FittedPrompt(val prompt: String, val droppedTurns: Int)

internal fun fitPrompt(
    journalContext: List<String>,
    turns: List<ChatMessage>,
    budgetChars: Int,
): FittedPrompt
```

It sheds in this order, stopping as soon as the prompt fits:

1. Cap each journal entry at a fixed length (start with 600 characters, ending in `…`).
2. Drop the **oldest** turns, one at a time.
3. Drop the journal context entirely.
4. Last resort: truncate the **start** of the newest message, keeping its end — the part the person
   most recently typed.

Rules that always hold:

- `SYSTEM_FRAMING` is always present.
- The newest user turn is always present.
- After dropping, the first kept turn must be a `user` turn — Gemma's template alternates and the
  framing is folded into the first user turn (see the KDoc on `TURN_START`). If dropping leaves a
  `model` turn first, drop that one too.
- `buildPrompt` stays as the formatter; `fitPrompt` decides *what* goes in and calls it.

**3. The view model.** `ChatViewModel.generateReply` calls `fitPrompt(context, messages,
PROMPT_CHAR_BUDGET)` instead of `buildPrompt`. Add to `ChatUiState`:

```kotlin
/**
 * Older turns were left out of the last prompt because the model could not hold them. Stays
 * true until the chat is cleared — it describes the conversation, not a moment, so it is not
 * a [notice].
 */
val olderTurnsHidden: Boolean = false,
```

Set it from `droppedTurns > 0`; reset it in `confirmClear`.

**4. The screen.** In `ChatScreen`, when `olderTurnsHidden` is true, a quiet `labelSmall` line in
`onSurfaceVariant` above the transcript:

> Earlier messages are beyond what the model can see. Clear chat to start fresh.

No count of tokens or messages — the app estimated them, it did not measure them. The full history
stays on screen and in the database; only the prompt is trimmed.

**5. Refine.** In `CreateJournalViewModel.refine()`, before loading the model: if the body is longer
than the budget allows after the polish prompt's own framing, stop with

```kotlin
PolishState.Failed("This entry is too long to refine in one go.")
```

Do **not** truncate the person's text silently. Refine *replaces* the body when accepted, so a
truncated prompt would offer to replace a long entry with half of it.

### Tests (`commonTest`)

`ChatPromptTest.kt`:

- a transcript that fits is returned unchanged, `droppedTurns == 0`;
- an over-long transcript fits within `budgetChars` after fitting;
- the newest user turn is always in the prompt;
- the first kept turn is a `user` turn, even when dropping lands on a `model` turn;
- `droppedTurns` counts exactly what was dropped;
- a long journal entry is capped before any turn is dropped;
- empty journal context still omits the heading (the existing rule must survive).

`CreateJournalViewModelTest.kt`: an over-long body makes Refine fail with the message above and
never calls the engine.

---

## B3. Deleting a journal entry does not ask first

**Severity: medium.** One mis-tap loses an entry with no undo. Clearing the chat — which matters
less — already asks.

### What is wrong

`feature/journal/ui/JournalScreen.kt:268`:

```kotlin
TextButton(onClick = onDelete) { Text("Delete", …) }
```

goes straight to `JournalViewModel.deleteEntry`, which deletes.

### Fix

Mirror the chat's clear exactly — `ChatViewModel.requestClear` / `cancelClear` / `confirmClear`
and the `AlertDialog` at `ChatScreen.kt:242`. Same shape, so the two dialogs feel like one app.

`JournalUiState`:

```kotlin
/**
 * The "Delete this entry?" dialog is up, for this entry. Held here rather than in the screen so
 * it survives rotation, like the chat's clear dialog.
 */
val pendingDelete: JournalEntry? = null,
```

`JournalViewModel`: replace the public `deleteEntry` with

- `requestDelete(entry)` — sets `pendingDelete`;
- `cancelDelete()` — clears it;
- `confirmDelete()` — clears it, then runs today's delete body (same error handling).

`JournalScreen`: the Delete button calls `onRequestDelete(entry)`; when `state.pendingDelete != null`,
show the dialog. Copy:

- Title: **Delete this entry?**
- Text: **This can't be undone.** (True — there is no trash, no backup after B1.)
- Buttons: **Delete** / **Keep it**

`navigation/MainGraph.kt`: wire the three callbacks in place of `onDelete`. The preview in
`JournalScreen.kt` (~line 312) needs the new parameters too.

### Tests

`JournalUiStateTest.kt` or a new `JournalViewModelTest.kt` against `FakeJournalDao`:

- request → cancel: entry still there, `pendingDelete == null`;
- request → confirm: entry gone, `pendingDelete == null`;
- confirm with nothing pending does nothing.

---

## H. Housekeeping

Small, but each one bites eventually.

1. **`androidApp/release/` is untracked and not ignored.** It holds a 41 MB `DeGernal.aab` and an
   `androidApp-release/` folder. One `git add .` puts a release bundle in the history forever. Add
   to `.gitignore`:

   ```
   androidApp/release/
   ```

2. **The version name and the last commit disagree.** Commit `1f02a7b` is titled *"bump version to
   1.0-alpha-02"*, but `androidApp/build.gradle.kts` has `versionName = "1.0-alpha-03"` and
   `versionCode = 4`. Decide which is right before the next Play upload — Play rejects a
   `versionCode` it has already seen, and the name is what testers see. This plan does not pick for
   you.

---

## Verify

Run in this order, after all three fixes:

```
./gradlew :shared:testAndroidHostTest
./gradlew :androidApp:assembleDebug
```

Expected: tests green, including the new `ChatPromptTest` and delete cases; the debug build
assembles with no new lint errors from the manifest.

Then by hand on a device:

- **B1** — the `bmgr` checks above report backup disabled.
- **B2** — a long chat (or one ~20k-character message) still gets a reply, and the "Earlier
  messages…" line appears; Clear chat makes it go away. Refine on a very long entry shows
  "This entry is too long to refine in one go." and changes nothing.
- **B3** — Delete opens the dialog; rotate with it open and it stays; Keep it leaves the entry;
  Delete removes it.

None of this has been run or visually checked by Claude — there is no AVD on this machine. A green
build is not a rendered screen.
