# Closing Moment — Design

> **Status: Implemented** (2026-10-01).

## Key files

| File | Role |
|---|---|
| `SessionRecord.kt` | Two new columns: `mood` (`Int?`, 0 calm / 1 ordinary / 2 hard) and `note` (`String`, default `""`) |
| `CalmOtterDatabase.kt` | Version bump with `MIGRATION_3_4` (`ALTER TABLE sessions ADD COLUMN ...`), schema JSON exported, migration test extended |
| `SessionRecordDao.kt` | `updateReflection(id, mood, note)` |
| `ui/screens/ClosingMomentScreen.kt` (new) | The screen; root applies `safeDrawingPadding()` like every top-level screen |
| `MainActivity.kt` | After `onExpiredNaturally`, shows the closing moment instead of returning straight to Home |
| `HomeSummary.kt` | The "Pause ended at…" line becomes clickable when the pending summary has no reflection yet |
| `HistoryScreen.kt` / `SessionCsvExporter.kt` | Show and export the two fields |

## Which session it refers to

`endSession()` inserts the `SessionRecord` and today returns nothing. It
will return the inserted row id (Room `@Insert` returns `Long`), stored next
to the pending background summary (`KEY_PENDING_SUMMARY_*` in
`SessionManager`) so a pause that ended in the background can still be
answered from Home later. One pending reflection at a time is enough: a new
completed pause replaces the previous unanswered one.

## The screen

Same visual language as the release step and the Home pond: otter at
`OtterMarkSize`, the duration in the countdown style ("Un'ora di calma"),
three text chips ("Calma", "Normale", "Faticosa" / "Calm", "Ordinary",
"Hard"), a single-line `OutlinedTextField` capped at 30 characters (fits
one History line without ellipsis) and two actions: "Done" (filled CTA, enabled after a
chip or a note) and "Skip" (text button). No timer, no auto-dismiss.

## Shared migration

`closing-moment`, `slow-exit` and `together-activity` each add a column to
`SessionRecord`. If they are built in the same round, they share **one**
version bump and one migration (`MIGRATION_3_4`) instead of three. The app
is not distributed, but the migration is still written and tested: it is
cheap and keeps the history on the devices already in use.

## Decisioni prese

1. **Le tre risposte:** parole (Calma / Normale / Faticosa).
2. **Pause di gruppo:** sì, uguale.
3. **Nota:** 30 caratteri, una riga in Cronologia senza troncamenti.

## Buttons pinned to the bottom (UI review)

"Skip" and "Done" sat mid-page under the note field, with half the page
empty below. The question, the mood pills and the note are now centred in
the space above, and the two buttons pinned to the bottom (CTA rule in
CLAUDE.md), as in the Time together lobby.

## Share this pause

A bare link "Share this pause ›" under the note field opens Android's share
menu (`Share.pause`) with "1 h of calm, away from the phone. With Calm
Otter 🦦 <Play Store link>". Neutral wording (no "I took…", which in Italian
would be gendered); no streaks or comparisons. Nothing leaves the app
unless the user picks a target.

## Invite to review

`ReviewPrompt.shouldAsk` checks three things: the flag `review_prompt_shown`
(prefs `calm_otter_ui`) is unset, at least three `SessionRecord`s have
`endReason = natural`, and the installer (`getInstallSourceInfo`) is the
Play Store. `ClosingMomentActivity` calls it after Done or Skip; if true it
sets the flag and shows `ReviewInviteDialog` instead of finishing. "Leave a
review" opens the listing with `ReviewPrompt.openPlayStoreListing`, the same
helper as "Rate Calm Otter" in Info and support (Play Store app, web page as
fallback). No Play In-App Review API: it would mean a Google Play Services
dependency, against the no-network rule; a plain `market://` link is the
user leaving the app by an explicit tap.
