# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project overview

Calm Otter is a native Android app (Kotlin) that helps reduce phone usage. The
user (or, by design, an "accountability partner" who alone knows the unlock
password) starts a pause session; for its duration every app except Phone is
blocked and notifications are silenced, and only the correct password ends it
early. Everything is local — no backend, no network calls, no analytics.

The lock is intentionally "soft" (see README.md "Known Limits" section): it
relies on an AccessibilityService and Do Not Disturb, not on Device Owner /
MDM provisioning. Do not describe it as tamper-proof in code, comments, or UI
copy — the honesty of that framing is part of the project's stated values
(see CONTRIBUTING.md).

## Product flavors: `beta` vs `stable`

Two flavors on the `channel` dimension, so a beta build can sit installed
side by side with the "real" one on the same device instead of forcing an
uninstall to test — not `dev`/`staging`/`prod`, which wouldn't mean
anything here (no backend, no remote config to differentiate; see "no
network calls" above).

- **`stable`** — no suffix, keeps the existing `applicationId`
  (`com.calmotter.app`) and `versionName`. The one that matters.
- **`beta`** — `applicationIdSuffix = ".beta"`, `versionNameSuffix =
  "-beta"`, and its own `app_name` ("Calm Otter Beta") via
  `app/src/beta/res/values{,-en}/strings.xml` (overrides just that one
  string; everything else in `beta` inherits from `main`) — otherwise two
  identical "Calm Otter" icons in the launcher would be indistinguishable,
  defeating the point of installing both.

Because flavors exist, several task names now need the flavor spelled out
— `lintDebug`/`testDebugUnitTest` are ambiguous and fail with "Ambiguous
matches" (Gradle lists the real candidates in that error, which is the
fastest way to find a task name after touching `build.gradle.kts`).
`assembleDebug`/`assembleRelease`/`lint`/`test` bare, on the other hand,
still resolve as umbrella tasks aggregating both flavors — but bare `test`
doesn't accept `--tests` (it's a lifecycle task, not the actual `Test`
task), so filtering needs the real per-flavor task name.

## Commands

```bash
./gradlew assembleDebug                                  # build both flavors' debug APKs
./gradlew testStableDebugUnitTest testBetaDebugUnitTest  # run all unit tests (Robolectric), both flavors
./gradlew testStableDebugUnitTest --tests "*.SessionManagerTest"                    # single test class
./gradlew testStableDebugUnitTest --tests "*.SessionManagerTest.methodName"         # single test method
./gradlew lintStableDebug lintBetaDebug          # Android Lint (must be 0 errors — CI enforces this), both flavors
./gradlew bundleStableRelease         # signed Play Store .aab (stable channel)
./gradlew assembleBetaRelease         # signed pre-release .apk (beta channel)
                                      # both need KEYSTORE_PATH/KEYSTORE_PASSWORD/
                                      # KEY_ALIAS/KEY_PASSWORD env vars
```

CI (`.github/workflows/ci.yml`) runs lint + unit tests for both flavors and
`assembleDebug` on every branch/PR — treat lint errors and test failures as
build-breaking. `.github/workflows/android.yml` produces, from a
secrets-backed keystore on push to main/master: a signed `stable` `.aab`
for the Play Store, and a signed `beta` `.apk` as a pre-release build.

Those signed artifacts are **version-stamped per run**: `android.yml` passes
`OTTER_BUILD_NUMBER=${{ github.run_number }}`, and `app/build.gradle.kts`
derives `versionCode` from it; `versionName` is the last `vX.Y.Z` tag plus
the run as semver build metadata ("0.4.0+171", read with `git describe`).
On a release tag `v*` the `versionName` is the tag instead (`v0.2.0` →
"0.2.0", via `OTTER_VERSION_NAME`), and the `publish-internal` job uploads
the AAB to Play's internal track; promotion to closed testing/production
is manual (`play-promote.yml`, see `docs/store/README.md`).
Releases follow semver (patch = fixes, minor = features or visible
changes, major = 1.0.0 / breaking) and are cut with
`gh workflow run release.yml -f bump=…`, which tags and runs `android.yml`;
don't tag by hand. See "Versions" in `docs/store/README.md`.
Local builds have no such variable and always come out as `<last tag>+1` (1), so a
local APK will not install over a CI one — pass the variable by hand
(`OTTER_BUILD_NUMBER=999 ./gradlew assembleBetaDebug`) when you need it to.

Toolchain: Kotlin 2.5.0, AGP 9.5.3, Gradle 9.9.4, compileSdk/targetSdk 37
(`compileSdkMinor = 1`, i.e. platform 37.1), KSP 2.3.16 (its versioning is
decoupled from Kotlin's as of the 2.3.x line — no exact-match requirement
like older KSP). The Compose Compiler is configured via the
`org.jetbrains.kotlin.plugin.compose` Gradle plugin (required since Kotlin
2.0+; there's no `composeOptions.kotlinCompilerExtensionVersion` to set).
Kotlin support itself is built into AGP (no `org.jetbrains.kotlin.android`
plugin); its version is pinned by the `kotlin-gradle-plugin` classpath line
in the root `build.gradle.kts`, to keep equal to the compose plugin's.
Compose comes from the stable `androidx.compose:compose-bom:2026.12.00`
(material3 1.5.0). It needs material3 1.5.0 or newer: in 1.4.0
`MaterialExpressiveTheme` and `MotionScheme.expressive()`/`standard()` were
Kotlin-`internal` (verified by decompiling the jar), which is why releases
up to 1.13 used `compose-bom-alpha`; don't go back below 1.5.0. Robolectric is pinned to run its own SDK shadow at 35
(`app/src/test/resources/robolectric.properties`) rather than the real
targetSdk 37, because Robolectric's SDK-36+ shadows require Java 21 and
this project builds with Java 17.

**Screenshot tests** (`app/src/test/java/.../screenshots/`) render the main
screens under Robolectric and compare them with the reference images in
`app/src/test/screenshots/`; they run with the unit tests. After an
intentional visual change, re-record with
`./gradlew testStableDebugUnitTest --tests "*ScreenshotTest*" -Pscreenshots.record=true`
and commit the new images together with the change. On a failure the actual
image and a diff map are written to `app/build/screenshots/` (uploaded as
the `screenshot-diffs` artifact in CI).

## Architecture

**UI is 100% Jetpack Compose.** Every screen is an `Activity` (in
`com.calmotter.app`, flat package) that calls `setContent { }` with a
Composable from `com.calmotter.app.ui.screens`; there is no XML layout left
for app screens (`viewBinding = false`). The one exception is the home-screen
widget (`PauseWidgetProvider` / `PauseGlanceWidget`), built with **Jetpack
Glance**, not vanilla Compose — the `AppWidgetProviderInfo` XML
(`widget_pause_info.xml`) still points to a plain XML `initialLayout`
(`widget_pause.xml`), which is an Android platform requirement, not legacy
code; don't "clean it up".

`CalmOtterTheme` wraps content in `MaterialExpressiveTheme` (Material 3
Expressive — spring-based motion, expressive shapes/typography by default).
See the toolchain paragraph above for why that requires material3 1.5.0+,
and `specs/multi-theme-system/design.md` for which `MaterialTheme`
color roles are actually customized per palette — `surfaceVariant` and
`primaryContainer` are **not** (they silently fall back to M3's stock
default, ignoring the palette entirely); this has already
caused one real bug, see `specs/mascot-marks/design.md`.

**Every screen's root layout applies `Modifier.safeDrawingPadding()`.**
targetSdk 37 means edge-to-edge is enforced (unconditionally, cannot be
opted out of) on Android 15+ devices, and `BaseActivity` calls
`enableEdgeToEdge()` so older versions behave the same (since 1.7; Play
flagged the old `window.statusBarColor`) — without this modifier, content
renders under the status bar/notch/nav bar. Any new top-level screen
composable needs this modifier on its root too.

**What the user typed or picked survives Activity recreation.** Every
Activity is locked to portrait, but that is not enough: dark-mode, font-scale
and locale changes recreate it, and from targetSdk 36 large screens ignore
`screenOrientation`. Form fields, choices and "is this dialog open" flags use
`rememberSaveable` (in a composable) or `onSaveInstanceState` (for an
Activity field); state re-read from storage on resume stays `remember`.
Plaintext passwords are the one exception: they stay `remember`, because the
saved state is a Bundle outside our control. `StateRestorationTest` covers it.

**No DI framework, one hand-written container.** State-holding classes
(`SessionManager`, `PasswordManager`, `SessionHistoryManager`,
`AllowedAppsManager`, `PhraseManager`,
`WeeklyGoalManager`, `ScheduleManager`, `SlowExitManager`, and the Room
`CalmOtterDatabase`) have one instance per app, created lazily in
`AppGraph` (`AppGraph.kt`), which lives in `CalmOtterApplication`. Callers
keep using `ClassName.getInstance(context)`, which reads
`context.appGraph`. There are no static instances and no
`resetInstanceForTests()`: Robolectric creates a new Application for every
test, so every test starts clean on its own (`AppGraphIsolationTest`
checks it). To simulate "the app restarted" inside a test, construct a new
instance directly (`PasswordManager(context)`); constructors are
`internal`. A new state-holding class goes into `AppGraph` the same way.

**A page's primary action sits at the bottom, outside the scroll.** On a
full-page form (editor, setup), the main CTA ("Save", "Start"…) is pinned
to the bottom of the screen, full width, and the content above it scrolls
on its own — never a button that ends up somewhere mid-page depending on
how long the content is. Secondary/destructive actions don't share that
spot (ActionBar menu or a quieter text button). Dialogs keep the standard
M3 button row. Every page uses the same side margin, `PageMargin` (24dp,
in `CalmBackground.kt`), never a literal: bottom CTAs are full width inside
it, so they line up across pages; centered multi-line prose that should run
narrower adds `CenteredTextInset` on the text only.

**Pause logic lives outside the composables.** `BlockSessionController`
decides who can release whom and how a pause ends (password, NFC, natural
expiry, slow exit); `SessionManager` coordinates `PauseDnd` (Do Not
Disturb) and `SessionAlarms`; `AppScheduler.reconcile()` re-arms every
alarm and is called on app open, boot, and time/time-zone change; alarm
request codes live in `AlarmIds`. Choice pills use the shared `CalmPill`.

**Persistence is split by sensitivity:**
- `PasswordManager` — password hash only (PBKDF2-HMAC-SHA256, 120k
  iterations, random salt) in plain SharedPreferences whose every value is
  encrypted by `KeystoreCipher` (AES-256-GCM, key in Android Keystore). The
  plaintext password is never stored. Until 2026-10-16 this was
  `EncryptedSharedPreferences` (security-crypto, deprecated): `PasswordManager`
  migrates that file on first use, which is the only reason the dependency
  is still there.
- `CalmOtterDatabase` (Room, single entity `SessionRecord`) — session
  history, read by `SessionHistoryManager`. Uses `allowMainThreadQueries()`
  deliberately: the dataset is tiny and `SessionManager.endSession()` writes
  synchronously from a `BroadcastReceiver` with no coroutine scope available.
- Plain `SharedPreferences` — non-sensitive local state: selected theme
  (`ThemeManager`), last widget duration, allowed-apps whitelist.

**Core block/session flow** (see also README.md "How it works"):
`SessionManager.startSession()` sets DND (`NotificationManager.Policy`, calls
change depending on `Build.VERSION.SDK_INT`), schedules an inexact
`AlarmManager` auto-expiry (`SessionExpiryReceiver`), starts
`SessionForegroundService` (keeps the process/DND alive), and notifies the
Glance widget. `AppBlockerAccessibilityService` watches foreground-app
changes and launches `BlockOverlayActivity` for anything not on the allowlist
(`AllowedAppsManager`) while a session is active — the user's launcher
included, which is how the Home button is covered (Calm Otter is not the
Home app: that option, with its forward to the real launcher, was removed
on 2026-10-16). `MainActivity` shows the same `BlockScreen` when opened
during a session. `BootReceiver`
re-applies DND/alarm/service after reboot if a session was in progress.

**Theming has one source of truth for colors.** Each of the four palettes
(Sage, Still Water, Dusk Sand, Dawn Clay) is nine color roles named
`<palette>_<role>` in `values/colors.xml`, with the dark values under the same
names in `values-night/colors.xml`. Two things read them and nothing else
holds a copy: the XML window theme (`ThemeOverlay.CalmOtter.<Palette>` in
`values/themes.xml`, applied on top of a structural base by
`ThemeManager.applyTheme()` in `BaseActivity.onCreate()` *before*
`super.onCreate()`, needed for correct window chrome/ActionBar before Compose
renders), and `ui/theme/CalmOtterTheme.kt`, which builds the Compose
`ColorScheme` with `colorResource`. To change a color, edit it in
`colors.xml` (and `values-night/colors.xml`); there is nothing to mirror.
`CalmOtterPaletteTest` checks every palette is complete in both modes, that
text/CTA contrast is >= 4.5:1, and that no two palettes share a hue. A new
palette means: nine colors in each of the two files, an overlay in
`themes.xml`, an `AppTheme` entry, a `PaletteColors` entry, and a string.
Secondary text (subtitles, hints, section labels, unselected pills) uses
`MaterialTheme.colorScheme.muted(alpha)`, never `onSurface.copy(alpha = …)`:
it clamps the alpha so the text keeps 4.5:1 on every app background in
both modes (a plain 0.6 dropped to 3.4:1 in dark mode).

**Accessibility** is checked by `AccessibilityAuditTest` on the semantics
tree TalkBack reads (Google's Accessibility Test Framework does nothing
under Robolectric): every clickable element needs a name and a 48dp touch
area. Rows with a Switch are one `toggleable(role = Role.Switch)` element
with `Switch(onCheckedChange = null)`; choices expose `selected`; decorative
arrows (› inside the app, ↗ out of it) are hidden with `clearAndSetSemantics {}`; primary buttons
use `heightIn(min = 48.dp)` + `CtaPadding`, not a fixed height, so large
system text grows them instead of clipping the label.

## Specs

`specs/` holds spec-shaped documentation: one `requirements.md` +
`design.md` pair per feature area, describing what's already implemented
(as-built, not a to-do list). Read the relevant pair before making
non-trivial changes to that area — see `specs/README.md` for the index and
for the convention to follow when adding specs for new features.

## Conventions

- Comments and identifiers in the codebase are predominantly Italian
  (`values/strings.xml` is the Italian base locale; `values-en/` is English).
  Match existing language per-file rather than mixing.
- No external network calls, no analytics/telemetry — this is a hard
  constraint from CONTRIBUTING.md's contribution policy, not an oversight.
  The one intentional exception: Settings' "Info" section (see
  `specs/home-and-settings/design.md`) opens GitHub/license links in the
  device's browser via `ACTION_VIEW` — that's the user leaving the app
  through an explicit tap, not the app itself calling out or transmitting
  anything, so it doesn't conflict with this constraint.
- Durations inside a sentence are spelled out with `durationWords()`
  ("1 ora", "45 minuti", "1 ora e 30 minuti"); the short `durationPillLabel()`
  ("1 h", "45 min") is only for tight spots — duration pills, widget, Quick
  Settings tile — and stat figures keep "1h 30m".
- A clock time shown to the user always comes from `clockTime()`
  (`ClockTime.kt`): it follows the phone's 12/24-hour setting, not the
  language. Tests pin it with `useClock(context, 24)`.
- New UI strings need entries in both `values/strings.xml` and
  `values-en/strings.xml`; `values-en/` also doubles as the reference file
  translators copy for new locales (see CONTRIBUTING.md for the full i18n
  workflow).
