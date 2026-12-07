# Floating Bubble — Requirements

> **Status: Implemented** (release 1.1; proposed 2026-11-07). Not built yet. Origin: issue #4.

## Context

During a pause the app is mostly invisible, and before a pause starts
(scheduled, surprise, group) the user may be deep in another app with no
hint that it is about to begin. A small floating bubble over other apps
would show the pause state at a glance. Two use cases, from the issue:
**during an active session** and **when one is about to start**.

## User Story 1: Bubble during an active pause

As the phone's user, I want a small bubble while a pause is running, so I
can see it is on and how long is left when only some apps are blocked.

### Acceptance Criteria

1. WHEN a pause is active THEN the system SHALL show a bubble with the
   remaining time over any app except Calm Otter itself. As built, the mode
   is not checked: with "only these" (allowlist) the bubble simply shows
   over the few allowed apps, since everything else is covered by the
   block screen. (The proposal limited it to "all except these".)
2. Tapping the bubble SHALL open the block screen; it SHALL NOT end or
   loosen the pause and SHALL NOT ask for the password.
3. THE bubble SHALL disappear when the pause ends, for any reason.
4. THE bubble SHALL be draggable and remember its edge/position.

## User Story 2: Bubble before a pause starts

As the phone's user, I want a heads-up that a pause is about to begin, so
it does not catch me in the middle of something.

### Acceptance Criteria

1. WHEN a scheduled or surprise pause is due in the next minutes THEN the
   system SHALL show the bubble with a countdown. The lead time is fixed
   (proposal: 5 minutes), not configurable in the first version.
2. WHEN the pause starts THEN the bubble SHALL turn into the active-pause
   bubble (Story 1) or disappear, depending on the mode.
3. WHEN the user cancels or skips the upcoming pause THEN the bubble SHALL
   disappear.

## Settings and permission

1. THE bubble SHALL be off by default; a switch in Settings turns it on.
2. THE app SHALL NOT need a new permission: the bubble uses the
   accessibility service already required (see design).
3. THE bubble SHALL honour "remove animations" and expose a name and a
   48 dp touch area for TalkBack.
4. The bubble is a courtesy, not part of the lock: it SHALL NOT be described
   as making the lock stronger.

## Out of scope

- A separate behaviour for group pauses: as built, anyone in a pause sees
  the bubble the same way, guests included, if they turned it on.
- Controls on the bubble (pause, extend, unlock).
