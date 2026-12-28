# Specs

This directory documents Calm Otter's features as **specifications** — the
convention this project uses for spec-driven development.

## What's here now

The subdirectories below are **as-built specs**: they describe features
already implemented, written after the fact to give a spec-shaped baseline
for the current app. They are not aspirational and not a to-do list —
everything described is live in `main` today.

- [`onboarding-and-password/`](onboarding-and-password/requirements.md) — first-run wizard, password hashing, rate-limited verification
- [`pause-session-core/`](pause-session-core/requirements.md) — session lifecycle, DND, alarm-based expiry, foreground notification, boot restore
- [`app-blocking-and-home-lock/`](app-blocking-and-home-lock/requirements.md) — accessibility-service blocking, allowed-apps whitelist, Home-button interception
- [`session-history-and-stats/`](session-history-and-stats/requirements.md) — Room-backed history, streaks, weekly goal, CSV export
- [`multi-theme-system/`](multi-theme-system/requirements.md) — four-palette theming, one color source read by the XML window theme and Compose
- [`home-screen-widget/`](home-screen-widget/requirements.md) — the Glance 1×1 widget
- [`mascot-marks/`](mascot-marks/requirements.md) — the app icon and the two in-app otter illustrations
- [`home-and-settings/`](home-and-settings/requirements.md) — the calm-Home / Settings split
- [`group-pause/`](group-pause/requirements.md) — synchronized multi-device pause: QR/manual code (Phase 1) plus a live Bluetooth lobby with NFC tap-to-connect (Phase 2)
- [`quick-settings-tile/`](quick-settings-tile/requirements.md) — the "Calm Otter" tile in the notification shade
- [`breathing-pause/`](breathing-pause/requirements.md) — the 10-minute pause with a breathing ring, and the single remembered duration
- [`together-activity/`](together-activity/requirements.md) — the host proposes something to do together; it travels with the pause
- [`closing-moment/`](closing-moment/requirements.md) — "How was it?" after a completed pause, saved in History
- [`slow-exit/`](slow-exit/requirements.md) — on by default: end a pause without the password after a 10-minute wait; always, an emergency exit that ends it at once
- [`pause-origin/`](pause-origin/requirements.md) — a pause that started by itself says why: label, notification title, a welcome on arrival
- [`otter-daily-hint/`](otter-daily-hint/requirements.md) — once a day, a random invitation in the bubble over the otter; can point to scheduled pauses
- [`together-history/`](together-history/requirements.md) — time spent with each companion, and a "Together" filter
- [`scheduled-pauses/`](scheduled-pauses/requirements.md) — recurring pauses that start by themselves; loosening needs the password
- [`allowed-app-profiles/`](allowed-app-profiles/requirements.md) — named allowed-apps lists, chosen per pause
- [`weekly-summary/`](weekly-summary/requirements.md) — one quiet note on Sunday evening
- [`history-by-month/`](history-by-month/requirements.md) — History grouped by month, older months on request
- [`nfc-quick-together/`](nfc-quick-together/requirements.md) — "One tap": one tap by one person starts a pause together, the recipe carried over NFC, no Bluetooth
- [`sleep-pauses/`](sleep-pauses/requirements.md) — two fixed pauses, "Before sleep" at a chosen time and "On waking up" a minute after the morning alarm, with their own name, icon and welcome
- [`waves/`](waves/requirements.md) — "Waves": a round of short pauses with a few free minutes in between, chosen in Home, one row in History
- [`surprise-pauses/`](surprise-pauses/requirements.md) — a scheduled pause that starts at a random moment inside a window
- [`usage-pause/`](usage-pause/requirements.md) — a pause that starts by itself after a stretch of continuous use
- [`breath-before/`](breath-before/requirements.md) — outside a pause, opening an app the person picked shows one breath first, then "Let it go" / "Open" / "Pause for 10 minutes"; off by default, no new permission
- [`nfc-key/`](nfc-key/requirements.md) — the "pebble": any NFC tag paired as the pause key: hold it to the pause screen to end early; password, wait and emergency stay

Each feature has:
- `requirements.md` — user stories with EARS-style acceptance criteria (WHEN/THE SYSTEM SHALL), matching current behavior
- `design.md` — the technical shape: key files/classes, data flow, and any non-obvious constraints

## Proposed (not built yet)

- [`relax-sound/`](relax-sound/requirements.md) — a soft generated sound under the pause (rain, waves, noise, drone); **Status: Proposed**.
- [`floating-bubble/`](floating-bubble/requirements.md) — a small bubble over other apps during a pause and before one starts (issue #4), off by default.
- [`week-share/`](week-share/requirements.md) — share the week as an image (three cards: rhythm, milestone, phrase) from History and the Sunday note; numbers only, no performance tone.

New proposals are written before the code and
marked **Status: Proposed** at the top of each file, with "Decisioni
aperte" at the end of `design.md`; when a feature ships its pair is marked
**Implemented** and moves to the list above.

## Convention for new features

For anything new that touches multiple files or needs an architectural
decision, use `/feature-dev` (see CLAUDE.md) — it runs a 7-phase guided
workflow (discovery → codebase exploration → clarifying questions →
architecture options → implementation → review → summary) and pauses for
your input at the key decision points.

`/feature-dev` itself is conversational and doesn't write spec files to
disk. If you want the resulting requirements/design captured here for future
reference (e.g. before a large or security-sensitive change), ask for a new
`specs/<feature-slug>/requirements.md` + `design.md` pair in the same shape
as the existing ones once the phase-3/phase-4 discussion has settled.

## What this is not

Not a replacement for `design.md` at the repo root — that file is a Stitch
design-token reference (colors, typography, spacing) for a UI redesign
exploration, unrelated to feature specs.
