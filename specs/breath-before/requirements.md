# A Breath Before — Requirements

> **Status: Implemented** (2026-12-09, rc-1.5).

## Context

Today Calm Otter is either all or nothing: during a pause almost every app
is blocked, outside a pause nothing happens. Most of the reaching for the
phone happens in between: the thumb opens Instagram before the head has
decided to. The apps that do best in this space (one sec, ScreenZen, Opal's
delay) all work there, with a short wait before opening an app the person
chose themselves.

"A breath before" is that, in Calm Otter's voice. When an app the person
picked is opened outside a pause, the otter covers it for one breath. Then
the person picks: open it anyway, let it go, or take a 10-minute pause.
It slows the gesture down but never blocks it. "Open" is always there.

## User Story 1: Choose the apps

As the phone's user, I want to pick the few apps I open without thinking,
so the breath only comes where it helps.

### Acceptance Criteria

1. Settings → "Automatic" SHALL have a **"A breath before"** row, off by
   default. It opens a page with an on/off switch, the list of apps, and
   the "How long before it asks again" choice.
2. The list of apps SHALL use the same app picker as the allowed-apps
   profiles (installed apps with a launcher icon, searchable). The
   following SHALL NOT be offered: Calm Otter itself, the Phone app, the
   launcher, and Settings.
3. WHEN the switch is on and no app is chosen THEN nothing SHALL happen,
   and the row's subtitle SHALL say "No app chosen".
4. "How long before it asks again" SHALL offer 5, 10, 30 minutes (default
   10). This is the grace after "Open" (Story 3).
5. The page SHALL work without a password: this is a nudge the person
   gives themselves, not a pact (see design.md, "Decisioni aperte" 2).
6. WHEN Accessibility is off THEN the page SHALL say that the feature
   needs it, with the same button to turn it on as the pause has.

## User Story 2: One breath when I open the app

As the phone's user, I want a short pause between the tap and the feed,
so I notice what I'm doing before I'm already doing it.

### Acceptance Criteria

1. WHEN a chosen app becomes the full-screen app in front, AND no pause
   is active, AND the app is not in its grace time, THEN the system SHALL
   cover it at once with the "breath" screen.
2. The screen SHALL show the otter and the breathing ring of the
   10-minute pause, running for **one breath** (4 s in, 6 s out). It
   SHALL show the words "Breathe in" / "Breathe out" as the ring moves,
   and one line: "Instagram, opened 4 times today." The count is the
   number of times that app was opened today, this one included, whatever
   the rule (changed 2026-12-14: it used to count the breaths shown, and
   with free opens it said "the first time" after several opens).
3. "Let it go" SHALL be visible from the first second (changed after the
   first test on a phone: with nothing on screen for 10 seconds, the screen
   felt like a trap). The other two choices SHALL appear only when the
   breath is over, as full-width outlined buttons above the CTA. Until then, in their place, one line SHALL say what
   comes next: "After the breath you can open Instagram, if you want." The
   choices SHALL be full width, and SHALL be:
   - **"Let it go"**: the primary action. It goes to the Home screen.
   - **"Open Instagram"**: a quieter text button. It closes the screen
     and leaves the app where it was.
   - **"Pause for 10 minutes"**: a quieter text button. It starts the
     breathing pause, exactly as the widget's 10-minute pebble does.
4. Back SHALL do the same as "Let it go".
5. WHEN the system has animations turned off THEN the ring SHALL stay
   still, and the choices SHALL still wait the 10 seconds, with a plain
   "Take a breath" line instead of in/out.
6. The screen SHALL count, but it SHALL NOT judge. There SHALL be no
   red, no "too much", no streak, and no comparison with yesterday.

## User Story 3: Not every time

As the phone's user, I don't want to breathe again every time I come
back to an app I just decided to open.

### Acceptance Criteria

1. WHEN the person picks "Open" THEN that app SHALL NOT show the breath
   again for the chosen grace time (default 10 minutes), counted from the
   tap.
2. Coming back to the same app without leaving it SHALL NOT count as an
   opening. This covers the screen turned off and on, the keyboard, the
   notification shade, a popup, and a call over it. Only a change of the
   full-screen app SHALL count.
3. WHEN the person goes from one chosen app to another THEN the second
   SHALL show its own breath, unless it is in its own grace time.
4. "Let it go" and "Pause for 10 minutes" SHALL NOT start a grace time.
5. The grace times and the counts SHALL reset at midnight.

## User Story 3b: A free allowance first (added 2026-12-09, rc-1.5)

As the phone's user, I want a chosen app to be free for a few opens or a
few minutes each day before the first breath, so the breath only comes
when I'm past what I consider fine.

### Acceptance Criteria

1. The settings page SHALL offer one rule at a time: "Right away" (the
   default, as before), "A few opens" (1, 3 or 5; default 3) or "A few
   minutes" (5, 15 or 30; default 15).
2. The allowance SHALL be per app: each chosen app has its own opens or
   minutes. It SHALL reset at midnight.
3. With "A few opens", the first N openings of the day SHALL show no
   breath; the breath SHALL show from opening N+1. An opening is the same
   event as in User Story 3 (a change of the full-screen app).
4. With "A few minutes", time SHALL count only while the chosen app is the
   full-screen app with the screen on and no pause running. The breath
   SHALL show at the first opening after the minutes are used up. It
   SHALL NOT interrupt the app while it is in use (decided 2026-12-09).
5. Once the allowance is over, the grace time after "Open" SHALL still
   apply.

## User Story 4: Pauses come first

### Acceptance Criteria

1. During a pause, the breath screen SHALL NOT appear: the pause's own
   rules decide (blocked or allowed).
2. A chosen app that is allowed in the current pause SHALL open with no
   breath during that pause.
3. WHEN a pause starts while the breath screen is showing THEN the
   breath screen SHALL close, and the pause's block SHALL take over if
   the app is not allowed.
4. A pause started from "Pause for 10 minutes" SHALL count in History
   like any other breathing pause. During the pause, its status label SHALL
   say "Instead of an app", with a welcome line ("You chose the pause. Ten
   minutes, just for you."). In History, its row SHALL say "Instead of an
   app". The app itself SHALL never be named, neither during the pause
   nor in History (decided 2026-12-09).

## Privacy

1. What is saved per app SHALL be only, for the chosen apps: today's
   date, today's openings, and the end of the grace time; with "A few
   minutes", today's time in the app (nothing of it under the other
   rules). Nothing SHALL be saved for apps that were not chosen, and no
   per-app data about the days before.
2. The per-app counts SHALL stay on the phone and SHALL NOT be shown in
   History, exported, or included in the shared week.
2b. Each breath SHALL be recorded for History (added 2026-12-14, asked by
   the user): when it happened and how it ended ("let it go", "opened the
   app", "a pause"), **never which app**. Leaving the breath screen
   without a choice (Home, another app) counts as "let it go". The rows
   SHALL appear in History's list of pauses, by time; they SHALL NOT count
   in the Overview, streaks, goals or the shared week, and SHALL NOT be
   exported. "Clear history" SHALL clear them too.
3. `docs/privacy-policy.md`, the Accessibility disclosure and the Play
   declaration (`docs/store/declarations.md`) SHALL say that the service
   also serves this feature.

## Out of scope

- Daily time limits per app (issue #6).
- Blocking websites inside a browser (issue #8).
- A wait that grows with each opening. One breath, always the same.
- Any statistics screen about app use.
