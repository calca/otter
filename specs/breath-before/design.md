# A Breath Before — Design

> **Status: Implemented** (2026-12-09, rc-1.5). The sections below are the
> proposal as written before the code; "As built" at the end says where the
> code differs.

## Where it hooks in

`AppBlockerAccessibilityService.onAccessibilityEvent` already does all the
detection this feature needs. It already sees every
`TYPE_WINDOW_STATE_CHANGED` and keeps `lastFullScreenPackage`, ignoring
keyboards, System UI and popups (`isFullScreen`). It also already passes
"a new full-screen app is in front" to `UsageWatcher.onForegroundApp`.
It returns early when no pause is active, which is exactly where this
feature runs:

```kotlin
if (!sessionActive) {
    breathBefore?.onForegroundApp(packageName, changed)  // nuovo
    return
}
```

`changed` is the same flag that already drives `refreshBubble()`. It is
true only when the full-screen app is a different one, which gives User
Story 3.2 ("coming back is not opening") for free: screen off and on, the
shade, a popup, and the keyboard don't change it.

No new permission is needed. `canRetrieveWindowContent` stays `false`,
because the package name of the app in front is all that's read.

## `BreathBeforeGate`: pure, then wired

```kotlin
/** Decide se mostrare il respiro. Puro: riceve l'istante e lo stato. */
internal class BreathBeforeGate(private val clock: () -> Long) {
    fun shouldShow(pkg: String, rule: BreathBeforeRule, state: BreathBeforeState): Boolean
    fun onShown(pkg: String, state: BreathBeforeState): BreathBeforeState   // count++
    fun onOpen(pkg: String, rule: BreathBeforeRule, state: BreathBeforeState): BreathBeforeState // graceUntil
}

data class BreathBeforeRule(val enabled: Boolean, val packages: Set<String>, val graceMinutes: Int)
data class BreathBeforeState(val day: Long, val counts: Map<String, Int>, val graceUntil: Map<String, Long>)
```

- `shouldShow` is true when the rule is on, `pkg` is in `packages`, and
  `now >= graceUntil[pkg]`. A `day` that differs from today's epoch day
  reads as empty state (User Story 3.5).
- Only packages in `rule.packages` ever enter the maps. Removing an app
  from the list drops its entries on the next save.
- Unit tests on the gate alone cover these cases:
  - a grace time that is still running, and one that has expired;
  - midnight;
  - an app that isn't chosen;
  - two chosen apps in a row.

`BreathBeforeManager` (in `AppGraph`, like `UsagePauseManager`) stores the
rule and state in plain `SharedPreferences`. The rule is one line. The
state is the day plus two small maps, encoded as `pkg=count` and
`pkg=millis`.

## The screen: `BreathBeforeActivity`

It is launched exactly as `showBlockScreen()` launches `BlockOverlayActivity`.
The bridge overlay goes up first, so the feed doesn't show while the
Activity starts. Samsung delays background activity starts: this is
the issue #1 lesson. The Activity is passed `EXTRA_PACKAGE` and
`EXTRA_COUNT`.

The layout uses a `CalmBackground`, the otter, and `BreathingRing`
driven by `rememberBreathClock()` and `breathFullness()`. One cycle is
`INHALE_MILLIS + EXHALE_MILLIS` = 10 s. Below them sit "Breathe in" /
"Breathe out" (from `isInhaling`) and the count line.
After 10 s, the actions fade in:

- **CTA at the bottom, outside any scroll, full width in `PageMargin`:**
  "Let it go". It starts `ACTION_MAIN` + `CATEGORY_HOME` (as the blocklist
  back does in `BlockOverlayActivity`), then `finish()`.
- **Two `TextButton`s above it:**
  - "Open %1$s": it calls `manager.onOpen(pkg)` and then `finish()`. The
    app was never closed, it was only covered, so it is right there.
  - "Pause for 10 minutes": it starts the session the same way
    `PauseWidgetTapAction` does with 10 minutes, reusing its permission
    checks, then `finish()`. The pause's own block then covers the app,
    through `onSessionStarted()` → `checkCurrentApp()`.

The rest of the Activity's behaviour:

- **Back:** behaves like "Let it go".
- **Before the 10 s are up:** back still works. It is never a trap.
- **Window:** `excludeFromRecents` and `noHistory`. Its own
  `taskAffinity` keeps it out of Calm Otter's task, so it doesn't drag
  the app's main screen in front.
- **Pause starting while it is open:** `onSessionStarted()` closes it
  with a local broadcast, or with a `finish()` through a static weak
  reference, as `notifyBlockScreenVisible` does with the bridge.
- **Accessibility:** the ring is decorative (`clearAndSetSemantics`).
  The count line and the in/out text are read. The buttons appear with
  `liveRegion = Polite`, so TalkBack announces them. They are added to
  `AccessibilityAuditTest`.
- **Animations disabled** (`animationsDisabled()`): the ring stays still
  and shows a "Take a breath" line. The same 10 s still apply.

The text for the app name comes from
`packageManager.getApplicationLabel`. It is read at show time and never
saved.

### Ordinal in the count line

"Instagram, the 4th time today" needs ordinals in three languages. For
simplicity it is a plural on the count, not an ordinal:

| key | IT | EN |
|---|---|---|
| `breath_before_count` (plurals) | one: "%1$s, la prima volta oggi" · other: "%1$s, %2$d volte oggi" | one: "%1$s, the first time today" · other: "%1$s, %2$d times today" |
| `breath_before_title` | Un respiro prima | A breath before |
| `breath_before_in` / `_out` | Inspira / Espira | Breathe in / Breathe out |
| `breath_before_still` | Fai un respiro | Take a breath |
| `breath_before_let_go` | Lascia stare | Let it go |
| `breath_before_open` | Apri %1$s | Open %1$s |
| `breath_before_pause` | Pausa di 10 minuti | Pause for 10 minutes |
| `breath_before_grace` | Prima di chiedere di nuovo | Before it asks again |
| `breath_before_none` | Nessuna app scelta | No app chosen |
| `breath_before_explain` | Quando apri una di queste app, la lontra ti chiede un respiro. Poi decidi tu. | When you open one of these apps, the otter asks for one breath. Then it's up to you. |

The zh strings follow the usual i18n flow.

## Settings page

`BreathBeforeActivity` is the screen. The settings page is
`BreathBeforeSettingsActivity` / `BreathBeforeSettingsScreen`. Since
2026-12-10 (rc-1.6, reported as "too complex") it is rows with the value on
the right, like the main Settings:

- the explanation, and the Accessibility warning when the service is off;
- the switch. Off, the page stops here;
- on, an `EditorCard` with "Apps" (opens the picker, value "Instagram,
  TikTok +1"), "Free each day" (value "Right away" / "3 opens" / "15 min")
  and "Asks again after" (value "10 min");
- the rules line.

"Free each day" and "Asks again after" open a `ChoiceDialog`: a short
explanation and small `CalmPill`s, one group per row (Right away; 1/3/5
opens; 5/15/30 min), as in the slow-exit dialog. A pick saves and closes.

It saves on change with no CTA, as the usage-pause page does.

The picker reuses `AllowedAppsActivity`'s list in a "pick" mode. It
returns the set instead of writing a profile, and filters out the
excluded apps (requirements 1.2).

There is a new row in Settings → Automatic, under "After long use",
with an `ic_breath` icon (the ring, single stroke).

### Free allowance (added 2026-12-09)

Chosen with the "Free each day" row and its dialog (see "Settings page";
the first version had pills and a stepper on the page itself).

- `BreathBeforeRule` gains `allowance: BreathAllowance` (`NONE`, `OPENS`,
  `MINUTES`), `freeOpens` and `freeMinutes`; `BreathBeforeState` gains
  `opens` and `usedMillis`, per app, same `day` reset and `keepOnly`.
- `BreathBeforeGate.onOpened` counts an opening (only under `OPENS`),
  `onUsed` adds time (only under `MINUTES`), and `shouldShow` returns
  false while the app is within its allowance. The service calls
  `BreathBeforeManager.onAppOpened(pkg)`, which counts and decides in one
  step and returns the breath count or `null`.
- **Minutes** come from the window events the service already gets, not
  from `UsageStatsManager` (no new permission). `BreathUsageClock` holds the
  stretch in progress in memory; the service moves it on every full-screen
  window change (Calm Otter's own windows stop it, so the breath screen
  doesn't count) and on `SCREEN_OFF` / `USER_PRESENT` / `SCREEN_ON`
  unlocked, through its own runtime receiver. A closed stretch is added
  with `addUsage`. A process death loses at most the stretch in progress.
- The check is at opening only, so no timer runs while the app is open.

### History (added 2026-12-14)

- `BreathRecord` (`id`, `timeMs`, `outcome`: `BreathOutcome.LET_GO /
  OPENED / PAUSED`) in a new table `breaths`, database version 6
  (`MIGRATION_5_6` creates it empty). `SessionHistoryManager.addBreath()`
  and `breaths()`; `clear()` empties both tables.
- `BreathBeforeActivity` records once per breath: "Open", "Pause", "Let it
  go"/back, or, in `onDestroy` without a choice and not while recreating,
  `LET_GO`.
- `historyMonths()` takes the breaths too (`MonthGroup.breaths`); the
  Sessions tab interleaves `SessionRow` and `BreathRow` (the breath ring in
  the chip, the outcome line, no duration) by time. Overview, Together,
  streaks, goals, the week card and the CSV export read sessions only.
- The count line now reads `opens` (counted under every rule); the old
  per-app "breaths shown" map is gone (its prefs key is removed on save).

## Interplay

- **Usage pause:** independent. The breath screen is Calm Otter's own
  window, and time on it counts as use. That is fine, because it is
  10 seconds.
- **Floating bubble:** the bubble hides over Calm Otter's own windows
  already (`ownAppInForeground`). Calm Otter's own package is what
  shows in front during the breath, so the bubble hides there too.
- **Scheduled pause heads-up:** independent.
- **Process restart:** `lastFullScreenPackage` is in memory. After a
  restart, the first event sets it with `changed = true`, so a chosen app
  already in front shows the breath once. This is acceptable, and rare.

## Decisions (2026-12-09)

1. **One full breath, 10 s**, fixed. No "short breath" setting.
2. **No password**, ever: it is a nudge, not a pact.
3. **History says it, without the app**: the pause carries
   `PauseOrigin.BREATH` ("Instead of an app"), shown in the block screen's
   status label and in the History row. The app is never named.
4. **The count stays**: "Instagram, 4 times today", for the chosen apps
   only, today only, on the phone.

## As built: notes

- **Files.**
  - `BreathBefore.kt` holds the pure parts: the rule, the state,
    `BreathBeforeGate` (an `object` that takes `now` and `today`
    instead of a clock), `breathBeforeExcluded()` and
    `BreathBeforeManager` (in `AppGraph`).
  - The breath screen is `BreathBeforeActivity` /
    `ui/screens/BreathBeforeScreen.kt`.
  - The settings page is `BreathBeforeSettingsActivity` /
    `BreathBeforeSettingsScreen`, with its row in Settings → Automatic
    (`ic_breath`).
  - The app list is `BreathBeforeAppsActivity`. It reuses
    `AllowedAppsScreen` with a `countText`, and the loader is factored
    out as `loadLauncherApps()`.
- **"A different app", not `changed`.** The service keeps
  `lastExternalPackage`, the last full-screen app that isn't Calm Otter,
  in memory only. `changed` alone would have shown the breath again right
  after "Open": app → breath screen (Calm Otter) → the same app is two
  changes. Ignoring Calm Otter's own windows makes that a non-event. It
  also means that unlocking a pause straight back into the same app shows
  no breath.
- **The window.** `singleInstance`, `excludeFromRecents` and `noHistory`
  (Home or a switch to another app closes it), like
  `BlockOverlayActivity`. The bridge overlay takes a `breath` flag and
  shows the breathing ring, at its exhaled size, instead of the progress
  ring. `onSessionStarted()` closes an open breath screen through a weak
  reference.
- **"Let it go" from the first second.** After the first test on a
  Samsung S25 ("the CTAs aren't visible"), the bottom CTA is always there.
  "Open" and "Pause for 10 minutes" fade in above it when the breath ends,
  growing upward, so the CTA never moves. While the breath runs, a line
  as tall as the two buttons stands in their place: "After the breath you
  can open Instagram, if you want." (`breath_before_after`). "Open" and
  "Pause" are full-width `OutlinedButton`s above the filled CTA: as text
  buttons they didn't read as full width.
- **After the breath**, the ring stays still at half and the line reads
  "Breathe slowly", the existing `breathing_slowly`. The choices fade in
  over 600 ms, in a polite live region.
- **History.** The Room database is now at version 5, with an `origin TEXT NOT
  NULL DEFAULT ''` column (`MIGRATION_4_5`). Every pause now records its
  `PauseOrigin` name, and older rows stay empty. Only `BREATH` is shown, as
  "Instead of an app" under the outcome line. The CSV export is unchanged.
- **Verified on the API 37 emulator (Pixel_10_Pro).** With Chrome and Clock
  chosen:
  - Opening Chrome was covered at once by the bridge, then by the breath
    screen ("Chrome, the first time today"), with the choices after 10 s.
  - Home and Chrome again: "2 times today".
  - "Open Chrome" left Chrome in front. Home and Chrome again within the
    10 minutes opened Chrome with no breath.
  - Clock → "Pause for 10 minutes" started the pause, labelled "Instead of
    an app" with the welcome line. After unlocking with the password,
    History showed the row "Ended early — planned 10 minutes · Instead of
    an app".
  - Clock again → "Let it go" went to the launcher.
- **Docs.** `docs/privacy-policy.md` (both languages),
  `docs/store/declarations.md` and the in-app Accessibility disclosure now
  mention the feature. The Play Accessibility declaration needs the new
  text pasted in at the next release (`docs/store/README.md`, step 4).
