# A Breath Before — Design

> **Status: Proposed** (2026-12-09).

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
`BreathBeforeSettingsActivity` / `BreathBeforeSettingsScreen`, laid out
like `UsagePauseScreen`:

- the switch at the top;
- an `EditorCard` with "Apps" (opens the picker, subtitle "Instagram,
  TikTok +1") and "Before it asks again" (`OptionStepper` over 5/10/30);
- the explanation;
- the Accessibility warning when the service is off.

It saves on change with no CTA, as the usage-pause page does.

The picker reuses `AllowedAppsActivity`'s list in a "pick" mode. It
returns the set instead of writing a profile, and filters out the
excluded apps (requirements 1.2).

There is a new row in Settings → Automatic, under "After long use",
with an `ic_breath` icon (the ring, single stroke).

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

## Decisioni aperte

1. **One breath (10 s) or a shorter wait?** one sec defaults to a few
   seconds. The proposal is one full breath, because it matches the
   existing ring and the name. It may feel long at the 6th opening of
   the day. The fallback is a "short breath" setting (inhale only, 4 s).
2. **Password protection.** Unprotected here on purpose. A "protected"
   option would mean the list can only shrink with the password, as with
   scheduled pauses. Add it only if someone asks.
3. **"Pause for 10 minutes" in History** could carry its origin
   (`pause-origin`, "you chose it instead of Instagram"). It is left out,
   because it names an app in the history, against Privacy 2.
4. **Counting the apps.** "N times today" is the only place where Calm
   Otter looks at which apps the person uses (usage-pause chose not to).
   It covers only the apps the person picked, only today, and stays on
   the phone. If this still feels like too much, the line can be dropped
   and nothing would be counted.
