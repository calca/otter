# NFC Key ("Sassolino") — Design

| File | Role |
|---|---|
| `NfcKeyManager.kt` | In `AppGraph`. `pair(tagId)`, `matches(tagId)`, `hasKey()`, `remove()`. Plain SharedPreferences `calm_otter_nfc_key`: a random 16-byte salt and `SHA-256(salt ‖ tagId)`, both Base64. An empty ID is refused. |
| `nfc/NfcTagReader.kt` | `enableReaderMode` with NFC-A/B/F/V and `SKIP_NDEF_CHECK`: only `Tag.getId()` is needed. `isSupported` / `isEnabled` helpers. |
| `nfc/GroupPauseNfcReader.kt` | `readMarker(tag)` moved to the companion, so the pause screen can try a phone marker on the same tag callback. |
| `BlockSessionController.kt` | `canUseNfcKey` (NFC + a key, read once) and `unlockWithKey(tagId): Boolean?` — null if it isn't the key, otherwise ends with `EndReason.NFC_KEY` and returns `canReleaseOthers`, like `unlockWithPassword()`. |
| `ui/screens/BlockScreen.kt` | One `NfcTagReader` while the screen is shown if there's a key, or while the unlock dialog is open for a group release. On the Binder thread only the I/O (the ID, and the marker if a release is possible); decisions on the main thread. Unknown tag with a key → toast. |
| `ui/screens/NfcKeyDialog.kt` | Pair / change / remove. Polls `isEnabled` once a second while waiting, so returning from the NFC settings starts reading. |
| `ui/screens/SettingsScreen.kt` | "Pebble" row (stone icon `ic_nfc_key`) after the slow exit, behind `PasswordVerifyDialog`. |
| `HistoryScreen.kt`, `SessionCsvExporter.kt` | Label "Ended with your pebble" / CSV "sassolino". |

## Why these choices

- **Tag ID, not NDEF content.** Every tag has an ID and reading it needs no
  write step; many cheap tags can't be written by the app. Some phones and
  bank cards use a random ID at every tap: paired as a key, they simply
  won't match next time (the dialog's "Change pebble" is the fix). Another
  Calm Otter phone (HCE) also has a random ID, so it can't be paired by
  mistake as a lasting key.
- **Always listening on the pause screen.** The point is "go and get it":
  opening a dialog first would add a step for nothing. Reader mode only runs
  while the pause screen is in the foreground.
- **Behind the password.** Whoever holds the password also decides about
  the key: otherwise pairing a tag would bypass the pact.
- **An extra way out, never the only one.** Slow exit and emergency exit
  stay, as everywhere in the app: the lock is soft on purpose.

## Tests

`NfcKeyManagerTest` (pair/match, empty ID, survives a restart, raw ID
never stored), `BlockSessionControllerTest` (key ends with `nfc_key`, other
tag or no key/NFC does nothing, host is offered the release).

## After the first real use (2026-12-20, 1.13)

Tried on a phone, two complaints: the exit was too abrupt, and nothing on
the pause page said the pebble could be used.

- **A closing moment.** A matching tag sets `pebbleClosing`: a confirm
  haptic, the ring dissolves like a natural end (`RingReleaseBurst`, 700ms),
  the time line reads "Chiusa con il sassolino" (`nfc_key_closed`), and
  "Unlock" is hidden; after a further 900ms the screen leaves through
  `exitAfterEarlyEnd` as before (so a group host still gets the release
  step). The session is already ended when the moment starts: it only
  delays leaving the screen. The countdown's `LaunchedEffect` returns early
  while `pebbleClosing`, so it can't race the moment with
  `onExpiredImmediately`. Plain `remember`, not saveable: if the Activity
  is recreated mid-moment the screen simply sees the session ended and
  leaves.
- **A hint on the pause page.** With a pebble paired (and no slow exit
  running) the top of the page, where Home has its header, shows the pebble
  icon and "Avvicina il sassolino per chiudere" (`nfc_key_pause_hint`).
  `BlockScreen` passes `headerHeight = HomeHeaderHeight` only then; the
  otter doesn't move, because the gap above the slot already subtracts the
  header. No tinted pill around it: a pill reads as a button. Golden:
  `block-pebble-sage-{light,dark}`.
- **In the unlock dialog, a row among the ways out.** It used to be a
  message above the password ("…oppure avvicina il tuo sassolino"), read
  before the choice its "or" referred to; reported as confusing. Now
  `PasswordVerifyDialog(pebble = true)` adds a first row to "Other ways
  out": pebble icon, "Il sassolino", "Avvicinalo al telefono: la pausa si
  chiude subito." It has no click (`WayOutRow(onClick = null)`, merged
  semantics) and its title is `onSurface`, not tinted, so it doesn't read
  as a button. `nfc_key_unlock_hint` is gone. Golden:
  `unlock-dialog-pebble-sage-{light,dark}`.
