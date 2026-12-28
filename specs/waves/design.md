# Waves — Design

> **Status: Implemented** (2026-12-28).

## A layer above SessionManager

Each wave is a `SessionManager` session with origin `WAVES` and
`originDetail = wave * 100 + count` (`waveDetail()`). `WaveManager` holds
only what ties them together, in its own preferences: plan, current wave,
end of the free minutes, profile, id of the History row. Ashore there is no
active session, so everything that asks `isSessionActive()` already behaves
as "the phone is free".

`endSession()` asks `recordWave()` instead of writing a row, and calls
`afterWave()` at the very end, once Do Not Disturb is restored (otherwise
the notification would be silenced). Only the last completed wave sets the
pending reflection and the background summary.

The row is written at the first wave and updated at each one
(`SessionRecord.waves` / `wavesDone`, database version 7), so a phone that
dies halfway keeps what was done. `recordWave()` does nothing when already
ashore: the alarm and the block screen both report the same expiry.

## Time

- Free minutes run from the wave's planned end, so the round finishes at the
  time shown in the sheet. If the end is noticed more than a minute late
  they run from now, and stay whole.
- Wave expiry, heads-up and restart use exact alarms when allowed
  (`ScheduleAlarms.set`).
- More than 15 minutes late (`STALE_MILLIS`, phone off) the round ends: a
  wave starting by surprise an hour later is worse than a lost one. Below
  that, `AppScheduler.reconcile()` catches up when the app opens.

## Edge cases

- **Clock moved back**: `reconcile()` caps the free minutes at the chosen
  ones.
- **Slow exit requested, wave ends first**: the round ends; the person had
  asked to leave.
- **Block screen left open behind across two waves**: it reads its state
  once, so both hosts key it on the session's end time.
- **Widget and tile ashore** open the "Ashore" screen instead of starting a
  pause, which would end the round without the password. The usage pause
  waits, as during a pause.
- A scheduled pause during the free minutes ends the round: a known, soft
  way around "Stop here", at the price of another pause.

## Tests

`WaveManagerTest`; screenshots `home-waves`, `waves-chooser`, `block-wave`,
`ashore`, `closing-waves`, `history-waves`; `AccessibilityAuditTest`.
