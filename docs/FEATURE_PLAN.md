# Next features — read, edit, export, search

A plan, not a record. Nothing in here is built yet.

**Do `docs/BUG_FIX_PLAN.md` first.** F1 builds on B3's delete dialog, and F2 exists largely
*because* of B1: once Android backup is off, export / import is the only way a journal survives a
lost or replaced phone.

Order: **F1 → F2 → F3.** Each one is shippable on its own.

Decisions already made:

| Question | Decision |
|---|---|
| What can be edited | **Everything** — title, body, mood, tags, date, and Refine |
| Export format | **Markdown**, in a strict layout the app can read back |
| Import | **Yes**, from that same file |
| Importing into a journal that already has entries | **Merge, skip duplicates** (same timestamp *and* same text) |
| Search | Text search over the archive, alongside the existing date filter |

---

## F1. Read an entry in full, and edit it

### Why

Today an entry cannot be read after it is saved. `JournalScreen.kt`'s `EntryCard` cuts the body at
`maxLines = 6`, and the card does not respond to a tap. Anything longer than six lines is
write-only. There is also no edit: `JournalRepository.update()` exists, and nothing calls it.

### Navigation

New route in `navigation/Destinations.kt`:

```kotlin
/**
 * One entry, in full. A flat sibling of the tabs inside [MainGraph] for the same reason
 * [CreateJournal] is — nested under [Journal], the bar would stay up over it.
 */
@Serializable
data class EntryDetail(val id: Long)
```

and `CreateJournal` gains an argument, so the composer doubles as the editor:

```kotlin
/** Null writes a new entry; an id edits that one. */
@Serializable
data class CreateJournal(val entryId: Long? = null)
```

Changing `CreateJournal` from `data object` to `data class` touches every `navigate(CreateJournal)`
(the pencil FAB in `MainNavBar`) — they become `navigate(CreateJournal())`. Check
`MainTabsTest` / `selectedTab`: it matches by destination class, which still finds no tab, so the bar
still hides. Confirm the R8 keep rules in `androidApp/proguard-rules.pro` cover a route with a field
(they keep `$$serializer` for everything under `com.adll.de_general`, so they should — unverified
until a release build navigates to it).

### The detail screen

`feature/journal/ui/EntryDetailScreen.kt`. No new view model: it reads from the graph-scoped
`JournalViewModel` that the archive already uses —

```kotlin
val entry = state.entries.firstOrNull { it.id == id }
```

— which means an edit made in the composer shows up here the moment Room re-emits, with no
refresh logic.

It shows:

- date and time (`formatDayLabel` + `formatTime`, the same as the card);
- mood dot and label, title, tags;
- the **full** body — no `maxLines`, in a scrolling column.

Actions, as callbacks (the screen never sees a `NavController`): `onBack`, `onEdit(id)`,
`onRequestDelete(entry)`. Delete uses B3's dialog; on confirm, the graph pops back to the archive.

If `entry` is null after loading — deleted elsewhere — pop back rather than draw an empty page.

Theme: `SectionCard`, `spacing.cardPadding`, pill buttons (`MindfulShapes.full`),
`safeDrawingPadding()`. `MindfulIcons.Edit` already exists.

### The archive

`EntryCard` becomes clickable and calls `onOpen(entry.id)`. Keep the 6-line preview — the card is
a preview now, and that is the honest reading of `maxLines`. `MainGraph.kt` wires `onOpen` to
`navController.navigate(EntryDetail(id))`.

### Editing in the composer

`CreateJournalViewModel`:

- `startComposing(sessionKey, entryId)` — when `entryId` is set, load it with
  `repository.entry(id)` and prefill title, body, mood (`journalMoodOrNull`), tags (`decodeTags`)
  and the anchor (`anchorFor(localDateAt(entry.timestamp, zone), now, zone)`). Keep the loaded entry
  on the state as `editing: JournalEntry?`.
- `save()` — if `editing != null`, call a new `repository.edit(...)` instead of `write(...)`.
- `hasDraft` — for an edit, "differs from what was loaded", not "anything typed". Opening an entry
  and closing it unchanged must not ask "Discard?".
- Refine works unchanged; its undo is per-session, as now.

**Dates, the one subtle part.** `resolveAnchor` stamps the chosen day with *the current* time of
day. For an edit that would quietly move an entry written at 08:00 to whatever time it is now.
So:

- anchor unchanged → keep the **original timestamp exactly**;
- anchor changed → the **new date with the original time of day**.

That is a new pure function in `JournalDates.kt`, beside `resolveAnchor`:

```kotlin
/** [original]'s time of day, on [anchor]'s date. */
fun reanchor(original: Long, anchor: DateAnchor, nowMillis: Long, zone: TimeZone): Long
```

`CreateJournalScreen`: the heading at line 149 reads **"Edit entry"** when editing, **"New entry"**
otherwise. `dateCaption` ("Saved with the time of day you press Save.") is wrong for an edit — use
"Keeps the time it was first written." there.

### Repository

```kotlin
/** Same normalisation as [write], applied to an existing row. Keeps id and the AI columns. */
suspend fun edit(
    entry: JournalEntry,
    rawText: String,
    title: String?,
    mood: JournalMood?,
    tags: List<String>,
    timestamp: Long,
)
```

Trim, blank title → null, `encodeTags`, `mood.name` — exactly as `write` does. Pull the shared bits
into a private helper rather than copying them; three call sites doing it differently is what
`write`'s KDoc was written to prevent.

### Tests

- `JournalDatesTest` — `reanchor`: same day keeps the timestamp to the millisecond; new day keeps
  the time of day; a DST-change day in `America/New_York` does not throw.
- `JournalRepositoryTest` — `edit` normalises the same way `write` does; id and `fixed_text` are
  untouched. `FakeJournalDao.update` must replace the row in place.
- `CreateJournalViewModelTest` — prefill from an id; unchanged edit → no discard prompt; save calls
  `edit`, not `write`; an unknown id closes cleanly.

---

## F2. Export and import

### Why

After B1, nothing copies the journal off the phone — which is the point — so the person needs a
way to do it themselves, on purpose. Export writes a file they choose where to put; import reads it
back on a new phone.

### The format

Markdown, readable by a person in any editor, and strict enough to parse back. Pure code in
`feature/journal/domain/JournalExport.kt`, so all of it is testable in `commonTest`.

```markdown
# DeGeneral journal

<!-- degeneral-export v1 -->

## Thursday, Oct 22, 2026, 08:45 PM · A long walk
<!-- degeneral-entry timestamp=1792716300000 mood=Calm tag=walking tag=evening -->

The body, exactly as saved. Every line verbatim.
Blank lines too.

## Wednesday, Oct 21, 2026, 08:50 PM
<!-- degeneral-entry timestamp=1792630200000 -->

An entry with no title, mood or tags.
```

Rules:

- The `v1` marker is the version. Import refuses a file without it — better than half-importing
  someone's unrelated notes.
- The `##` heading is **for people only**. Import reads the date from `timestamp` (epoch millis,
  exact) and ignores the heading's date, which is formatted in the exporting phone's zone.
- The title is the text after ` · ` in the heading. No ` · ` means no title.
- `mood` is the `JournalMood` constant name; absent means none. An unknown name imports as no
  mood, the same leniency as `journalMoodOrNull`.
- Tags are `tag=` tokens on the metadata line, one per tag. Space-separated values are safe
  because `normalizeTag` strips all whitespace, so neither a tag nor a mood name can contain a
  space. (Built this way instead of the separate tags block first sketched here — one line, and
  no escaping rule needed for a tag that happens to read `-->`.)
- HTML comments do not render, so the file reads cleanly in any Markdown viewer.
- **Escaping.** A body line that starts with `## ` or `<!-- degeneral` would be mistaken for
  structure. On export, prefix such a line with a backslash (`\## …`); on import, strip one leading
  backslash from a line that starts with `\## ` or `\<!-- degeneral`. A body line that already began
  with `\## ` gets a second backslash — the rule round-trips.

**Exported fields:** timestamp, title, mood, tags, body (`rawText`).

**Not exported, on purpose — change this if you disagree:**

- `fixed_text`, `feeling_color`, `ai_question` — nothing writes them today.
- Chat messages. This is a journal export; the chat is a conversation with a model that can be
  had again.

### Functions

```kotlin
fun exportJournal(entries: List<JournalEntry>, zone: TimeZone): String

data class ParsedExport(val entries: List<JournalEntry>, val unreadable: Int)

/** Null when the file is not a DeGeneral v1 export at all. */
fun parseExport(text: String): ParsedExport?

/** What to insert: [incoming] minus anything already in [existing] (same timestamp and rawText). */
fun mergeImport(existing: List<JournalEntry>, incoming: List<JournalEntry>): List<JournalEntry>
```

An entry that cannot be parsed (missing or non-numeric timestamp, empty body) counts toward
`unreadable` and is skipped. The rest of the file still imports.

Duplicates are also skipped *within* the file, so importing the same export twice adds nothing the
second time.

`JournalRepository.importEntries(text): ImportCounts` ties these together — parse, merge against
`dao.getAll()`, insert the survivors in one transaction — and returns
`imported`, `skipped`, `unreadable`.

### Where it lives — and the layering rule

The buttons go in **Settings**, and `feature/settings` must not import `feature/journal`. Use the
pattern `AppContainer` already uses for the chat (`recentJournalEntries`, `saveInsight`): hand
Settings two lambdas and keep the journal types on the far side of them.

```kotlin
// feature/settings/domain/JournalTransfer.kt
data class ImportSummary(val imported: Int, val skipped: Int, val unreadable: Int)

class JournalTransfer(
    val export: suspend () -> String,
    /** Null when the file is not a DeGeneral export. */
    val import: suspend (String) -> ImportSummary?,
)
```

`AppContainer` builds it from `journalRepository`; `SettingsViewModel` takes it. That makes
`AppContainer` the only place that knows about both, which is its documented job.

### File pickers — the platform part

Compose has no file picker. Add an `expect` composable in `core/ui` — `core` because nothing about
it is journal-specific — following `KeepScreenAwake.kt`:

```kotlin
// core/ui/components/TextFilePicker.kt
class TextFilePicker(val save: (suggestedName: String, text: String) -> Unit, val open: () -> Unit)

@Composable
expect fun rememberTextFilePicker(
    onSaved: (Result<Unit>) -> Unit,
    onOpened: (Result<String>) -> Unit,
): TextFilePicker
```

**Android actual:** `rememberLauncherForActivityResult` with
`ActivityResultContracts.CreateDocument("text/markdown")` and `OpenDocument()`; write and read
through `context.contentResolver` on `Dispatchers.IO`. Accept `text/markdown`, `text/plain` and
`text/*` on open — many file managers label `.md` as plain text. Needs
`androidx.activity:activity-compose` in `shared`'s `androidMain.dependencies`; it is already in
`libs.versions.toml` as `androidx-activity-compose`.

**iOS actual:** an honest stub that reports "Export isn't available on iOS yet." iOS has never run,
and a `UIDocumentPickerViewController` bridge nobody can test is not worth writing blind. If you
want the real thing, it is its own plan.

The file name defaults to `degeneral-journal-2026-10-25.md` (today's date). The person picks where
it goes — that may be Google Drive, and that is their decision, not the app's.

### Copy — the honesty rules apply

In the Settings card, under **Your journal**:

- **Export journal** — caption: *"Saves every entry to a Markdown file you choose. The file is
  plain text and is not protected by the app — anyone who has it can read it."* No word about
  encryption.
- **Import journal** — caption: *"Adds entries from a DeGeneral export. Entries you already have
  are skipped."*

Results, as a short message in the card:

- *"Exported 42 entries."*
- *"Imported 40. Skipped 2 already in your journal."* — and *"3 couldn't be read."* only when
  non-zero.
- *"That file isn't a DeGeneral export."*

`privacy.html`: add a paragraph — export writes a plain, unencrypted file to a place the person
chooses; once it leaves the app, its safety is the person's to manage.

### Tests (`commonTest`, `JournalExportTest.kt`)

- **Round trip:** `parseExport(exportJournal(entries))` returns the same entries (ignoring `id`).
- A body containing lines that start with `## `, `<!-- degeneral`, `\## `.
- Emoji, non-Latin scripts, Windows line endings (`\r\n`) on import.
- An entry with no title, no mood, no tags; an unknown mood name.
- A file with no `v1` marker → `null`.
- One broken entry among good ones → good ones import, `unreadable == 1`.
- `mergeImport` skips matches on timestamp + text, keeps same-text-different-time, and dedupes
  within the incoming list.

---

## F3. Search

### Why

With more than a few weeks of entries, the date filter is the only way to find anything, and it
only helps if you remember the day.

### Logic

A pure function in a new `feature/journal/domain/JournalSearch.kt`:

```kotlin
/** Entries whose title, body or tags contain [query], ignoring case. Blank matches everything. */
fun searchEntries(entries: List<JournalEntry>, query: String): List<JournalEntry>
```

It composes with the date filter — `JournalUiState.visibleEntries` becomes
`searchEntries(entriesOn(entries, filter, nowMillis, zone), query)` — so "Yesterday" + "walk"
means both.

No database change. Entries are already in memory through `observeAll()`, and a substring scan over
a personal journal is instant. SQLite FTS is the next step only if someone's journal makes this
slow, and nobody's has yet.

### State and UI

- `JournalUiState.query: String = ""`, `JournalViewModel.onQueryChange(text)`.
- A pill-shaped search field (`MindfulShapes.full`) above the date chips in `JournalScreen`, theme
  spacing only, no raw `dp`.
- A search glyph: `MindfulIcons` has no `Search` today. Add one from Material Symbols path data, and
  **split the path string at fixed columns, never on whitespace** — the spaces are part of the path
  grammar.
- Empty result: *"No entries match "walk"."* — and, when a date filter is also on, offer the same
  "Show all" way back the filtered-empty state already has. Extend `filteredEmptyMessage` rather
  than adding a second message property.

### Tests

`JournalUiStateTest.kt` / a new `JournalSearchTest.kt`:

- case-insensitive match in title, body, and tag;
- blank query returns everything;
- query × date filter combinations;
- the empty-message wording with and without a date filter.

---

## Verify

After each feature:

```
./gradlew :shared:testAndroidHostTest
./gradlew :androidApp:assembleDebug
```

Then by hand on a device:

- **F1** — tap an entry, read a long one in full; edit it and change the mood, see the detail page
  update; change the date and check the time of day stayed; open and close an entry unchanged and
  get no discard prompt; delete from the detail page.
- **F2** — export, open the file in another app and check it reads cleanly; **uninstall, reinstall,
  finish onboarding, import** — every entry comes back with its date, mood and tags. Import the same
  file again and get "Skipped N". This round trip is also the real test that B1's "no backup" is
  survivable.
- **F3** — search a word from a body, a title and a tag; combine with Yesterday.
- **Release build once** (`./gradlew :androidApp:bundleRelease`) and navigate to `EntryDetail` and
  an edit — the first time R8 sees a route with a field.

None of this has been built, run or visually checked by Claude. There is no AVD on this machine, and
the iOS side remains unverified as always.
