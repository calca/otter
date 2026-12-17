# Closing Moment — Requirements

> **Status: Implemented** (2026-10-01).

## Context

When a pause ends today the user gets "Pause ended at 09:31" on Home and
nothing else. The time just spent away from the phone passes without a
trace of what it was *for*. A short, optional closing moment gives it
meaning without turning it into a score.

## User Story 1: A gentle question at the end

As the phone's user, when a pause completes, I want a quiet moment that asks
how it went, so the time feels like something I did, not something I lost.

### Acceptance Criteria

1. WHEN a pause completes naturally AND the app is on screen THEN the
   system SHALL show the closing moment before Home: the otter, the
   duration ("An hour of calm"), and the question "How was it?".
2. WHEN a pause completed while the app was not on screen THEN the Home
   summary ("Pause ended at 09:31") SHALL become tappable and open the same
   closing moment for that pause.
3. The closing moment SHALL offer three answers in words — calm,
   ordinary, hard — plus an optional note ("What did you do?", up to 30
   characters, so it always fits one line in History). The note field
   SHALL appear only once an answer is picked (or while it already has
   text): at first the page shows just the three answers.
4. The closing moment SHALL appear after shared pauses too, the same way.
5. The system SHALL let the user skip the closing moment with one tap,
   and SHALL NOT ask again for that pause. There SHALL be a single button
   at the bottom: "Skip" (tinted) until something is answered, "Done"
   (filled) after. Until 2026-10-16 the note, "Skip" and a disabled "Done"
   were all on screen from the start (reported: too rich).
6. WHEN a pause is ended early (password, NFC release, slow exit) THEN the
   system SHALL NOT show the closing moment: it is a reward for a pause
   kept, never a reproach for one cut short.
7. The closing moment SHALL never show streaks, goals or comparisons.

## User Story 2: Seeing it later

As the phone's user, I want my answers in History, so I can notice what
makes a pause good.

### Acceptance Criteria

1. WHEN a session has an answer or a note THEN its History row SHALL show
   them under the outcome line.
2. WHEN History is exported to CSV THEN the answer and note SHALL be
   included as two columns.
3. WHEN a session has neither THEN its History row SHALL look exactly as
   today.

## User Story 3: Invite to review (since 1.9)

As the developer, I want people who have used the app for a while to be
asked, once, for a review on Google Play, because a listing with no ratings
converts poorly (5–8% of visitors in December 2026).

### Acceptance Criteria

1. WHEN the closing moment of the third pause that ended naturally is
   answered or skipped AND the app was installed from the Play Store THEN a
   dialog SHALL ask for a review, with "Leave a review" and "Not now".
2. The dialog SHALL appear at most once per install, whatever the answer.
3. The dialog SHALL NOT depend on the mood picked (no review gating).
4. WHEN the app comes from F-Droid, GitHub or a sideload THEN it SHALL NOT
   appear.

## Out of scope

- Statistics on moods ("you're calmer on Sundays"). Possibly later; not
  needed for the moment itself.
- Free-form journaling beyond one line.
