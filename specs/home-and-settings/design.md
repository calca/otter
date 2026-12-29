# Home & Settings Split — Design

## Key files

| File | Role |
|---|---|
| `MainActivity.kt` / `ui/screens/MainScreen.kt` | Home: session state, streak, tap-to-explain permission dialog, navigation to History and Settings |
| `SettingsActivity.kt` / `ui/screens/SettingsScreen.kt` / `SettingsCards.kt` | Permission/Home-app status card, theme picker, change-password launch, password-gated allowed-apps launch, phrases toggle |
| `PermissionChecks.kt` | Two top-level functions (`isAccessibilityServiceEnabled`, `isDndAccessGranted`) shared by `MainActivity` and `SettingsActivity` — previously identical private copies in each, plus a third copy in `OnboardingActivity` that was deleted outright (not switched to the shared function) when the permissions step left the onboarding wizard, see `onboarding-and-password/requirements.md`'s "3-step wizard" |
| `ui/screens/CalmBackground.kt` | `Modifier.calmBackground()`, a `primary`-tinted vertical-gradient background applied to Home's and Onboarding's root `Column`s only — see "Tinted background" below |

## What moved where, and why

Everything that was a preference, an occasional admin action, or a status
check that doesn't need to interrupt starting a pause (theme, password,
allowed-apps, phrases, and — since the "Permissions off Home" pass below —
accessibility/DND/Home-app status) **moved to Settings**. History is the
one item that could have gone either way and was deliberately kept on Home
(see requirements.md User Story 3) — it's frequent/rewarding to check, not
"configuration". Home itself keeps only what's needed to start a pause;
even the two permissions that *do* gate `startSession()` are no longer a
persistent Home fixture — see "Permissions off Home" for why tapping the
otter, not a banner, is what surfaces them now.

`SettingsActivity` follows the same shape as `HistoryActivity`/
`ChangePasswordActivity`/`AllowedAppsActivity`: `WITH_ACTION_BAR` theme
variant, `onSupportNavigateUp()` finishes. Unlike those, and unlike its own
earlier version, it now **does** carry a `resumeSignal` (incremented in
`onResume()`, same pattern `MainActivity` uses) — once the permissions/
Home-app status card moved here, this screen gained exactly the kind of
OS-level state that can change while backgrounded (user taps a status row,
goes to system settings, comes back) that used to be the reason it
*didn't* need one. (`OnboardingActivity` used to carry the same pattern
too, for its own now-removed permissions step — see
`onboarding-and-password/design.md`, which no longer has one either.)
`promptPasswordThenOpenAllowedApps()` and `pickTheme()` were moved here
verbatim from `MainActivity` in an earlier pass — same logic, same
`PasswordManager`/`ThemeManager` calls, just relocated with their
triggering button; `isDefaultHome()`/`promptSetAsHome()` (from
`app-blocking-and-home-lock/design.md`) moved here the same way in this
pass. `promptPasswordThenOpenAllowedApps()` itself was later deleted
outright, not just moved again — see "Non-Compose dialogs" in
`session-history-and-stats/design.md` for why, and
`ui/screens/PasswordVerifyDialog.kt` for what replaced it.

## Streak on Home

`MainScreen` now takes a `SessionHistoryManager` and recomputes
`SessionStreak.currentStreakDays(sessionHistoryManager.getAll())` inside
`refreshDerivedState()`, alongside the existing accessibility/DND/home/
session checks — same `resumeSignal`-driven refresh pattern already used
for everything else on this screen (see CLAUDE.md). Reuses
`R.string.streak_days` (`"🔥 %1$d giorni di fila"`), the exact string
`HistoryScreen` already uses for the same number — see
`session-history-and-stats/design.md`.

## `MainScreen`'s reduced parameter surface

Removed entirely from `MainScreen`'s signature: `phraseManager`,
`currentTheme`, `onPickTheme`, `onManageApps`, `onChangePassword` — none of
that state or those callbacks belong to Home anymore. Added:
`sessionHistoryManager` (for the streak) and `onSettings`. `ThemePicker`/
`ThemeDot` (the AndroidView-wrapped theme-dot selector — see
`multi-theme-system/design.md`) moved to `SettingsScreen.kt` as private
composables at that time, unchanged internally — later replaced outright by
`ThemeListCard`/`ThemeListRow`, see "Full list-card redesign" below.

## Living Pond: `PondOtter` (`HomePond.kt`, moved from `MainScreen.kt` — see "MainScreen.kt split" below)

A second redesign pass replaced the plain duration-picker/Start-button/
streak-text/History-button column with an otter-centric "pond" scene, kept
in the same file as private composables (no new file — everything here is
Home-specific, not a general-purpose mascot mark, except `OtterFloatMark`
itself which lives in `ui/mascot/OtterMarks.kt` alongside the other two
marks since it's reused nowhere outside Home but is thematically a mark).

- **`PondOtter`** — the fixed-size `Box` that is the "pond" itself:
  ripples/ring + otter, always centered. `sessionActive` switches its
  contents (ambient ripples vs. progress ring). It draws *only* the pond:
  the duration chips and the active-session readout are siblings below it,
  passed by `MainScreen` as the `below` content of `OtterAnchoredScreen`.
  It was one `Column` holding both (named `PondScene`) until that container
  took over placing the pond — see "Where the otter goes" below.
- **`AmbientRipples`** — three `Canvas`-drawn circles animated via one
  shared `rememberInfiniteTransition` float `t` (`0f..1f`, linear,
  restarting), each ring reading `(t + phase) % 1f` at a different `phase`
  (`0f`/`0.33f`/`0.66f`) so they appear staggered from a single animation
  driver rather than three independent ones. Purely decorative — shown
  only when `!sessionActive`.
- **`ProgressRing`** — two `drawArc` calls (a full track + a partial sweep
  from `-90°`, i.e. starting at 12 o'clock) over a fixed-size `Canvas`.
  `fraction = 1 - remainingMillis/totalMillis`, recomputed by
  `refreshDerivedState()` on the same `resumeSignal` cadence as everything
  else on this screen — **it does not tick live on a per-second timer**;
  matching the pre-existing `session_active_with_time` status text, which
  never did either. Shown only when `sessionActive`.
- **`OtterFloatMark`** (`ui/mascot/OtterMarks.kt`) sits inside a `Box` with
  `.offset(y = floatOffset.dp)` driven by its own
  `rememberInfiniteTransition` (a slower period while a session is active —
  5200ms vs 3200ms — meant to read as "settled" rather than "waiting").
  That same `Box` carries `.clip(CircleShape).clickable(enabled =
  !sessionActive, onClick = onStart)` — **the otter itself is the
  Start-Pause control**, and it is *always* enabled while idle (never
  `canStart`-gated on permissions — see "Permissions off Home" below for
  what `onStart` does when something's still missing).
- **Tap-to-start confirmation animation** — requested directly ("vorrei
  un'animazione quando tappo su otter per avviare la sessione"): before this,
  tapping the otter called `onStart` (and therefore
  `sessionManager.startSession()`/`onSessionStarted()`, which swaps straight
  to `BlockScreen`) synchronously, an instant cut with no feedback on the tap
  itself. `PondOtter` now holds its own `isStarting` (`mutableStateOf(false)`)
  gate: on tap it (a) disables further taps
  (`clickable(enabled = !sessionActive && !isStarting, ...)`), (b) springs the
  otter up to 1.18× scale (`animateFloatAsState` with
  `Spring.DampingRatioMediumBouncy`/`Spring.StiffnessMedium` — an overshooting
  "pop", not a linear scale), and (c) plays a one-shot `TapConfirmBurst` — an
  expanding-and-fading ring plus a quicker-fading center flash, driven by an
  `Animatable(0f)` animated to `1f` over 380ms (`FastOutSlowInEasing`) — layered
  over the continuous `AmbientRipples`, more pronounced than them since this
  one has to read as "confirmed", not merely ambient. `onStart` (the real
  session-start callback) is only invoked once that 380ms animation
  completes, not on the tap itself — the whole gesture still resolves in
  well under half a second, so responsiveness isn't traded away, but the tap
  now has a visible acknowledgment before the screen swap instead of a bare
  cut.
- **`DurationChipRow`** — a hand-drawn chip row (`Surface(onClick = ...)`
  per `DURATION_LABELS` entry, background colored via
  `primary.copy(alpha = 0.08f/0.22f)` for unselected/selected — a soft tint
  of the active palette, not a saturated fill; label text stays `onSurface`
  for legibility), **not** M3's `FilterChip`. `FilterChip`'s selected/
  unselected colors pull from `secondaryContainer`/`primaryContainer`-family
  roles, which are not customized per palette (see the `surfaceVariant`
  trap note in CLAUDE.md and `mascot-marks/design.md`) — using it here
  would silently reintroduce a fixed, non-palette-aware color, exactly the
  bug this file already documents once. Replaces the old `NumberPicker`/
  `AndroidView` wheel entirely; `selectedDurationIndex` (`1..8`, matching
  `DURATION_LABELS`) lives in `MainScreen`'s own `remember` state instead of
  being read off an `AndroidView` reference at click time.
- **`SessionsChartCard`** — one `Surface(onClick = onHistory)` wrapping a
  header row (streak text or `home_chart_label`, plus the `home_history_cta`
  affordance text, both `onSurface`) and, when `hasHistory` is true, a `Row`
  of 7 `Box`es whose `fillMaxHeight(fraction)` encodes
  `weekSummary.dailyMinutes` plus a second `Row` of 7 `Text` initials below
  it (`weekSummary.weekdayIndices` indexed into the `weekday_initials`
  string-array, today's bolded/darker); bars are `primary.copy(alpha =
  0.18f)`, today's bar `primary.copy(alpha = 0.55f)`. When `hasHistory` is
  false (no session ever recorded) the bars/labels are replaced by one
  `home_chart_empty` line instead — otherwise every bar sits at the
  `0.04f` minimum-height floor and seven identical slivers read as a
  rendering bug, not as "zero sessions" (see requirements.md). The whole
  card is the History entry point (`Modifier.alpha(0.6f)` when
  `sessionActive`, instead of being hidden) — there is no separate History
  button anymore.
- **`WeekSummary`** (private data class) — `dailyMinutes`, `weekdayIndices`,
  `totalSessions`, `totalMinutes` for the rolling last-7-days window,
  computed together in one pass by `weekSummaryOf()` (replaces the earlier
  `last7DayMinutes()`). `weekdayIndices[i]` is `Calendar.DAY_OF_WEEK - 1`
  for that slot (`0`=Sunday), matching `weekday_initials`' index order.
  `weeklySummaryText()` (a small `@Composable` returning `String`) picks
  `weekly_summary_none`/`_one`/`_many` from `totalSessions`, formatted via a
  private `formatMinutes()` — both are a deliberate duplicate of
  `HistoryScreen.kt`'s own `weeklyChartData()`/`formatMinutes()` (same
  rolling-7-day semantics, same string family), not shared code, following
  the same precedent as `SessionStreak.dayStart()` documented above.

Every neutral-looking surface in this scene (ripples, chip backgrounds,
chart bars, the otter's fur) is actually `primary` at low alpha, not
`onSurface` — a soft tint of whichever palette (Sage/Lavender/Terracotta)
is active rather than a flat gray, so switching palette in Settings visibly
changes Home even though nothing here reads as "loud". Text and the
progress-ring track use `onSurface` (legibility, or a neutral track
regardless of palette). `primary` at full intensity appears in exactly two
places: the active-session progress ring's sweep arc, and the otter's nose
(a fixed small accent, mirroring the pebble in `OtterAtRestIllustration` —
see `mascot-marks/design.md`). All of the above still avoid every other M3
color role — only the eight that `CalmOtterTheme.kt` actually customizes
per palette (`background`/`surface`/`onBackground`/`onSurface`/`primary`/
`onPrimary`/`error`/`onError`) are ever used — see the `surfaceVariant`
trap note in CLAUDE.md.

## Where the otter goes: `OtterAnchoredScreen`

`MainScreen` no longer positions the otter at all. It hands
`OtterAnchoredScreen` a `headerHeight` (`HomeHeaderHeight`, 96dp — the
title strip, deliberately fixed so a larger system font cannot push the
otter down), the pond as the `otter` slot, and everything else as `below`;
the container centres the `OtterSlotHeight` slot in the viewport. The block
screen passes the same container a `headerHeight` of zero and its own
`otter` content, which is what makes the two agree by construction rather
than by two hand-kept numbers matching — the full story, including the two
times they stopped matching, is in `app-blocking-and-home-lock/design.md`
("The otter has to be in the same place, or it slides") and in the
container's own doc comment.

### Short windows and large screens (Play "Adaptive ready", from 1.11)

On a short viewport (split screen, a foldable or tablet in landscape, small
phones) the 400dp slot used to take the whole height: the otter sat on the
duration pills and the pinned CTA covered the content scrolling under it.
Now one factor, `otterScale(viewportHeight)`, shrinks slot, otter, ring and
pond together (down to 0.5); it is 1 whenever the header, the slot and
`OtterFitReserveHeight` (340dp) fit. The space above the slot never drops
below `HomeHeaderHeight` on either screen, so Home and block still agree.
Only when even a half-size otter doesn't leave room (`otterFitsAbove`
false: landscape, split screen) does the footer CTA become the last item
of the scrolling column instead of a pinned overlay.

Since 1.12 (2026-12-19) the scale uses `OtterFitReserveHeight`, the real
height under the slot (the pause: status, time left, a two-line phrase,
allowed apps, sound line, plus the pinned CTA), not
`OtterBelowReserveHeight` (295dp), which stays only for centring. In 1.11
a Galaxy S25 at 450 dpi (~775dp usable) got a scale just under 1: the
footer went inline and the pause page scrolled by ~20dp, with "Phone"
under "Unlock". Now such phones get a slightly smaller otter (~0.85), the
CTA stays pinned and nothing scrolls; tall phones are unchanged. The
pause's two 28dp gaps (under the time left and under the phrase) became
22dp so the sound line fits too. The pond background and MainActivity's
persistent otter follow the column's scroll (`scrollState`, hoisted in
MainActivity, one per screen) through `graphicsLayer`, so nothing drifts
off the slot when the page scrolls.

Every page's content is capped at `MaxPageWidth` (600dp) and centred with
`Modifier.pageWidth()` (in `CalmBackground.kt`), placed after
`verticalScroll` so the empty side margins still scroll; backgrounds stay
full width. `LargeScreenScreenshotTest` keeps goldens of the main screens at
673x841 (foldable open), 1280x800 (tablet), 841x400 and 420x420 (half
windows).

This replaced three earlier passes' worth of layout, each of which fixed a
real complaint and left a fragile arrangement behind:

- A `weight(1f)` middle region centred the pond between a fixed title row
  and a bottom-anchored `SessionsChartCard`. It fixed "the home is a bit
  empty" (Home read top-heavy, with the bottom third unused) but tied the
  otter's position to how tall the card below it was.
- Making every screen scroll for large font scales removed `weight` (it
  cannot be used inside a vertical scroll) in favour of
  `Arrangement.SpaceBetween`, which split the leftover space into *two*
  gaps — one of them above the otter.
- With the card since removed, there is no bottom anchor left to balance
  against anyway.

What survives from those passes: the pond `Box` is 260dp (otter 124dp,
active-session ring 176dp), grown from 200dp/96dp/136dp when the middle of
the screen became the otter's rather than a cramped top section's.

## Permissions off Home: `PermissionExplainerDialog` and `PermissionStatusCard`

### Both ways into a pause are gated, not just the otter

The check lived only on the otter tap. "Tempo insieme" had none at all, and
neither does anything downstream of it: `GroupPauseHostActivity` and
`GroupPauseJoinActivity` call `SessionManager.startSession()` without ever
consulting `isAccessibilityServiceEnabled`/`isDndAccessGranted` (the only
permissions the group flow checks are the Bluetooth ones). So in release you
could agree a pause with someone, run the lobby and the countdown, and end up
with a session that blocked nothing and silenced nothing — while *their*
phone was blocked for real.

The button now runs the same `if (BuildConfig.DEBUG || (accessibilityOk &&
dndOk))` as the otter. Two things about where it sits:

- **On the button, not at the moment the session starts.** By then someone
  else has already agreed and is already locked. Stopping here stops while
  it still concerns you alone.
- **One check covers both roles**, because Create and Join now both go
  through this button (the chooser is a page — see
  `specs/group-pause/design.md`).

The `BuildConfig.DEBUG` bypass is kept deliberately, for the reason it
exists on the otter: the flow has to be walkable on a clean install without
granting anything. Which also means a debug build cannot show this gate —
verified by building once with the bypass removed (dialog appears, Home
stays put), then restoring it and confirming the debug build still walks
through.

A fourth pass removed `MainScreen`'s permission-missing text, "Grant
permissions" button, and "Set as Home" button entirely, replacing them
with two separate, more targeted pieces of UI.

- **`PermissionExplainerDialog`** (private composable, `MainScreen.kt`) —
  a plain M3 `AlertDialog` (the first Compose-native dialog in this
  codebase; at the time, every existing dialog elsewhere — `SettingsActivity`'s
  password prompt, `HistoryActivity`'s clear-history/weekly-goal dialogs —
  was a View-based `androidx.appcompat.app.AlertDialog.Builder` invoked
  imperatively from an `Activity`, not a good fit here since this dialog's
  state (`showPermissionDialog`) and content both live in `MainScreen`
  itself; all three of the others were converted to Compose too in later
  passes, on request — see `session-history-and-stats/design.md`'s "From
  non-Compose dialogs to Compose Material3"). It renders one `PermissionReasonRow` per *currently missing*
  permission only (`if (!accessibilityOk) ... if (!dndOk) ...` — a
  permission already granted gets no row, so a second tap after granting
  one shows only what's left, or doesn't open at all if nothing's left).
  Each row's reason string (`permission_reason_accessibility`/`_dnd`)
  mirrors onboarding step 3's wording but is its own string, not extracted
  from `onb3_body` — onboarding's combined multi-paragraph string was left
  untouched to avoid any risk to that separately-tested flow. `AlertDialog`
  was originally left with its default M3 container color
  (`AlertDialogDefaults.containerColor`, effectively `surfaceContainerHigh`)
  — reasoned at the time as an acceptable "neutral system-chrome tone",
  unlike a hand-drawn mascot mark. **This turned out wrong once more
  dialogs existed**: with only this one dialog in the app, the uncustomized
  purple/pink M3 default was easy to read as "generic system chrome"; once
  `PasswordVerifyDialog`/`WeeklyGoalDialog`/`ClearHistoryConfirmDialog`
  existed too, the same fixed hue on *every* dialog regardless of
  Sage/Lavender/Terracotta became visible as a real mismatch and was
  reported directly. Fixed in `CalmOtterTheme.kt` by customizing
  `surfaceContainerHigh` per palette after all (see its own doc comment
  for the up-to-date list of which roles are customized — `surfaceVariant`/
  `primaryContainer` still aren't, per CLAUDE.md). Only the row
  content remains a place this design chooses `onSurface` deliberately,
  same as before.
  `MainScreen`'s `onStart` lambda passed into `PondOtter` is what decides
  which behavior a tap gets: `if (BuildConfig.DEBUG || (accessibilityOk &&
  dndOk)) startSession() else showPermissionDialog = true` — the
  `BuildConfig.DEBUG ||` short-circuits the whole check in debug builds
  (including CI's `assembleDebug`), so a session can be started for manual
  testing without actually granting Accessibility/DND first. Release builds
  are unaffected (`BuildConfig.DEBUG` is `false` there, same check as
  before). This doesn't fake the underlying OS permissions — the real
  service still won't run if Accessibility genuinely isn't enabled, and
  `SessionManager.setPauseDnd()` already no-ops silently when DND
  access isn't granted (see `app-blocking-and-home-lock/design.md`) — it
  only skips the *app-level* gate that would otherwise stop you from
  starting a session at all while iterating on everything else (Settings,
  History, the block screen). Requires `buildFeatures.buildConfig = true`
  in `app/build.gradle.kts` (off by default on modern AGP) to generate the
  `BuildConfig` class at all.
- **`PermissionStatusCard`** (internal composable, `SettingsCards.kt`) — a
  `Surface` (same `primary.copy(alpha = 0.06f)` tint as `SessionsChartCard`
  on Home, for visual consistency between the app's two card-shaped
  containers) wrapping three `PermissionStatusRow`s (accessibility, DND,
  Home-app), each a small circle (filled + "✓" when done, outlined and
  empty when not) + label + trailing "Done" (muted) or an action word in
  `primary` (`"Grant"` for the two system permissions, `"Set"` for Home-app
  — distinct verb since it's a different kind of action, an app-level
  setting rather than a system permission grant). Always visible, all
  three rows, whether done or not — a status view to check occasionally,
  not a to-do list that shrinks; contrast with the Home dialog above, which
  only ever shows what's missing.
- Both **reuse `isAccessibilityServiceEnabled()`/`isDndAccessGranted()`**
  from the new shared `PermissionChecks.kt` (see "What moved where, and
  why") rather than each Activity computing them independently.
- **`isDefaultHome()`/`promptSetAsHome()`** moved to `SettingsActivity`
  unchanged at the time — `SettingsScreen` receives them as
  `isDefaultHome: () -> Boolean` / `onSetHome: () -> Unit`, refreshed by the
  same `resumeSignal` as the two permission checks. `promptSetAsHome()`'s
  own implementation was later found broken on Android 10+ and rewritten
  around `RoleManager` — see `app-blocking-and-home-lock/design.md`'s
  "Settings' 'Home app' switch: two real bugs, both found via logcat".

## Tinted background: `Modifier.calmBackground()`

A fifth pass gave Home and Onboarding (only — not Settings or History) a
very light `primary`-tinted vertical gradient background,
in place of the plain neutral `background` they inherited from the window
theme before. `Modifier.calmBackground()` (`ui/screens/CalmBackground.kt`)
is a `@Composable` `Modifier` extension:

```kotlin
this.background(
    brush = Brush.verticalGradient(
        colors = listOf(primary.copy(alpha = 0.09f), primary.copy(alpha = 0.02f))
    )
)
```

applied to the root `Column` right after `.fillMaxSize()` and before
`.safeDrawingPadding()`/`.padding(...)` (so the tint fills the whole screen,
including the system-bar insets, not just the safe-drawing area). It's a
single shared function (not duplicated per-screen) because every caller
wants the exact same treatment; it lives in `ui/screens/` since
`MainScreen.kt`, `OnboardingScreen.kt`, and (added later, see
`app-blocking-and-home-lock/design.md`'s "BlockScreen redesign")
`BlockScreen.kt` are all in that package and can use an
internal-visibility file directly, no export needed elsewhere.

**Why a low-alpha gradient of `primary` and not `primary` itself as a solid
fill** — the alternative was explicitly considered and rejected: `primary`
at full intensity as the background would have broken `OtterFloatMark`
everywhere it's drawn, not just the text contrast. In the real implementation (see
`mascot-marks/design.md`) the mark's fur is `primary` at low alpha, its
"eyes" are drawn in the literal `background` color (meant to read as
negative space against the screen), and its nose is `primary` at full
strength — if `background` itself became `primary`, fur/eyes/nose would
collapse toward the same hue and the mark would render as a near-featureless
blob, on top of every `onSurface`/`onBackground` text needing to flip to a
light color to stay legible on a dark/saturated fill. The chosen low-alpha
gradient composites over the existing neutral `background` without
changing what color role any other element already reads — `OtterFloatMark`,
chips, the chart card, and every text color are completely unaffected,
which is why this was a small, low-risk change instead of a redesign.

## Info section: `InfoCard`/`InfoLinkRow` (`SettingsScreen.kt`, shown by `InfoScreen.kt`)

> **Moved 2026-12-10 (rc-1.6):** the two Info sections and the footer
> (version, "Made by calca" · "License") are now their own page,
> `InfoActivity` / `InfoScreen`, reached from a single "About and support"
> row at the bottom of Settings. The helpers stay in `SettingsScreen.kt`,
> now `internal`. See "Third pass" under "Redesign pass: Settings".

A sixth pass added an "Info" section at the bottom of Settings — the only
UI in the whole app that opens something external (a browser). Same visual
language as `PermissionStatusCard` above (`Surface` at `primary.copy(alpha
= 0.06f)`, `HorizontalDivider` between rows), for consistency between
Settings' two status/info cards, not styled as buttons like "Change
password"/"Manage allowed apps" — there's nothing to *do* here, just
somewhere to go.

- **`InfoCard`** wraps three `InfoLinkRow`s: GitHub repo, license, developer.
- **`InfoLinkRow`** — a label (`Modifier.weight(1f)`, so a long label
  doesn't push the trailing glyph off-screen) plus a trailing "↗" in
  `primary`, the whole row `Modifier.clickable`. No icons anywhere else in
  Settings, so none here either — consistent with the rest of the screen.
- **URLs live in `SettingsActivity.kt`** as two top-level `private const
  val`s (`GITHUB_REPO_URL`, `GITHUB_DEVELOPER_URL`), not in `SettingsScreen.kt`
  — the screen only receives `onOpenGitHub`/`onOpenLicense`/`onOpenDeveloper`
  lambdas, each just `startActivity(Intent(ACTION_VIEW, Uri.parse(url)))`
  via a shared private `openUrl()` helper. The license URL is derived from
  the same `GITHUB_REPO_URL` (`"$GITHUB_REPO_URL/blob/main/LICENSE"`) rather
  than being its own constant, so the two never drift apart.
- **The `LICENSE` file the license row links to is a real file** at the
  repository root (MIT, added alongside this feature) — the in-app string
  and the link both point at an actual license grant, not a claim with
  nothing backing it. `README.md` gained a one-line `## License` section
  linking the same file, so it's discoverable without opening the app too.
- No `<queries>` manifest entry was needed for the `ACTION_VIEW`
  `http`/`https` intent — that's one of Android's automatically-exempted
  implicit-intent signatures under package-visibility rules (unlike
  `AllowedAppsActivity`'s `ACTION_MAIN`/`CATEGORY_LAUNCHER` query, see
  `app-blocking-and-home-lock/design.md`, which does need a `<queries>`
  entry since it enumerates *all* launchable apps, not one well-known
  implicit action).

### As of 1.2: aligned with Caravella

The rows above are history. Since 1.2 the bottom of Settings has the
same content as Caravella's, the developer's other app on duea.page, so
someone using both finds things in the same place. Calm Otter's own visual
language stays the same: neutral cards, ↗ on rows that open the browser.

- **"Calm Otter"** section: *Rate Calm Otter* (Play listing, the store app
  first, the web page as fallback) and *Invite your friends* (the share
  sheet via `Share.invite`, no ↗ because it stays in the app).
- **"Open source project"** section: *Buy me a coffee*
  (`https://ko-fi.com/calca`), *Source code* ("On GitHub, MIT license") and
  *Report a problem* (the prefilled GitHub issue, `feedbackUrl()`).
- Each `InfoLinkRow` has a title and a muted `bodySmall` subtitle.
- **Footer**: the version line ("Calm Otter 1.2.0 (build 210)", `bodySmall`,
  muted). It keeps the build number, unlike Caravella's, for the reason in
  the code comment. Below it, two links separated by "·": *Made by calca* →
  `https://duea.page`, and *License* → `LICENSE` in the repo. These are
  `FooterLink`s with a 48dp touch target.
- URLs are constants in `SettingsActivity.kt` (`GITHUB_REPO_URL`,
  `DEVELOPER_SITE_URL`, `SUPPORT_URL`) and open with `ACTION_VIEW`, as
  before. The `settings-about-sage-*` screenshot test covers the whole page,
  down to the footer.

## Full list-card redesign: `ThemeListCard`, `HomeCard`, `PasswordCard`, `PhrasesCard`

A seventh pass made every Settings section visually consistent — the same
`Surface(shape = RoundedCornerShape(20.dp), color =
MaterialTheme.colorScheme.primary.copy(alpha = 0.06f))` card, the same
`SectionLabel` heading above it — replacing the old dot-based theme picker
and plain checkbox with the same list-row/toggle idioms already used by
`PermissionStatusCard`.

- **`ThemeListCard`/`ThemeListRow`** replace `ThemePicker`/`ThemeDot`
  outright (the AndroidView `StateListDrawable`-based 3-dot row mentioned
  above, and the now-orphaned `drawable/theme_dot_{sage,lavender,terracotta}.xml`
  it read, all deleted). Each row is a swatch circle (`colorResource(R.color.*_primary)`,
  reactive to day/night — see `multi-theme-system/design.md` for why
  `colorResource()` and not `MaterialTheme.colorScheme.primary` is what
  makes each row show its *own* palette color regardless of which theme is
  currently active) + label + a trailing `settings_theme_selected` ("Selected")
  string on the active row instead of the old filled/outlined dot styling.
  `ThemeListRow`'s tap target is the whole row (`Modifier.clickable`), not
  just the swatch.
- **`HomeCard`** — a single row, `permission_row_home` label + a `Switch`
  bound to `homeOk`/`onSetHome`. Replaces the old "Set as Home" text button
  inside `PermissionStatusCard`; Home-app status is no longer mixed in with
  the two OS permission rows, it's its own section since it isn't a
  system-level "grant" in the same sense.
- **`PasswordCard`** — when `partnerName` is non-null/non-empty, a leading
  read-only row (`settings_password_set_by`, e.g. "Set by Luca") above a
  divider, then the existing `SettingsActionRow`s for "Change password" and
  "Manage allowed apps" (both pre-existing, just relocated into this
  specific card/section instead of loose rows). The name row is omitted
  entirely (no empty "Set by" placeholder) when no partner name was
  captured during onboarding or a plain `setPassword(password)` call was
  used — see `onboarding-and-password/design.md` for where the name comes
  from.
- **`PhrasesCard`** — the "Show phrases during pause" preference moved from
  a plain `Checkbox` + label row into the same card-with-`Switch` shape as
  `HomeCard`, for visual consistency; behavior (`phraseManager.isEnabled()`/
  `setEnabled()`) unchanged.
- **`settingsSwitchColors()`** (internal, `SettingsScreen.kt`, formerly `calmSwitchColors()`) — a shared
  `SwitchDefaults.colors(...)` restricted to the same eight palette-safe
  roles as everywhere else in this app (`primary`/`onPrimary`/`onSurface`
  only, see the `surfaceVariant` trap note in CLAUDE.md), used by both
  `HomeCard`'s and `PhrasesCard`'s `Switch`es so they look identical and
  never accidentally pull in an uncustomized M3 role.
- Net effect: every Settings section now reads as "a labeled card", with
  `PermissionStatusCard` no longer the only one — `HomeCard`, `ThemeListCard`,
  `PasswordCard`, `PhrasesCard`, and the pre-existing `InfoCard` all share
  the same visual grammar.

## Every full screen scrolls: `CalmScreenColumn`

The app's screens were `Column(fillMaxSize)` with no scrolling. When the
content didn't fit — a larger system font, a shorter screen — it was simply
clipped, **silently**. Measured on Home at `font_scale 1.5`: the "Tempo
insieme" button and the "again with…" shortcut disappeared entirely,
absent even from the semantics tree, with nothing on screen suggesting
anything was missing. Two entry points to a whole feature, gone. The
history card's title also overlapped its "History →" link, two `Text`s in
a `SpaceBetween` row with no width constraint between them.

`CalmScreenColumn` (`CalmBackground.kt`) is now the standard container:
`verticalScroll` plus `heightIn(min = maxHeight)` from a
`BoxWithConstraints`. The minimum height is what keeps the normal case
looking unchanged — while the content fits, the column is exactly the
viewport and `verticalArrangement` lays it out as before; past that it
grows and scrolls.

Applied to every full screen that lacked it: both group-pause lobbies, the
countdown, the host setup and QR-delay steps, the join code entry, and the
release step. Home uses the same idiom inline with
`Arrangement.SpaceBetween`, which preserves "header at top, card at the
bottom" without `weight`.

**`Modifier.weight` cannot be used inside a vertical scroll** — the
available height is infinite there. Home's middle column previously relied
on `weight(1f)`; distributing space is now `verticalArrangement`'s job.
That constraint is the single thing to remember when adding to these
screens.


## Secondary CTAs that read as tappable: `CalmSecondaryButton`

Reported plainly: the secondary calls to action "look uninviting", and on
Home specifically "they aren't clear". Both of Home's non-primary entry
points were bare text — `SessionsSummaryLink` ("1 day streak ›" /
"No sessions this week ›") and a `TextButton` for "Tempo insieme" — so
neither announced itself as something to touch. Which is right for the
*primary* action (tapping the otter is deliberately the only way to start
a pause, and nothing should compete with it) but wrong for two entries
into whole other parts of the app.

`CalmSecondaryButton` (`CalmBackground.kt`) is the shared treatment: a
`FilledTonalButton` whose container is `primary` at 14% and whose content
is `primary`, with an optional leading icon slot. The colours are passed
**explicitly** — `ButtonDefaults.filledTonalButtonColors()` would use
`secondaryContainer`/`onSecondaryContainer`, roles `CalmOtterTheme.kt`
doesn't customise per palette, so a stock Material 3 purple would appear
regardless of Sage/Lavender/Terracotta (the same trap CLAUDE.md documents
for `surfaceVariant`). The recipe already existed as the weekly-goal
button in `HistoryScreen.kt`; with five call sites it now lives in one
place instead of being copied.

The rule applied when converting: **one secondary CTA per screen**, the
most useful one. On Home that's "Tempo insieme" (keeping `TogetherMark` as
its leading icon); in the group-pause lobbies it's the code/QR fallback,
not the NFC↔search switch, which stays a text link because it only changes
how the same screen searches. Anything that would make every link on a
screen look equally important is back where this started.

`SessionsSummaryLink` first got the weaker half of the same treatment: the
same pill shape with `primary` at **8%** — the token the unselected duration
chips already use — plus its text raised from 55% to 70% opacity. It is the
less important of Home's two shortcuts and shouldn't weigh the same as
"Tempo insieme"; 8% vs 14% was what said so.

Spacing was then reported as off, and fixed to an even 24dp rhythm down
the lower half of Home: duration chips → summary chip (`padding(top =
24.dp)`) → "Tempo insieme" (`padding(top = 20.dp)`, the 4dp difference
absorbed by the button's own minimum height). Before that, the two tinted
pills nearly touched and read as one block instead of two destinations.

### …and then back to a text link

Two tinted containers stacked under the pond still made Home look like it
had three offers on it. `SessionsSummaryLink` is now a plain text link:
no background, no fixed width.

What made this work where the *original* bare text failed is the colour, not
the shape. The first version was `onSurface` at 70% — grey text, which is
why nobody read it as tappable and why the pill was added. It is now
`primary` at full opacity, `labelMedium`/`Medium`, with the `›` alongside:
Home's only coloured piece of text, which is a stronger signal of "this
leads somewhere" than a tint at 8% ever was.

The container was also carrying the touch target. Without it the row is
about 20dp tall, so `heightIn(min = 48.dp)` is applied **after**
`clickable`, keeping the area that responds and the area that ripples the
same one.

This leaves "Tempo insieme" as the single tinted CTA on Home, which is what
the "one secondary CTA per screen" rule above asked for in the first place.
`HOME_PILL_WIDTH_FRACTION` (72%) survives with one caller and a different
reason: not alignment with a second pill any more, but keeping the button's
width independent of its translated label, so the column under the pond
doesn't shift by locale.


## Redesign pass: the Home

From the Stitch redesign, applied with three decisions taken against the
mockup rather than from it.

**The two status chips are gone before they arrived.** The mockup tops the
screen with "Riverbank Quietude" and "Water Flow" — evocative names with no
data behind them. Two decorative labels that never change, on the most-opened
screen, are noise; they were dropped rather than invented into something.

**The app name, not a section name.** The header keeps "Calm Otter", at
22sp SemiBold in `primary` (24sp Bold until 2026-10-16 competed with the
otter). The
mockup's "Home" title was dropped — it would name where you are in an app
that has one screen. An `OtterZenMark` (34dp) sat beside the name until
2026-10-16; it was removed because it repeated the big otter just below,
two otters on the same screen.

**The selected duration is the only filled element on the screen.** It used
to differ from the others by a darker tint only, which reads weakly on a
small screen; it is now `primary` with `onPrimary` text. It does not compete
with the otter: the otter is the action, this is a choice already made.

**The hint under the pond is `bodyMedium`, not `labelSmall`.** It is the only
instruction on the screen, and at 11sp on 45% opacity it read as a service
caption. It stays quieter than everything else — it points at the otter, it
does not compete with it.

Two smaller borrowings from the mockup: `SprigMark` on the streak link, which
ties it to the pond above it, and a wider "Tempo insieme" pill (72% of the
width).

What was **not** taken: the bottom navigation bar and the user avatar in the
header (asked for explicitly — neither has anything to lead to), the
seconds-level countdown, and the "Breathe gently with otter" pill, which
promises a breathing exercise the app does not have.

### The ripples behave like a stone in water

Asked for on review: slower, like a stone dropped in a pond. The old version
was a 3.6s loop at constant speed, constant stroke width and linear fade —
closer to a radar sweep than to water. Each ring now:

- **runs for 9 seconds**, with a new one starting every 3;
- **slows as it widens** (`t^0.8`). A stronger deceleration was tried first
  (`1-(1-t)²`, which is what water actually does) and looked worse: the ring
  shot away from the pond's edge and spent nearly its whole life far out and
  faint, which is to say invisible;
- **thins from 3.5dp to 0.9dp**, because the same energy is spread over an
  ever longer circumference;
- **fades almost linearly**, so it is gone before it would reach the edges
  of the page rather than being cut off there. `(1-t)^1.3` was tried and
  left the third ring at a fifth of its opacity, on a colour that has
  little contrast to begin with — invisible;
- **grows by 300dp and no more.** It used to grow by `size.height / 1.1`
  (~865dp), which meant a ring left the screen after a fifth of its life
  and the other two travelled on out of frame: three rings existed, one
  was visible. Reported as "shouldn't there be two or three of them?" —
  there should, and now there are.

### What the pond costs, measured

Reported while reviewing: the emulator's CPU spins with the Home open. It
does. Measured with `top` on the emulator, on the app process:

| what is running | CPU |
|---|---|
| Settings (nothing animates) | 0% |
| Home, no ripples, no otter bob | 18–35% |
| Home, otter bob only | 50–95% |
| Home, both | 65–100% |

So it is the two infinite animations, and it is *per frame*: this emulator
renders through GPU emulation (`ro.hardware.egl=emulation`), where every
frame costs far more than on a phone — a 10px bob of a small mascot has no
business costing 50% of a core.

Three things were fixed, in order of how much they mattered:

1. **The animations step 20 times a second, not 60** (`steppedFraction`).
   They last 9 and 3.2 seconds, so at 60fps they were repainting the screen
   sixty times a second to move things by fractions of a pixel. State now
   changes 20 times a second and Compose repaints 20 times. **64–88% → 8–12%.**
   It uses `withInfiniteAnimationFrameMillis` rather than a timer of its own,
   so it follows Compose's animation clock: it stops when the composition
   leaves and honours the system's "remove animations" setting.
2. The four still discs used to live inside the animated `Canvas`, so four
   large filled circles were repainted across the whole page every frame.
   They are their own `PondStill` now, which reads no animated state.
3. The otter's bob moved from `Modifier.offset`, which relayouts and repaints
   it, to a `graphicsLayer` translation, which only moves the layer.

4. **The ripples live in their own `graphicsLayer`.** Without one they shared
   a layer with everything else on the screen, so each step repainted the
   whole Home — header, pills, buttons and all — to move three thin arcs.
   Measured properly (kernel CPU time from `/proc/<pid>/stat` over ten
   seconds, since `top`'s instantaneous percentage is both noisy and
   relative to all four cores): **26.8% → 5.3% of one core.**

Steps 1 and 4 are what moved the numbers; 2 and 3 are right but made little
difference on their own. Two lessons worth keeping: the cost was the *frame*
rather than what was drawn in it, so the fix was to ask for fewer frames and
to repaint less of the screen per frame — and `top` was misleading enough to
send this in the wrong direction twice, which is why the figures above come
from `/proc`.

Rates: see "How fast the scene steps" below — the first answer here was too
slow and had to be revisited.

### How fast the scene steps

The rates landed at 10 steps/s for the ripples and 6 for the otter, and at
that speed the ripples visibly *stutter*: the ring's edge jumps about ten
pixels at a time, and because the radius is eased with `t^0.8` the first
jumps are the longest — exactly where the ring is brightest and thinnest.

Re-measured on the phone, warm process, debug build, five samples each, first
sample of every run discarded (it is the launch burst, not steady state):

| ripple steps/s | app CPU while animating |
|---|---|
| 10 | 10–20% of one core |
| 20 | 20–30% |
| 30 | 30–40% |

So cost is roughly linear in redraws, which contradicts the earlier note that
step rate "barely moved the needle". That earlier comparison was measured
with `am start` on an already-foreground activity — which does not call
`onResume`, so `restartKey` never changed and some samples were taken on a
scene that had already settled and was drawing nothing. Any measurement here
has to force a real return to the screen (HOME, then relaunch) and stay
inside the 30s window.

**30 steps/s is what ships.** The stutter goes, and the bill is bounded by
`SCENE_QUIET_AFTER_MILLIS`: thirty seconds at 30% of one core warms nothing,
and it was the *endless* animation that cooked the phone, not its frame rate.

The otter's bob also went to 30, and cost nothing measurable, because its
consumer reads it inside `graphicsLayer` — each step moves an already-drawn
layer instead of repainting one. That asymmetry is the useful thing to
remember: raising the rate of a value read in the draw phase of a `Canvas`
costs a repaint every step; raising the rate of one read in a
`graphicsLayer` transform costs almost nothing.

Re-confirmed here too: adding `graphicsLayer()` back to the ripple canvas
measured 30% with it and 30% without.

### The scene settles, and that is what actually quieted the fan

After `SCENE_QUIET_AFTER_MILLIS` (30s) the ripples fade out over 2.5s and the
otter's bob eases its amplitude to zero; both clocks then stop. Everything
restarts on the next `onResume` (`restartKey` is Home's `resumeSignal`), so
coming back to the screen brings the pond back to life.

It is not only a saving. A stone thrown in water makes ripples that *end* —
the endless ones were the artifice.

**On a real phone** (Galaxy S22, 120Hz), which is what actually matters and
where the user had felt the device get warm:

| state | app CPU |
|---|---|
| scene animating | ~25% of one core |
| scene settled | ~0.1% |
| app backgrounded | ~0.2% |

Two things had to be fixed before that number came down, and one had to be
un-fixed:

- **Animated values are read in the draw phase, not in composition.**
  `steppedFraction` returns a `State<Float>`; the ripples read it inside the
  `Canvas` lambda and the otter's bob inside `graphicsLayer`. Read at the call
  site instead, every step recomposed the screen: `dumpsys gfxinfo` showed
  GPU at 3ms against a 16ms frame with "Slow UI thread" on every frame, and a
  per-thread breakdown put 42% of a core on the main thread against 0.3% on
  the RenderThread. It was never the drawing.
- **`graphicsLayer()` on the two full-page canvases was removed again.** It
  measured no better than without, and a full-screen offscreen layer is not
  free.
- Ripple *size* barely moved the needle: 300dp of travel versus 60dp
  measured the same. The cost is per update, not per pixel. (Step *rate*
  was once written up here as equally irrelevant. That was wrong — see
  below.)

**Measuring this was harder than fixing it**, and the numbers above are the
third set: in-guest `top` and `/proc` on the emulator swung between 17% and
77% across identical samples; one emulator reading was taken with its screen
asleep (which is how "27% → 5.3%" reached a commit message); and on the phone
the first readings were taken while it was *dozing* or still JIT-compiling
after an install. Anything measured within a few seconds of an install, or
without checking `mWakefulness=Awake`, is noise.

For reference, the emulator on the host, the metric that matched the fan: `/proc` and
`top` inside the emulator swung between 17% and 77% across identical samples,
and one of those readings was taken while the emulator's screen had gone to
sleep, which is how an earlier claim of "27% → 5.3%" ended up in a commit
message. Sampling the emulator process on the host with `ps` is stable:

| state | emulator process on the Mac |
|---|---|
| app closed or backgrounded | ~9% |
| app open, scene animating | ~520–680% |
| app open, scene settled | ~11–38% |

The surprise: with the ripples already stopped but the otter still bobbing,
the emulator sat at ~300%. A 10dp bob of a small mascot was costing three
host cores, because any continuous animation keeps the whole emulated display
pipeline running. That is why the bob settles too, and not only the pond.

### The pond, measured rather than guessed

`AmbientRipples` draws **four concentric filled discs** — pale around the
mascot, then white, then pale, then a veil — with the ripples starting at the
outer edge and travelling off the page, so they leave the still pond instead
of crossing the otter.

The radii come from the mockup itself, dumped as raw RGB and walked row by
row for colour boundaries. Three rounds of eyeballing had produced three
wrong ponds, and the measurement corrected two distinct mistakes:

- **Which row.** The first measurement used y=127 and read the wrong circles;
  the pond's centre is y=145. On the right row the boundaries fall at 27, 48,
  64 and 80px from the centre — 47, 83, 110 and 138dp at the mockup's 390dp
  width, rescaled here to 54, 91, 121 and 151dp.
- **Which disc is white.** It is the *second*, not the innermost. One attempt
  inverted the order; another took the inner pale disc for the halo
  `OtterZenMark` draws for itself and dropped it altogether — but it is a
  disc of the pond, and without it the mascot floats in the middle of the
  white with nothing holding it.

The otter is 118dp and the progress ring 182dp, running along the white
disc's edge, which is where the mockup puts the progress dot. The mockup's own ratio
would put the mascot at 88dp; it was raised twice on review, and 118dp is
where it stops — its 59dp half-width against the inner pale disc's 54dp
radius means the ears now just cross that disc's edge, which reads as the
otter sitting *in* the pond rather than floating over it. Past ~130dp it
would start touching the white band instead.

Two constants moved as a consequence, and both stay fixed and shared —
they are heights *reserved*, not measurements of content, which is the whole
point of them: `OtterSlotHeight` 272dp → 400dp, because a 151dp radius plus
margin does not fit in 272dp and the pond landed on "Tocca l'otter per
iniziare"; `OtterBelowReserveHeight` 100dp → 295dp, because the pond fills
the upper half — measured on screen there were 190px of emptiness above it
and 20 below.


## Redesign pass: Settings

**Section headers became signposts.** Uppercase, letter-spaced, at 55%
opacity. With six sections, the eye has to be able to skip them; a heading as
strong as its content forces you to read all of it to find where you are.

**The four palettes are a 2×2 grid** (`ThemeGridCell`), not a list. Colours
are compared by seeing them together, not by scrolling four rows. Two `Row`s
rather than `LazyVerticalGrid`: four fixed cells inside an already scrolling
page, and a lazy grid nested in a vertical scroll is the wrong translation of
this layout — the same reason the session list in History is not a
`LazyColumn`. Selection is a border around the cell, not a tick: what is
being compared here is the colour, and a highlighted box says it without
putting a glyph on top of the tint.

**Every row carries an icon** in a round tinted pastille, the same container
as the pause screen's action badges, so the app has one shape for "something
you touch". The accessibility row reuses `EyeGlyph` — promoted out of
`PasswordOutlinedTextField`, where it was private — because that service is
precisely the thing that watches which app is in front; the others are
Material core icons (bell, house, padlock, list) plus `SprigMark` for the
phrases toggle.

Two things the first pass got wrong and the emulator showed: the permission
rows ended up with *two* round shapes side by side, the old status circle and
the new icon, with the first adding nothing — the state is already written to
the right ("Grant" against "Done"), in words rather than in shape. And the
phrases section header repeated its own row verbatim, so it became "Pause
experience" (`settings_pause_experience_label`).

**The version closes the page.** Not decoration: since CI stamps versionCode
and the patch with the run number (see app/build.gradle.kts), this line is
the only way, phone in hand, to know which build you are running — half an
hour went into exactly that confusion while debugging on an S22. A local
build reads "0.4.0+1 (build 1)" (last tag plus build number), which is the
honest answer for one.

### Second pass: section order, a leftover Spacer, and a grid that only broke in Italian

Three things reported together, all on Settings, none of them touching a
value or a permission — just the page's own layout.

**Section order.** Was Permissions, Home, Theme, Password, Pause
experience, Info; is now Theme, Password, Home, Pause experience,
Permissions, Info. Theme and Password lead because they are the two
things someone comes to this screen to *change*; Permissions moved down
because it is a status to check, not a choice to make, and nothing about
it being system-level earns it the top of the page — if something here
is actually blocking, the otter tap already says so (see
`PermissionExplainerDialog` in `MainScreen.kt`).

**The icon misalignment was the leftover status circle, not a new bug.**
"Two things the first pass got wrong" above records that the old status
circle next to each permission's icon was removed as redundant. What that
paragraph does not say — because it wasn't true yet — is that removing
the *circle* left its `Spacer(width = 12.dp)` behind, still there, still
pushing `PermissionStatusRow`'s icon and label 12dp further right than
every other row on the page. Nobody had a reason to notice a single
row's icon sitting slightly off from its neighbours until the *rows*
were compared directly, which is what happened here: reported as "le
icone non sono ben allineate", confirmed by reading off each row's label
bounds from the accessibility tree rather than eyeballing screenshots —
`Accessibilità`/`Non disturbare` started at x=330, every other row's
label (`App Home`, `Cambia password`, `Mostra frasi…`) at x=258. Fixed by
deleting the stray `Spacer`, not by adding one everywhere else to match
it.

**The theme grid only looked broken in Italian because only Italian's
labels are long enough to wrap.** `ThemeGridCell` sized itself off its
own content, so two cells sharing a `Row` had independent heights
whenever their labels wrapped differently. "Sage"/"Deep Forest" and
"Salvia"/"Foresta profonda" all fit one line in both languages, so the
top row was never visibly broken in either; "Dusk Sand"/"Dawn Clay" fit
one line too, but "Sabbia al tramonto" wraps to two while "Argilla
all'alba" stays on one — so the bottom row grew a visibly ragged edge,
in Italian only, which is exactly the shape of what was reported ("il
tema, quando è italiano, non è ben allineato"). The fix does not
special-case Italian or these particular strings: `Row(Modifier.height(
IntrinsicSize.Max))` around each pair plus `Modifier.weight(1f)
.fillMaxHeight()` on every `ThemeGridCell` makes both cells in a row
stretch to whichever is taller, by construction, for any label length in
any language — including ones not written yet.

Verified on-device in both languages (the per-app locale override,
`cmd locale set-app-locales com.calmotter.app --locales it-IT`, rather
than the emulator's system locale — this app has no other Italian
region to fall back to since `values/` *is* the Italian base and
`values-en/` the only other one, so switching the system away from
English was enough, but the per-app command is the more targeted tool
and was cleared again afterwards): row label bounds now agree across
every card, and both theme-grid rows sit flush in Italian.


### Third pass (2026-12-10): a shorter page

Reported as too complex. Three changes, chosen by the user:

- **Permissions only when one is missing**, and then first on the page. With
  both granted the section was a read-only card ("Done", "Done"). The first
  frame reads the state directly, so it doesn't flash in and out.
- **Reminders apart**: "Sunday evening note" and "Daily nudge" leave
  "Automatic", which keeps only what starts a pause or a breath (Scheduled
  pauses, After long use, A breath before).
- **About and support on its own page** (`InfoActivity`): rating, invite,
  coffee, source, report, version and footer. One row in Settings.

Theme stays as the 2×2 grid (the user kept it).

### Design critique (2026-12-20): three small changes

From a structured critique of Home, pause and Settings (proposals on a
canvas, picked by the user):

- **"Unlock" on the pause page is tonal** (`CalmSecondaryButton`, like
  "Time together" on Home), not a filled primary button. Same place, same
  48dp; on a pause page the strongest thing shouldn't be the way out. The
  tonal tint is lighter in dark mode (alpha 0.09 instead of 0.14): at 0.14
  Still Water dark measured ~4.4:1, now every palette is above 4.8:1.
- **The Home hint names the duration**: `home_start_hint_for`, "Tap
  **Otter** for **1 hour**" with `durationWords()`, so the selected pill
  and the gesture read as one thing. The otter's TalkBack label keeps
  `home_start_hint` (the pill already announces the duration).
- **One icon, one meaning in Settings**: the bell meant Do Not Disturb,
  the bubble and the Sunday note. Now a moon for Do Not Disturb
  (`ic_moon`), overlapping windows for the bubble (`ic_bubble_layers`),
  quotes for phrases (`ic_quote`), a speech bubble for the daily nudge
  (`ic_speech`); the bell stays only on the Sunday note. The sprig and
  two-otter marks drew at 32-40% alpha and looked disabled; every row icon
  is now the same solid `primary` through `RowIcon(@DrawableRes)`.

## The otter — the app's main button — had no accessibility label

Found during a full-project review (`TODO.md` "4.2"), not a report:
`OtterZenMark` is drawn with `Canvas`, which carries no text a screen
reader can read. Without an explicit label, TalkBack announced the tap
target as an unlabelled "Button" — for the one action every session in
this app starts with.

**The actual clickable node in production isn't in this file.** "Living
Pond: `PondOtter`" above describes the version this section was
originally written against; a later refactor (see `PersistentOtter.kt`'s
own class doc, and `app-blocking-and-home-lock/design.md` for where it's
referenced from that side) moved the real, always-on-screen otter out of
both `MainScreen`/`BlockScreen` into a single node, `PersistentOtter`,
that `MainActivity` renders *above* the Home/Block cross-fade so it never
has to jump or re-clip mid-transition. `PondOtter`'s own `OtterZenMark` +
`.clickable(...)` (described above) still exists and is still correct,
but `MainActivity` always passes `drawOtter = false` to both screens — so
that copy only actually runs for the two standalone callers that skip
`MainActivity` entirely (`BlockOverlayActivity`, the accessibility
service's bridge overlay), and neither of those makes the otter
clickable in the first place. First attempt at this fix only touched
`PondOtter`, verified against the wrong node with `uiautomator dump` (an
otherwise-installed rebuild's `content-desc` didn't change), and only the
process being stale — not the fix being on the wrong composable — was
suspected at first; re-checked by tracing the actual `setContent{}` call
graph before finding `PersistentOtter`.

Fixed in both places — `PersistentOtter.kt` (the one that matters) and
`MainScreen.kt`'s `PondOtter` (for consistency/future-proofing the
standalone path): `Modifier.semantics { contentDescription = ... }`
chained after the existing `.clickable(...)`, applied only while the tap
is actually live (`enabled && !isStarting` / `!sessionActive &&
!isStarting`) — during an active pause the otter isn't a button and
shouldn't announce as one.

The label reuses `home_start_hint` ("Tap **Otter** to start", the same
string already visible on screen) rather than inventing new copy — but
not verbatim: that string carries literal `<b>`/`</b>` tags that
`boldAnnotatedString()` (`OnboardingScreen.kt`) parses into visual bold
styling. Read to `contentDescription` as-is, TalkBack would speak the
tags themselves. Fixed by taking `boldAnnotatedString(...).text` — the
plain-text projection of the same `AnnotatedString` used for the visible
label — instead of the raw resource string.

Verified end-to-end via `uiautomator dump`'s `content-desc` output (a
reasonable proxy for what TalkBack itself would announce, without a
physical accessibility-service pass): after force-stopping and
relaunching so the freshly built code actually ran (`am start` on an
already-resumed activity does not restart its process), the otter node
now reports `content-desc="Tap Otter to start"` — clean text, no markup.


## `MainScreen.kt` split into three files

`TODO.md` "7": 1,171 lines, the largest file in the project — no specific
defect tied to the size, flagged and fixed anyway as housekeeping. Split
along the natural seams the file already had, moving code, not rewriting
it:

- **`HomePond.kt`** — the pond scene: `PondOtter`, `PondStill`,
  `AmbientRipples`, `steppedFraction`, `TapConfirmBurst`,
  `rememberOtterFloatOffset`, `RingReleaseBurst`, `ProgressRing`. Kept
  together because they're one visual system (`PondOtter` itself calls
  `ProgressRing` directly), and because three of them —
  `rememberOtterFloatOffset`, `RingReleaseBurst`, `ProgressRing` — are also
  called from `BlockScreen.kt`, not just from here.
- **`HomeSummary.kt`** — the weekly stats row: `SessionsSummaryLink`,
  `WeekSummary`, `weekSummaryOf`, `weeklySummaryText`, `formatMinutes`.
  Home-only, used nowhere else.
- **`MainScreen.kt`** (trimmed) — the actual screen entry point:
  `MainScreen()` itself, `PermissionExplainerDialog`/`PermissionReasonRow`,
  `DurationChipRow`, and the module-wide constants (`HomeHeaderHeight`,
  `OtterSlotHeight`, `DEFAULT_SESSION_DURATION_MINUTES`) that other files
  (`OtterAnchoredScreen.kt`, `MainActivity.kt`) already depended on by name.

All three stay in `com.calmotter.app.ui.screens` — same package as before,
so nothing anywhere else in the project needed an import changed; Kotlin
resolves same-package symbols without one. The only visibility changes
were `private` → `internal` on the handful of functions/types now called
from a sibling file instead of from within the same one (`PondOtter`,
`PondStill`, `AmbientRipples`, `TapConfirmBurst`, `SessionsSummaryLink`,
`WeekSummary`, `weekSummaryOf`) — `rememberOtterFloatOffset`/
`RingReleaseBurst`/`ProgressRing` were already non-`private` beforehand,
since `BlockScreen.kt` was already calling them across files.

Also removed in the same pass: an unused `val context = LocalContext.current`
at the top of `MainScreen()`, noticed while rewriting the file wholesale —
pre-existing dead code, unrelated to the split itself, left in because
touching a file completely anyway is a reasonable moment to remove a stray
line nothing read.

Verified: `assembleDebug` compiled clean on the first attempt (no
unresolved-reference errors from the visibility changes), full
`lintStableDebug`/`lintBetaDebug`/`testStableDebugUnitTest`/
`testBetaDebugUnitTest` pass (16 suites, zero failures, including
`OtterAnchoredScreenTest` — the one test most likely to notice if the
otter's position regressed). Live on the emulator: Home renders identically
(screenshot compared against the pre-split one), tapped the otter to start
a pause, `BlockScreen` renders its shared ring/otter from the new
`HomePond.kt` correctly, unlocked with the password, back to Home — full
round trip, no crash, no exception in `adb logcat`.

## Dissolvenza sul bordo destro della riga di durata, quando scorre

Trovato nella stessa revisione screenshot-by-screenshot citata in
specs/group-pause/design.md ("Anello attorno all'otter..."): l'ultima
pillola della riga durate (`DurationChipRow`, `MainScreen.kt`) finiva
tagliata a filo del bordo destro senza alcun indizio che la riga
scorresse — si leggeva come "le opzioni finiscono qui", non "scorri per
vederne altre".

`Modifier.horizontalFadeEdge()` (nuovo, privato a `MainScreen.kt`) sfuma
l'ultimo tratto (24dp) in trasparenza con `BlendMode.DstIn` invece di
ricoprirlo con una toppa a tinta unita: funziona sopra qualunque sfondo
senza dover indovinare un colore da abbinare. `visible`, guidato da
`ScrollState.canScrollForward`, spegne la sfumatura quando non c'è più
nulla da scorrere — altrimenti l'ultima pillola resterebbe
permanentemente più tenue anche a fine corsa, leggendosi come un difetto
invece che come un indizio. Verificato: con lo scroll all'inizio "2h30"
sfuma sul bordo, scorrendo fino in fondo "4h" (l'ultima) torna a piena
opacità.

**Due bug trovati e corretti prima di arrivare a questo risultato, sul
proprio dispositivo, non solo a lettura di codice:**
- Il trucco `graphicsLayer { alpha = 0.999f }` per forzare la
  composizione off-screen richiesta da `DstIn` non basta più su questa
  versione di Compose: senza `compositingStrategy =
  CompositingStrategy.Offscreen` esplicito, l'intera riga appariva come
  una barra nera piena.
- Con quello corretto, l'intera riga *spariva* — l'ordine dei colori del
  gradiente era invertito (`Transparent` prima, `Black` dopo): col
  `TileMode.Clamp` di default, tutto ciò che sta a sinistra della zona
  `[startX, endX]` eredita il colore/alfa del primo stop, quindi l'intera
  riga (non solo l'ultimo tratto) ereditava l'alfa 0 di `Transparent`.
  Va `Black` (alfa 1, "lascia intatto") prima, `Transparent` dopo, solo
  al bordo.

Full build/lint/test verde sul risultato finale.

## Settings: sections regrouped (UI review)

Order now: **Theme · The pause · Password · Permissions · About**.

- **The pause** is one card with everything that shapes a pause: Manage
  allowed apps, Scheduled pauses (count), Leave without password (short
  value "10 min" — "After 10 min" wrapped the label onto two lines), Show
  phrases during pause, Sunday evening note, Home app (its forwarding hint
  is now the row's subtitle). Switch rows share `SettingsSwitchRow`.
- Before: allowed apps and slow exit sat under *Password* only because
  they ask for it; Scheduled pauses, Home and Pause experience were
  one-row sections, two of which repeated their heading in the row.
- **Password** is a single row: Change password, with "Set by Alex" as the
  row's value (it was a plain line without icon).
- `HomeCard` and `PhrasesCard` were removed (now rows);
  `settings_home_label`, `settings_pause_experience_label` and
  `settings_slow_exit_value` strings removed, `settings_pause_label` added.

### Split again (2026-10-15)

With "After long use" the single card reached seven rows of four different
kinds (reported: "troppe opzioni"). Order now: **Theme · During a pause ·
Automatic · Password · Permissions · About**.

- **During a pause** (`settings_pause_label`, "Durante la pausa"): Apps
  that stay, Leave without password, Show phrases (shortened from "Show
  phrases during pause", which repeated the heading).
- **Automatic** (`settings_auto_label`, "In automatico"): what Calm Otter
  does on its own, without a tap on the otter. Scheduled pauses, After
  long use, Sunday evening note.
  Since 2026-12-23 the first row is "Sleep and wake-up" (specs/sleep-pauses/).
- **Home app** moved into the Permissions card (`PermissionStatusCard`'s
  `extra` slot): a system setting the block relies on, like Accessibility
  and Do Not Disturb, not an option of the pause.

## "Tap me whenever you want a pause"

The "Tap Otter to start" line alone might not be enough the first time
(reported). A bubble above the otter, pointing at it ("Tap me whenever you
want a pause", `OtterHintBubble`), fades in two seconds after Home appears
— so it doesn't land on top of the arrival from onboarding — and only
while no pause has ever been done (`OtterHint`: empty history and no "done"
flag). It disappears for good at the first pause, however it starts
(`SessionManager.startSession` marks it done: otter, widget, tile,
schedule, together), or when tapped. Only the bubble: an animated ripple
and a coach-mark overlay were considered and dropped as louder than needed.
Screenshot tests capture Home at 1 s, before the bubble appears. Since 2026-10-17 a daily bubble follows the first one (see
`specs/otter-daily-hint/`).

## The mode bar (2026-12-28)

`HomeModeBar`, at the bottom of Home: **Waves, Pause, Together**, with the
ordinary pause in the middle, under the otter. Not the
sections of the app (History and Settings stay in the header) but the ways
to take a pause: the otter never moves and tapping it always starts the
chosen one; only what sits below it changes (durations, or the waves line).
It replaces the "Time together" button. In "Together" the tap opens the
phone-to-phone screen, or the chooser without NFC.

- **Always opens on Pause** (`MainActivity.homeMode`: reset by a new launch
  and at the end of a pause, kept across recreation), so the usual gesture
  never starts something else. Back goes to Pause first.
- Flat (1.15.0-rc5, asked for after a rounded track in rc4): no background,
  the name only on the chosen mode, in a tonal pill (`calmTonalColor()`);
  the others are icons, with their name for TalkBack. The selected duration
  stays the only filled element. Three fixed, symmetric slots, so nothing moves when
  choosing. Its center is where "Unlock" appears.
- The label stops growing at font scale 1.5, like system bars; above 1.15
  it sits under the icon.

## Portrait only

Every activity declares `android:screenOrientation="portrait"` (with
`tools:ignore="LockedOrientationActivity"`): the layouts — the anchored
otter, CTAs pinned to the bottom — aren't designed for landscape, and
landscape isn't supported. From Android 16 the system ignores orientation
locks on large screens (tablets, open foldables), where the app stays
free to rotate. Checked on the emulator by forcing a landscape rotation:
Calm Otter stays upright.


## Design review fixes (2026-12-29)

- The "Insieme" icon in the mode bar with NFC is `OtterPairMark`, in the same
  tint as the other icons: `OtterTapMark` at 24dp looked like a pair of
  glasses, and its back otter had about 2.4:1 of contrast.
- One arrow for "opens a page": "›" everywhere, also in Settings and on the
  weekly goal (it was "→"). "↗" still means it leaves the app.
- `SettingsActionRow` keeps 12dp between label and value; the label wraps.
