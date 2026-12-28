# Waves — Requirements

> **Status: Implemented** (2026-12-28).

## Context

Focus cycles (issue #10): some calm, a few free minutes, and again. In the
app they are called "Waves" ("Onde"); "Pomodoro" and "focus" are words for
the store listing only.

## User Story 1: Choosing a round

### Acceptance Criteria

1. "Waves" SHALL be a mode of the bar at the bottom of Home (see
   specs/home-and-settings, "The mode bar"). Not a pill among the durations
   (1.15.0-rc1) nor a second button next to "Time together" (rc2): both
   tried and dropped.
2. WHEN it is chosen THEN the hint SHALL say what tapping Otter starts ("4
   waves of 25 minutes") and a line below SHALL open a sheet with: each wave
   (15, 25, 50 minutes), free minutes (5, 10), how many waves (2 to 6), the
   total calm and the finishing time. Default: 4 × 25 with 5 free; the last
   choice is remembered.
3. IF "Alarms & reminders" is not allowed THEN the sheet SHALL say that a
   wave may start late, with the way to allow it. No new permission.

## User Story 2: The round

### Acceptance Criteria

1. A wave SHALL be an ordinary pause: same block, Do Not Disturb, profile,
   sound and ways out. The label reads "Wave 2 of 4", with dots.
2. Between two waves the phone SHALL be really free: no block, Do Not
   Disturb restored. Calm Otter shows "Ashore": minutes left, when the next
   wave starts, "Start now" and "Stop here".
3. The next wave SHALL start by itself. Notifications (only with the app not
   on screen): wave finished with "Start now", one minute before, finished.
4. Leaving a wave early SHALL end the whole round.
5. "Stop here" SHALL ask for the password (or the pebble) when there is one,
   otherwise waiting for the free minutes would dodge the pact. Without a
   password one tap is enough.
6. WHEN another pause starts ashore (scheduled, together…) THEN it SHALL win
   and the round SHALL end with the waves done.

## User Story 3: Afterwards

### Acceptance Criteria

1. History SHALL have one row per round, "2 waves out of 4", counting only
   the calm minutes. The CSV has a "Onde" column ("2/4").
2. The closing moment SHALL come once, only after the last wave.

## Out of scope

- A longer break after some waves; waves together; waves from the widget,
  the Quick Settings tile or a schedule.
