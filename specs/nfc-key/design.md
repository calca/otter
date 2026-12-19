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
