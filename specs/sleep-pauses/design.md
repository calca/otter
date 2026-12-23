# Sleep and Wake-up Pauses — Design

> **Status: Implemented** (2026-12-23).

## Model

They are `ScheduledPause`s with a `kind` (`PauseKind`: `CUSTOM`, `BEDTIME`,
`WAKE`), an 11th field in the stored line; older lines read as `CUSTOM`.
`ScheduleManager.sleepPause(kind)` returns the stored one or
`defaultSleepPause(kind)` (id 0, off); nothing is saved until the user
touches it. `BEDTIME` is an ordinary fixed-time schedule with another name.

For `WAKE`, `startMinuteOfDay` is the fallback and `drawnAt` the planned
start.

## Where it lives

A Settings row of its own and `SleepPausesActivity`, a subclass of
`ScheduledPausesActivity` (`sleepOnly`) that shows `SleepPausesScreen`:
saving, password rules and editor are shared. In 1.14.0-rc1 the two rows sat
at the top of Scheduled pauses, where nobody would look for them (user
feedback). The Scheduled pauses page and its count in Settings now cover
only the pauses the user created.

## Reading the alarm

`nextClockAlarm()` uses `AlarmManager.getNextAlarmClock()`: no permission,
but it returns **one** alarm, the next of any app. Seen on a real S25: a
device-management app had one at 23:32, hiding the 7:30 alarm until then.
So:

- only alarms whose `showIntent` was created by an alarm app
  (`alarmAppPackages()`) count;
- "Before sleep" is a fixed time, not "8 hours before the alarm": in the
  evening the morning alarm may not be visible yet. "On waking up" is safe
  as long as the other alarm goes off before the morning one.

`ACTION_NEXT_ALARM_CLOCK_CHANGED` (manifest, `BootReceiver`) re-arms the
wake pause, so it follows the alarm with the app closed.

## Edge cases in `nextWakeStart` / `ScheduleAlarms`

- **One minute later** (`WAKE_LEAD_MILLIS`): starting together with the
  alarm, `BlockOverlayActivity` could open over its page and cover "Stop".
  A minute later the page is already in front, and alarm apps are exempt
  (specs/app-blocking-and-home-lock/).
- **The alarm rings and Android moves to the next one** at that instant:
  recomputing would lose today's pause. `isWakeStartImminent()` keeps the
  planned start from the alarm until 15 minutes after it (inexact alarms).
- **Once a day**: on start the receiver sets `skipUntil` to the end of the
  day; otherwise a 6:30 alarm would be followed by the 7:00 fallback.
  "Skip the next one" uses the same end of day.
- **Snooze**: the pause starts after the first ring and is not postponed.

## Tests

`SleepPausesTest`; screenshots `sleep-pauses`, `wake-editor`,
`block-bedtime`; `AccessibilityAuditTest.wakeEditor`.
