# Otter Daily Hint — Design

## Rules

`OtterHint.pick(context, history, hasSchedules, today, zone)` returns the
`Hint` to show (text, `opensSchedules`, `daily`) or null:

1. empty history and no `otter_hint_done` → the first-pause hint;
2. no `otter_modes_hint_done` → the modes hint (set by the bubble's
   `onShown`, or by choosing Waves or Together);
3. switch off (`otter_daily_hint_enabled`, default true) → null;
4. already picked today (`otter_daily_hint_last_day` = today's epoch day)
   → null;
5. a `SessionRecord` started today → null;
6. otherwise it saves today and returns, if `!hasSchedules` and
   `random.nextInt(4) == 0`, `otter_hint_schedules` with
   `opensSchedules = true`; else a random item of `otter_daily_phrases`.

`random` is an `internal var` so tests can fix it, like
`CalmCountdown.random`.

## Home

`MainScreen` picks once per composition (`otterHintPicked`), not at every
`resumeSignal`: returning from Settings must not consume another day or
swap the phrase. During a session the hint is cleared. `OtterHintBubble`
takes the text, an `onTap` and an optional `autoHideMillis` (8 s for the
daily one); it fades in 1.5 s after the first frame of Home is drawn (`withFrameNanos`), not after composition, and keeps the last text during
the fade-out. The text is centered and at most 260dp wide, so the longer
phrases wrap instead of reaching the edges. A tap on the first-pause hint
marks it done; on the schedules one it calls `onScheduledPauses`
(`MainActivity` opens `ScheduledPausesActivity`).

## Look

A speech bubble, not a solid block: body and tail are one path
(`BubbleShape`, rounded tail), light `surface` with a 3dp shadow in light
mode, `primary` at 22% over the background in dark mode (a white bubble
would be a bright patch), 1dp `primary` 12% border, `primary` text,
centered. No icon: a sprig before the text was tried and removed — the tail
already says who is speaking, and it pushed the text into an "icon +
paragraph" block. It enters with a slow
fade only (900 ms; a spring scale-in from the tail was tried and made it
pop) and floats with the otter (same `otterFloatOffset`, read in the draw
phase). Chosen over the old solid `primary` block among four renders.

## Settings

One `SettingsSwitchRow` at the end of the Automatic card, with
`OtterTapMark` as icon.

## Tests

`OtterHintTest` (first hint, once a day, not after a pause today, switch,
schedules phrase only without schedules), screenshots `home-daily-hint`,
`home-daily-hint-schedules` and `home-modes-hint` (Home captured at 3 s, after the fade-in).
