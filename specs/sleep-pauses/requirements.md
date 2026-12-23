# Sleep and Wake-up Pauses — Requirements

> **Status: Implemented** (2026-12-23).

## Context

The phone is used the most, and the least on purpose, right before sleep
and right after the alarm. Asked by the user: read the alarms, or offer a
pre-sleep and a post-alarm mode. The two pauses must be distinguishable
from the others.

## User Story 1: Two ready-made pauses

As the phone's user, I want a pause before sleep and one on waking up
without building them myself.

### Acceptance Criteria

1. Settings SHALL have a "Sleep and wake-up" row, first under "Automatic",
   showing how many of the two are on. It opens a page with two fixed rows, both off at first: "Before
   sleep" (22:30, 1 hour, every day) and "On waking up" (30 minutes, every
   day, fallback 7:00).
2. There SHALL be one of each: they can be edited and switched off, not
   deleted or duplicated.
3. Password protection, allowed-apps profile and "Skip the next one" SHALL
   work as for any scheduled pause. "Surprise" is not offered.

## User Story 2: Following the alarm

### Acceptance Criteria

1. WHEN the next alarm set by an alarm app falls between 4:00 and 12:00 on
   a chosen day THEN "On waking up" SHALL start one minute after it.
2. WHEN that alarm is moved or removed THEN the start SHALL move with it,
   without opening the app.
3. On a chosen day with no such alarm the pause SHALL start at the fallback
   time.
4. It SHALL start at most once a day.
5. WHEN it is protected by password THEN it SHALL always start at the
   fallback time: moving the alarm would be a way to dodge the pact.
6. The pause SHALL never cover the ringing alarm's page.
7. "On waking up" SHALL give no heads-up: it would arrive during sleep.

## User Story 3: Telling them apart

### Acceptance Criteria

1. During the pause, the status label SHALL read "Before sleep" with a moon,
   or "Good morning" with a sun; same name and icon in the ongoing
   notification, and a welcome of their own on arrival.
2. History SHALL show the icon and the name on these pauses.
3. Theme colors SHALL NOT change.

## Out of scope

- Blocking the whole night: the phone may be needed.
- "Before sleep" computed from the alarm (see design.md).
