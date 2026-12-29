# Session History & Stats — Design

## Key files

| File | Role |
|---|---|
| `SessionRecord.kt` | Room `@Entity` (table `sessions`): id, startTimeMs, plannedMinutes, effectiveMinutes, completedNaturally |
| `CalmOtterDatabase.kt` | Single-entity Room database, `allowMainThreadQueries()` (see CLAUDE.md — deliberate, tiny dataset, called from a receiver with no coroutine scope) |
| `SessionRecordDao.kt` | Room DAO |
| `SessionHistoryManager.kt` | Thin wrapper over the DAO; singleton |
| `SessionStreak.kt` | Pure streak calculation, no Context |
| `WeeklyGoalManager.kt` | Plain-`SharedPreferences` optional goal (`GoalType.SESSIONS` \| `MINUTES` + target) |
| `SessionCsvExporter.kt` | Pure CSV serialization, RFC 4180 quoting |
| `HistoryActivity.kt` | ActionBar chrome + `showGoalDialog`/`showClearConfirmDialog` state; the dialogs themselves live in `HistoryScreen.kt`/`HistoryWeek.kt` |
| `ui/screens/HistoryScreen.kt` | Stats bar, session list, empty state, `ClearHistoryConfirmDialog` |
| `ui/screens/HistoryWeek.kt` | The weekly part, split out of `HistoryScreen.kt`: `WeekOverviewCard` (streak + chart + summary), `WeeklyGoalSection`, `WeeklyGoalDialog` |
| `ui/screens/WeeklyChart.kt` | The weekly bar chart Composable |

## Streak algorithm (`SessionStreak.currentStreakDays`)

Builds a `Set` of "day starts" (midnight-normalized `Calendar` epoch millis,
local timezone) that have ≥1 session. Starting from today's day-start: if
today isn't in the set, step back one day first (so an ongoing streak isn't
broken just because today hasn't happened yet); if that day isn't in the set
either, the streak is 0. Otherwise it counts backward one day at a time
while each day is present, incrementing a counter. Pure function, takes
`now` as a parameter for testability (`SessionStreakTest`).

## CSV export path

`HistoryActivity.exportHistory()` writes `SessionCsvExporter.toCsv(...)` to
a file in `cacheDir`, then shares it via `FileProvider` (authority
`$packageName.fileprovider`, paths configured in `res/xml/file_paths.xml`)
with `ACTION_SEND` + `FLAG_GRANT_READ_URI_PERMISSION` — this avoids
`FileUriExposedException` on modern Android, which a raw `file://` URI would
trigger. Columns: `Data,Ora,Minuti pianificati,Minuti effettivi,Esito` (the
CSV is Italian regardless of app locale — this hasn't been revisited since
CSV export predates the `values-en/` translation).

## Why `HistoryActivity` has no `resumeSignal`

Unlike `MainActivity`/`OnboardingActivity`, `HistoryActivity` never needs to
re-read OS-level permission state — its data (`sessions`, `goal`) only
changes from actions taken *within* this screen (clear, goal edit), so it's
reloaded directly after those actions rather than on every `onResume()`.

## From non-Compose dialogs to Compose Material3

The weekly-goal editor and the clear-history confirmation used to be built
with `AlertDialog.Builder` + raw `View`s (`RadioGroup`, `EditText`,
`LinearLayout`), not Compose `AlertDialog` — documented at the time as a
deliberate, consistent choice across the codebase for one-off native
dialogs, alongside what was then `MainActivity.promptPasswordThenOpenAllowedApps()`,
explicitly warning against "fixing" any one of them in isolation.

That password-verify dialog was pulled out of this group first, on direct
request ("non è material" — it visually stood out against a 100%-Compose
app), replaced by a shared `ui/screens/PasswordVerifyDialog.kt` (also used
by `BlockScreen`'s own unlock dialog, Compose from the start, predating
this native-dialogs note entirely). The other two ("uniforma" — make it
consistent) were converted the same way right after, closing out the
group rather than leaving a two-native-one-Compose split:

- **`WeeklyGoalDialog`** (`HistoryWeek.kt`) — the `RadioGroup` (goal
  type: sessions/minutes) first became two Material3 `RadioButton`s, then
  was replaced again by a pill-chip row (see "Preset target chips" below —
  both the type and the target ended up as chip rows, one shared idiom).
  The `EditText` numeric target field originally became an
  `OutlinedTextField` with `KeyboardType.Number` — also later replaced
  entirely with a preset chip row, no free-form number entry at all.
- **`ClearHistoryConfirmDialog`** (`HistoryScreen.kt`) — a plain
  title+message+confirm/cancel `AlertDialog`, no state of its own.
- **`HistoryActivity` now owns only two booleans**
  (`showGoalDialog`/`showClearConfirmDialog`) plus what happens on
  save/confirm (write through `weeklyGoalManager`/`historyManager`, refresh
  `goal`/`sessions`) — same shape as `SettingsActivity`'s
  `onManageAppsVerified`/`BlockScreen`'s `onUnlocked`. All per-dialog form
  state (selected goal type, target text, validation error) lives inside
  the dialog composables themselves, not hoisted in the Activity — same
  reasoning as `PasswordVerifyDialog`: since each is only ever composed
  inside `if (show) { ... }`, Compose tears down its `remember`ed state on
  dismiss, so reopening is naturally blank without a manual reset.
- **Trigger paths stayed exactly as they were**: `WeeklyGoalDialog` still
  opens from a Compose button inside `HistoryScreen` itself
  (`onEditGoal`); `ClearHistoryConfirmDialog` still opens from the native
  ActionBar menu (`onOptionsItemSelected`, `MENU_CLEAR` — the menu
  itself is unavoidably a platform `Menu`/`MenuItem`, `WITH_ACTION_BAR`
  `themeVariant`, not something to convert to Compose) — only what each
  trigger *shows* changed, not how it's reached. (That menu was an
  overflow at the time; it later became two always-visible icons — see
  "From an overflow menu to two ActionBar icons" below — but it's still
  the same `onOptionsItemSelected` path.)

## Card-based visual redesign

Before this pass, `HistoryScreen` was the one remaining screen not using
the tinted-card language established everywhere else (`SettingsScreen.kt`:
`Surface(shape = RoundedCornerShape(20.dp), color = primary.copy(alpha =
0.06f))` sections with `onSurface.copy(alpha = 0.08f)` dividers between
subsections). Requested directly ("fai una proposta migliore di UI/UX
coerente con il resto dell'app"):

- **`StatsBar`** (sessions/total time/completed) is now that same tinted
  `Surface` instead of a flat `Row.background(colorScheme.surface)` bar —
  it stays the non-scrolling top bar it always was (see the class doc for
  why: mirrors the old `NestedScrollView` layout), just re-skinned.
- **`WeekOverviewCard`** (new) groups streak text + `WeeklyChart` + weekly
  summary + `WeeklyGoalSection` into one tinted card with a divider before
  the goal section — previously these floated directly on the page as
  separate elements.
- **`SessionRow`** is now a `Card` tinted `primary.copy(alpha = 0.04f)`,
  not `Row.background(colorScheme.surface)` — the same contrast bug just
  fixed in `AllowedAppsScreen.kt` (`surface` equals `background` in every
  light palette per `CalmOtterTheme.kt`, so a "plain surface" row was
  indistinguishable from the page itself in light mode).
- **"Set goal"/"Edit goal"** is now a `FilledTonalButton` instead of a
  `TextButton`, with explicit `containerColor`/`contentColor` (`primary`
  at 0.14f alpha / `primary`) rather than
  `ButtonDefaults.filledTonalButtonColors()`'s default, which reads
  `secondaryContainer`/`onSecondaryContainer` — roles `CalmOtterTheme.kt`
  never customizes per palette, the same "surfaceVariant trap" documented
  in CLAUDE.md and fixed for `Switch`/`Checkbox` elsewhere in the app.
- **Deliberately not touched: `Modifier.calmBackground()`.** It was
  briefly considered for this screen too, but `CalmBackground.kt`'s own
  doc comment already rules it out on purpose: it's reserved for
  Home/Onboarding/BlockScreen — "opening" or active-session screens — and
  explicitly *not* Settings/History, which stay navigation/administration
  screens. Applying it here would have contradicted that documented
  boundary rather than extended it.
- **`LinearProgressIndicator`'s `trackColor`** (goal progress bar) is now
  explicit (`onSurface.copy(alpha = 0.12f)`), not the M3 default — which
  reads `surfaceVariant`, rendering a fixed lavender track regardless of
  the selected palette. Same trap, one more instance of it.

## Preset target chips + chip type selector (`WeeklyGoalDialog`)

Requested directly ("invece della input box cosa possiamo inserire?"):
the numeric target `OutlinedTextField` + keyboard was replaced with a row
of preset chips, one per `GoalType`, using the exact same pill style as
`DurationChipRow` in `MainScreen.kt` (Home's own pause-duration picker) —
`Surface(shape = RoundedCornerShape(50), color = primary.copy(alpha =
0.22f selected / 0.08f unselected))`, not `FilterChip`, whose default
colors read the same uncustomized `secondaryContainer`/`surfaceVariant`
roles as everything else in this trap.

Presets: `SESSION_GOAL_PRESETS = [3, 5, 7, 10, 14]`,
`MINUTE_GOAL_PRESETS = [120, 180, 300, 420, 600]` (2h/3h/5h/7h/10h, labeled
via the existing `formatMinutes()`). Both start above the trivial floor —
1 session or a few minutes a week would be met by accident — on explicit
request ("partirò da 3 a crescere per le sessioni, per le ore da 2h... un
minimo di sfida!"), and both lists share the same "5 presets, widening
gaps" shape despite different starting points. Switching `GoalType` resets
`selectedTarget` to the new type's first preset *only* if the current
value isn't already one of the new type's presets (so re-opening the
dialog on an existing goal, or flipping type and back, doesn't silently
change the selection). No validation state exists anymore — every preset
is by construction a valid target, so `weekly_goal_invalid` and
`weekly_goal_target_hint` were deleted from both `strings.xml` files as
dead resources rather than left unused.

Immediately after ("invece dei radio button, si può fare di meglio?"),
the type selector (sessions/minutes) was converted from two
`RadioButton`s to a second chip row using the exact same pill style —
one selection idiom for the whole dialog instead of two. Both rows are
now `GoalChipRow<T>` (private, generic over the chip's value type: `T =
GoalType` for the 2-item non-scrolling type row, `T = Int` for the
5-item horizontally-scrolling target row) instead of two separate
near-duplicate composables. `RadioButton`/`RadioButtonDefaults`/
`Modifier.selectable`/`Role.RadioButton` were removed from this file
entirely along with their now-unneeded imports.

## From an overflow menu to two ActionBar icons

`HistoryActivity`'s two actions — export and clear — both sat behind the
`⋮` overflow (`SHOW_AS_ACTION_NEVER`). On request ("invece del menù con i
tre puntini, possiamo mettere 2 icone materiali?") they were promoted to
always-visible icons (`SHOW_AS_ACTION_ALWAYS`) with `setIcon(...)`. With
exactly two actions, the overflow was spending a tap to hide what fits in
the bar.

- **Export uses the Material *share* glyph, not a download/save one.**
  `exportHistory()` writes the CSV to `cacheDir` and opens an
  `ACTION_SEND` chooser — nothing lands anywhere the user could go back
  and find. A download icon would promise a file in Downloads that
  doesn't exist.
- **Clear uses the trash glyph and still goes through
  `ClearHistoryConfirmDialog`.** The confirmation matters *more* now, not
  less: an always-visible icon is easier to hit by accident than a buried
  menu item, and the action is irreversible.
- **Both icons are outlined and tint with `?attr/colorPrimary`** (since
  2026-10-16), so they follow the palette and dark mode without per-theme
  drawables. Until then they were the filled glyphs in
  `?attr/colorControlNormal`, like the up arrow: near-black, the darkest
  things on the page, with the trash always shouting (reported). Moving
  both into the `⋮` overflow was tried on the emulator and set aside: the
  icons in the bar had been asked for on purpose.
- **The `menu.add(...)` titles were kept.** They're not redundant now
  that there are icons — Android surfaces them as the long-press tooltip
  and the TalkBack label (confirmed via `uiautomator dump`: the two items
  expose `content-desc="Export history"` / `"Clear history"`), so the
  icons aren't mute for anyone who doesn't recognise them.

### Side effect: the app now has no overflow popup at all

`HistoryActivity` was the only `onCreateOptionsMenu` in the app, so after
this change nothing shows an ActionBar popup menu. That makes the
`actionBarPopupTheme` / `ThemeOverlay.CalmOtter.*.PopupMenu` block in
`values/themes.xml` — added earlier specifically to stop the History
overflow rendering in the wrong palette — dead for the moment. It was
**left in place deliberately** rather than deleted: it costs nothing,
removing theme attributes risks regressions that wouldn't surface until
some future screen adds a menu, and that future screen would want it
back. If it's still unused when other cleanup happens, that's the time to
drop it.

## The empty state, when there is nothing to show yet

Before the first session, the page was a 100dp otter, two lines of grey
text, and the weekly-goal card — which, with no goal set, contained a
single centred button and nothing else. Three loose elements on an
otherwise white page: it read as a screen that had failed to load rather
than as a page waiting to fill up.

`EmptyHistory` now opens with the otter at 132dp — the same size Home
draws it — inside a 180dp circle tinted `primary` at 5%. The halo is what
ties this page to Home's pond; it is deliberately **static**, because
Home's animated ripples mean "waiting for you to start", which is true
there and not on a read-only page.

Under it sits one line from `history_empty_phrases`, picked at random per
screen opening (`stringArrayResource` + `remember`), italic inside a
`CalmCard`. That array is its own, **not** `pause_phrases`: those go
through `PhraseManager`, which returns null when the user has switched
off phrases during the pause — a preference about a different context
that would leave this page with a hole where the text belongs. The
existing `history_empty` string lost its second line ("Avvia la tua prima
pausa") and became just the title, since the phrase now carries the
invitation.

**And nothing else — no weekly goal here.** `WeeklyGoalSection` used to
be rendered in the empty state too, with `weekSessions`/`weekMinutes` at
0, to keep "Imposta obiettivo" reachable at all times. That was asked for
once and then withdrawn: before the first pause, a goal prompt reads as a
commitment to sign up to before you are allowed to begin, and this app
does not push. The goal now lives only in `WeekOverviewCard`, which
exists only once there are sessions to measure — see User Story 3's
fourth acceptance criterion.

`WeeklyGoalSection` did gain a `weekly_goal_none` line ("Nessun obiettivo
per questa settimana"), shown in place of the progress bar when
`goal == null`. Without it the section was a page-wide card containing
one centred button and no indication of what the card was for. It is
phrased as the missing datum, not as a second invitation: the button
underneath is already the call to action.


## Redesign pass: the session list

Two changes from the Stitch redesign.

**The outcome badge is round.** It used to be a rounded square; the session
row is the only place on the page with a small filled shape, and a circle
ties it to the pause screen's action badges rather than to the cards around
it. Colours: `primary` tint for a session that ran its course, `muted` grey for
one ended early — and the group arc on the otter mark is unchanged. Until
2026-10-16 the early one was `error` red: the only bright colour in the app,
it read as "wrong" for a choice the app does not judge (the row's text
already says how it ended).

**A reflective line closes the list.** The mockup ends the page with a quote
card; it is picked at random from `pause_phrases` on every opening, the same
pool the pause itself draws from, so the register matches. It is read
straight from resources rather than through `PhraseManager`: that manager
answers the "show phrases during the pause" preference, which is worded that
way because it means exactly that — what you are shown while you are stuck
with it. This is the last line of a page you chose to open and leave when you
like.

The mockup also marked night-time sessions with a moon glyph. Dropped on
request: the data exists (start time), but it is one more signal to learn on
a row that already carries date, outcome, companions and duration.


## Redesign pass: eight things, checked against the mockup one by one

Reported together against "Calm Otter - History & Journey" (Stitch project
`3158702940609906617`), none of them touching a number — all layout, all
on `HistoryScreen.kt`/`WeeklyChart.kt`.

**The stats bar scrolls with the page now.** It used to be pinned at the
top, reproducing `activity_history.xml`'s split between a fixed panel and
a `NestedScrollView` underneath — a deliberate choice, preserved through
the first Compose migration. Asked to change: on a page opened rarely and
read top to bottom, a pinned panel earns nothing a single scrolling
region doesn't already give, and one region is simpler to reason about
than two with different behaviour. The session rows stay plain
composables inside the scrolling `Column` either way (`sessions.forEach`,
not a nested `LazyColumn` — that was never about what's pinned).

**A `VerticalDivider` between each stat column.** The mockup's
`divide-x`; ours had none. Same 8%-opacity `onSurface` as every other
divider on this page, and only as tall as the row's own content
(`Row(Modifier.height(IntrinsicSize.Min))`), not stretched to the card's
full padding.

**The streak line is the chart's title, and now looks like one.** It sat
above the bars at 14sp with no icon, doing the job of a heading for
everything below it — chart, summary, goal — without the weight of one.
`SprigMark` (16dp, the same leaf already used for "Pause experience" in
Settings, not a Material icon pulled in for one occurrence) plus 17sp
closes that gap.

**Empty days draw a short grey pill instead of nothing.** `WeeklyChart`
used to skip the bar entirely when a day had zero minutes (`barH`
computed as literal `0f`) — a day with no session vanished from the
chart rather than reading as "none". Now every empty day draws a fixed
3dp pill, `onSurface` at 14% (the same muted tone the goal's own
`LinearProgressIndicator` track already uses in this file), rounded to a
full pill rather than the taller bars' `6.dp` corner radius. "Today"'s
label was already bold and tinted `primary` (`valuePaint`,
`isFakeBoldText`) before this pass — checked directly against the
screenshot rather than assumed, since the code read as already doing it.

**No divider between the chart and the goal.** Summary text
("N sessions this week · Xm") and the goal progress bar are one
continuing thought — "this week" becoming "toward this week's goal" —
not two sections the way distinct cards are. A `HorizontalDivider` sat
between them, cutting that thought in half; the mockup keeps both in one
card with nothing between. Removed, and `WeekOverviewCard`'s own doc
comment (which had described the card as using dividers "same as
Settings' sections") corrected along with it — it doesn't, any more.

**The closing phrase gained the leaf it was missing.** `SprigMark`
(18dp) centred above the quote, matching the mockup's icon there and the
same motif the streak line now also carries — this page uses one leaf
mark for "something reflective, not a metric" throughout, rather than
introducing a second glyph for the same idea.

**The export icon changed from share to download, and the file changed
name with it.** `ic_history_share.xml` was deliberately the Material
"share" glyph, not "download" — its own doc comment explained why: the
action never writes a file anywhere the user could find it again, it
opens an `ACTION_SEND` chooser with the CSV attached
(`HistoryActivity.exportHistory()`), so a download icon would have
promised a file in Downloads that doesn't exist. That reasoning was
sound and is still true of the code — but reported directly against how
it reads in practice: tapping it does hand you a CSV, obtained through a
system chooser rather than written to disk, and that is "I got the
file" to whoever taps it, not "I shared something with someone".
Behaviour is unchanged; only the icon is. Renamed to
`ic_history_download.xml` (the standard Material `file_download` glyph
path, same licensing basis as `EyeGlyph`'s reused paths elsewhere in
this app) rather than leaving a file called "share" containing a
download icon — `ic_history_delete.xml`'s own comment, which pointed to
the old file for its tint reasoning, updated to match.

Verified on-device, full-resolution screenshots cropped to each region
rather than judged from a shrunk full-page capture — a first crop landed
on the wrong part of the screen entirely (the top bar instead of the
chart) before bounds read off the accessibility tree pinned down the
right coordinates.

### …and then the bar colour turned out not to be

Asked directly the next day: "il colore degli istogramma è uguale [al
mockup]?" It wasn't. `WeeklyChart` tinted every bar — today's and every
other day's — as a variation of `primary`: today at full strength, the
rest at 33% alpha. The mockup tints days-with-data bars `secondary`
(`#b5ccb8` in the green palettes, `bg-secondary-fixed-dim` in its own
markup) and reserves `primary` for a single thing: today. A local
variable named `secondaryColor` made this easy to miss reading the code —
it held `onSurface`, not the theme's `secondary` role, left over from
before `CalmOtterTheme.kt` customised `secondary` for exactly this kind
of use ("la mascotte e i controlli").

Fixed by reading the real role and splitting what had been one shared
`Paint` into two: `valuePaint` (`secondary`, bold) for the number above
any data-bearing bar that isn't today, `todayPaint` (`primary`, bold) for
today's bar, its value, and its "today" label — the one thing on this row
`primary` should draw the eye to. The renamed `mutedColor` (`onSurface` @
60%) takes over what that misnamed variable had actually been used for:
the muted day-of-week letters and the empty-day pill's tint. Verified by
cropping a full-resolution screenshot to just the chart (a first crop
landed on the top bar instead — coordinates read off the accessibility
tree, not guessed, the second time) and comparing the two greens directly
rather than trusting the diff to be obvious in a shrunk screenshot.

**Also reported the same day: the chart and the goal read as stuck
together.** Removing the divider between them (see above) took its
padding with it — 4dp above the summary line, an 8dp-padded divider, 4dp
below it, collapsed to just the summary's own 4dp once the divider was
gone. The summary keeps 4dp above (it stays close to the chart it
describes) and gains 16dp below, so the separation from the goal is
whitespace on purpose now rather than a line that happened to also carry
spacing.


## Session dates were stuck in whatever locale the process started in

Found during a full-project review (`TODO.md` "1.3"), not a user report.
`historyDateFormat` was a top-level `val` — `SimpleDateFormat("EEEE d MMM ·
HH:mm", Locale.getDefault())`, one instance shared by every row. A
top-level `val` in Kotlin runs inside a static initializer that executes
once per class-load, effectively once per app process — not once per
`HistoryActivity` instance, and not once per composition. `Locale
.getDefault()` was read exactly once, the first time this file's class was
touched, and never again for the life of the process. A device language
change (Android recreates activities for a locale change, it does not kill
the process) left every session date rendering in whatever locale the
process had first loaded with, silently out of step with the rest of the
screen — which reads `values`/`values-en` fresh on every recomposition and
therefore *did* follow the change correctly.

First fix attempt read `Locale.getDefault()` inside the composable instead
(with `remember(locale) { SimpleDateFormat(...) }` so the formatter is
only rebuilt when the locale actually changes) — lint's own
`NonObservableLocale` check rejected it: `Locale.getDefault()` is a plain
static getter, not Compose state, so even reading it from inside a
composable body doesn't make recomposition pick up on a subsequent change.
Its message pointed at the actual fix: `LocalLocale.current.platformLocale`
is a `CompositionLocal`, i.e. real observable Compose state, and
recomposition *does* re-run when it changes. `rememberHistoryDateFormat()`
in `HistoryScreen.kt` now reads that instead, still wrapped in
`remember(locale)` for the same reason as before — cheap to recompute, no
reason to allocate a new `SimpleDateFormat` on every unrelated
recomposition of the row.

`WeeklyChart.kt`'s own weekday labels (`weekdayInitials =
stringArrayResource(...)`) were checked as part of the same review and are
unaffected — `stringResource`/`stringArrayResource` already re-read on
every composition, no static capture there.

Verified: `assembleDebug`/`lintStableDebug`/`lintBetaDebug`/
`testStableDebugUnitTest`/`testBetaDebugUnitTest` all green (lint
specifically, since this was originally a lint-caught issue both times —
`ConstantLocale` on the original code and `NonObservableLocale` on the
first fix attempt). Installed on the emulator and opened History with a
seeded session: date row renders correctly (`"Tuesday 22 Sep · 11:02"`),
no crash in `adb logcat` for the app process. A live locale-switch
end-to-end (change system language mid-session, confirm the row
re-renders without restarting the app) was not attempted — out of scope
for a single-device emulator pass — but the mechanism (`CompositionLocal`
recomposition) is what Compose apps are supposed to rely on for exactly
this, and is no longer bypassed the way `Locale.getDefault()` was.


## Room migrations had no verification at all until now

Found during the same review as the locale bug above (`TODO.md` "1.4").
`CalmOtterDatabase` had `exportSchema = false` since it was written, and
`MIGRATION_1_2`/`MIGRATION_2_3` (hand-written `ALTER TABLE` statements)
had zero test coverage. History is the only irreplaceable local data this
app holds — no backend, no cloud copy — so a wrong migration is a launch
crash for every existing user on the next update, discovered only by
someone hitting it on a real device with real data already in the table.

**`exportSchema = true`, going forward.** KSP now writes one JSON snapshot
per database version to `app/schemas/` (`room.schemaLocation` set in
`app/build.gradle.kts`), committed. This is exactly the same self-checking
mechanism this project already leans on elsewhere — the two-palette sync
rule, i18n string parity — a machine-checkable record instead of "we'll
remember." It only starts protecting from version 3 onward: versions 1 and
2 were never exported while the flag was `false`, and there is no way to
retroactively reconstruct a historical JSON snapshot that KSP would accept
as authoritative. The next migration (3→4, whenever it comes) is the first
one this will actually catch a mismatch on.

**The migrations themselves are now tested despite that gap.** The
textbook approach — Room's `MigrationTestHelper`, which builds a database
at an old version straight from its exported schema JSON — isn't available
for 1→2 or 2→3 for the same reason: no `1.json`/`2.json` ever existed to
build from, and fabricating one by hand to satisfy the helper would be
asserting a historical fact with no way to verify it's actually right.

Instead, `CalmOtterDatabaseMigrationTest` hand-writes the v1 `CREATE TABLE`
statement directly against a real (Robolectric-backed, native SQLite)
`.db` file — its exact shape isn't a guess, it's read straight off
`MIGRATION_1_2`/`MIGRATION_2_3`'s own `ALTER TABLE ... ADD COLUMN`
statements, which enumerate precisely the two columns added since v1,
cross-checked against `SessionRecord.kt`'s column types. It seeds a row,
then opens the file through the exact same `Room.databaseBuilder(...)
.addMigrations(...)` call `CalmOtterDatabase.getInstance()` uses in
production — not a reimplementation of it. Room validates the resulting
schema against what it compiled from the current `@Entity` at every open,
regardless of whether `exportSchema` JSON exists for the versions in
between; a wrong migration fails this test the same way it would fail on
a real device, by throwing when the database opens. This makes it a real
behavioral test of the migration path, not a smoke test of "the function
runs without throwing."

`MIGRATION_1_2`/`MIGRATION_2_3` changed from `private val` to
`@VisibleForTesting internal val` so the test can pass them to its own
`Room.databaseBuilder()` call — the same visibility pattern already used
for `resetInstanceForTests()` in this file and elsewhere in the codebase.

Two tests: one confirms a v1 row survives the trip to v3 with the exact
values it started with, plus the documented defaults
(`isGroupSession = false`, `companions = ""`) for the two backfilled
columns; the other confirms the migrated database still accepts new writes
afterward (insert a fresh group-session row, read it back) — catching the
narrower but real failure mode of a migration that produces a schema Room
can *open* but not *write to* correctly (a missing `NOT NULL DEFAULT`
would show up here, for instance).

Verified: `assembleDebug`/`lintStableDebug`/`lintBetaDebug`/
`testStableDebugUnitTest`/`testBetaDebugUnitTest` all green, both new
tests run and pass, `app/schemas/com.calmotter.app.CalmOtterDatabase/3.json`
present after the build. Installed on the emulator and reopened History on
top of the app's existing (already-v3) local database — opens and renders
correctly, no exception in `adb logcat` for the app's process.


## `WeeklyChart` was invisible to TalkBack — given the summary line's own words, not a new one

Found during a full-project review (`TODO.md` "4.2"), not a report:
`WeeklyChart` draws entirely with `Canvas` (bars, day labels, values) — to
a screen reader that whole region was blank, and the per-day breakdown was
data with no way to reach it at all.

Didn't invent new copy for this. `WeekOverviewCard`'s caller already
computes `summaryText` (`weekly_summary_none`/`_one`/`_many` — "2 sessions
this week · 0m", etc.) and renders it as a plain `Text` right below the
chart, which is already readable by TalkBack on its own. `WeeklyChart`
gained an optional `accessibilityLabel: String?` param, applied via
`Modifier.semantics { contentDescription = it }` on the `Canvas`, and the
one call site passes the same `summaryText` it already had in scope — no
second phrase to keep in sync with the first, just making the chart's
region carry the summary that already exists a few dp below it instead of
staying silent.

Doesn't (and can't, from a single string) surface the per-day breakdown —
"which day had 40 minutes" stays visual-only. Flagged, not solved: a fuller
fix would need a longer, per-day description, left for if this turns out
to matter to an actual TalkBack user rather than guessed at.

Verified via `uiautomator dump`: after relaunching (same "stale process"
lesson learned during the otter fix above), the chart region's
`content-desc` now reads the exact same text as the `Text` beneath it
("2 sessions this week · 0m"), confirmed against the real app database's
seeded history from earlier in this session.


## Three plural bugs: weekly summary, streak, and goal progress

Found during a full-project review (`TODO.md` "5.1"), not a report — the
visible symptom (`"1 giorni"`, `"1 sessioni"`) is the kind of thing that's
easy to never notice once a streak passes 1, and easy for a first-time user
to notice immediately.

- **`weekly_summary_one`/`weekly_summary_many`** (two separate strings,
  hand-branched in code for the 0/1/many cases) merged into one
  `<plurals name="weekly_summary_sessions">`. The `one` variant skips
  `%1$d` on purpose — it's always literally "1", nothing to print — and
  keeps `%2$s` (the formatted time) at the same positional index as the
  `other` variant, so both call sites (`HistoryScreen.kt`,
  `MainScreen.kt`'s `weeklySummaryText`) can pass the same two args
  (`weekSessions, formatMinutes(...)`) regardless of which variant gets
  selected. `weekly_summary_none` (the 0 case) stays a separate plain
  string — Android `<plurals>` `quantity="zero"` is only ever selected by
  locales whose CLDR plural rules define a zero category (Arabic does;
  English/Italian don't, and would silently fall through to `other`), so
  it can't carry this case reliably even if written.
- **`streak_days`** → `<plurals>`, `one`/`other`. Interesting asymmetry:
  Italian genuinely needs both forms ("1 giorno" vs "N giorni"), but
  English's "%1$d day streak" is grammatically fine unchanged at any count
  — "day" here is attributive ("5-day streak"), not the plural head noun.
  Written with identical `one`/`other` text on the English side anyway,
  both because `getQuantityString`/`pluralStringResource` need the
  resource to exist for whichever quantity Java's plural rules select, and
  for structural symmetry with the Italian resource.
- **`weekly_goal_progress_sessions`/`_minutes`** → `<plurals>` each,
  quantity selected on `goal.target` (`%2$d`), not `current` (`%1$d`) —
  "1 of 3 sessions" is still plural even though the first number is 1;
  it's the second number "sessions" grammatically agrees with. Verified
  this distinction specifically, since it's the one call site in this
  batch where the "obvious" choice (quantity on the first `%d` you see)
  would have been wrong.

Verified: lint's `PluralsCandidate` gone for all of these (both locales),
`assembleDebug`/`lintStableDebug`/`lintBetaDebug`/
`testStableDebugUnitTest`/`testBetaDebugUnitTest` all green. Checked live
on the emulator, seeding history directly via SQLite (same
pull-edit-checkpoint-push technique used earlier in this project's
history) to force each boundary: one session this week reads
`"1 session this week · 30m"` (not "1 sessions"); a streak of 1 reads
`"1 day streak"`; a weekly goal of 3 sessions with 1 completed reads
`"1 of 3 sessions this week"` — all three correct, no crash in `adb
logcat`.


## `allowMainThreadQueries()`'s unstated bound, written down

TODO.md "3.3": the reasoning for `allowMainThreadQueries()` in
`CalmOtterDatabase.kt` (tiny dataset, `SessionManager.endSession()` writes
synchronously from a `BroadcastReceiver` with no coroutine scope) is sound
today, but nothing said *how* tiny "tiny" has to stay for it to remain
true — `getAll()` has no pagination and returns the whole table.

Bound, made explicit rather than left implicit: this stops being sound
comfortably before the row count itself becomes the bottleneck. A pause
tracked twice a day, every day, for ten straight years is ~7,300 rows —
still a trivial, sub-millisecond `SELECT * ... ORDER BY startTimeMs DESC`
for SQLite on any hardware this app runs on. The thing to watch for isn't
"how many rows," it's whether `getAll()`/`SessionHistoryManager.getAll()`
ever starts being called *more than once per screen open* — from inside a
loop, a recomposition that re-triggers the query, or a future feature that
polls history repeatedly — since that changes the cost model from "read
the whole (small) table once" to "read the whole table N times," and N is
the number that actually determines whether this remains invisible.

No code change: this section exists so the bound is written down instead
of assumed, per the TODO item's own request. If `HistoryScreen`'s single
`weeklyChartData(sessions)` computation (already `sessions: List<SessionRecord>`,
read once per screen open) ever needs to become paginated or windowed,
that's the trigger — not a row-count milestone.

## Two tabs: Overview and Sessions

Reported: "la pagina history è un po' lunga" — stats, week, goal, the
Together card, every month of sessions and the closing phrase stacked in
one column, two different things ("how am I doing" and "the log") on one
page. Split with an M3 `PrimaryTabRow` over a `HorizontalPager` (tap or
swipe), in the same Activity:

- **Overview**: totals (`StatsBar`), the weekly goal in a card of its own
  (`WeeklyGoalCard`, Settings-row shape: icon, "Weekly goal", the progress
  or "no goal" under it, an arrow, the whole card opens the dialog; the
  progress bar under it when there is a goal — it used to sit at the bottom
  of the chart card with a tonal button, reported as "bruttino"), the week
  card (streak, chart, summary), the closing phrase — all pauses.
- **Sessions**: the list by month (specs/history-by-month/), "Show earlier"
  — all pauses.
- **Together** (only if there's at least one group pause): totals of the
  group pauses, the Together card (who, this month / all time), and the
  group pauses by month. It replaced an "All / Together" filter that sat
  under the tabs, applied to both, and read as a second row of tabs.
- Tab colors are set explicitly (transparent container, `primary` /
  `onSurface` 60%, a divider at `onSurface` 8%): the defaults use
  `outlineVariant`, a role the palettes don't customize.
- Opening tab: `HistoryActivity.EXTRA_TAB` if the caller asks (Home's
  "Paused until…/Pause ended at…" summary → Sessions, the Sunday note →
  Overview), else the last tab viewed, kept in plain prefs
  (`calm_otter_history_ui`) as a convenience only.
- The closing phrase became the **phrase of the day** (index = days since
  epoch mod count) instead of random per opening: with the shorter
  Overview it is on screen, and random text made the screenshot test
  flaky.

Two separate Activities were considered and dropped: a second entry point
from Home, and the filter chosen twice.

An initial tab that isn't shown (Together with no group pauses) falls back
to Overview.


## The chart's numbers (2026-12-29)

From a design review. A 90-minute day was labelled "1h", so two bars of
different height could carry the same number: values now use
`formatHistoryMinutes` ("1h 30m"), on two lines when wider than the column.
They were drawn in `secondary`, about 2:1 on the card in the light Sage and
Still Water palettes: they are `muted` now, today's stays `primary`; only the
bars keep `secondary`. Labels go through `rememberTextMeasurer` in sp, with
the app font, instead of a native `Paint` in dp, and the chart gets taller
with large system text. Clock times come from `clockTime()` (`ClockTime.kt`).
