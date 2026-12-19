# NFC Key ("Sassolino" / "Pebble") — Requirements

> **Status: Implemented** (2026-12-19, rc-1.14, issue #9). Tried by the
> user on a real phone with a tag (1.12.0-rc2): works.

## Context

Brick and Unpluq sell a physical object that ends a phone pause: the
friction is walking to where you left it. Calm Otter already reads NFC
(group release, "One tap"). Any NFC tag (a 1-euro sticker, a transit card,
a keyring) can play the same part, with no account and no internet. It
fits "a pact, not a cage": the key can stay in the hall, in a drawer, or
with someone you trust.

## Name

In the UI the key is the **sassolino** (EN "pebble", ZH 小石子): sea otters
keep a favourite stone with them. "Chiave NFC" was too technical (the
user, 2026-12-19). The code keeps `NfcKey*` names; the dialog says once
that the pebble is an NFC tag.

## User Story 1: Pairing a key

As the phone's user, I want to pair an NFC tag of my own as the pause key,
so that ending a pause early means going to get it.

### Acceptance Criteria

1. WHEN the phone has NFC THEN Settings → "During a pause" SHALL show an
   "Pebble" row with "None" or "Paired"; WHEN it has no NFC the row SHALL
   NOT appear.
2. WHEN the row is tapped THEN THE SYSTEM SHALL ask for the password if one
   is set (as for the slow exit), then open the key dialog.
3. WHEN no key is paired THEN the dialog SHALL explain the key in one
   paragraph (what tag, leave it elsewhere, the password, the wait and the
   emergency exit stay), and wait for a tag; the first tag read SHALL
   become the key, with a "Pebble paired" toast.
4. WHEN NFC is off THEN the dialog SHALL say so and offer to open the
   system NFC settings; reading SHALL start by itself once NFC is on.
5. WHEN the tag has no ID THEN THE SYSTEM SHALL say so and keep waiting.
6. WHEN a key is paired THEN the dialog SHALL say how to use it and offer
   "Change pebble" (waits for a new tag) and "Remove".
7. THE SYSTEM SHALL store only a salted SHA-256 of the tag ID, never the ID.

## User Story 2: Ending a pause with the key

As the phone's user in a pause, I want to hold the key to the phone and
have the pause end, without typing anything.

### Acceptance Criteria

1. WHILE the pause screen is shown AND a key is paired AND the phone has
   NFC THEN THE SYSTEM SHALL listen for tags, with no dialog to open first.
2. WHEN the paired tag is read THEN the pause SHALL end early, recorded as
   "Ended with your pebble" in History (`endReason = nfc_key`, CSV "sassolino");
   a host SHALL be offered to release the others, as with the password.
3. WHEN another tag is read THEN the pause SHALL continue and THE SYSTEM
   SHALL say "That's not your pebble".
4. WHEN the unlock dialog is open AND a key is paired THEN it SHALL say
   "…or hold your pebble to the phone".
5. THE key SHALL be one more way out: the password, the slow exit and the
   emergency exit SHALL stay as they are, so a lost key never locks
   anyone in. The lock stays soft.
6. WHEN the person joined a group pause THEN the host's phone SHALL still
   release them while the unlock dialog is open (one reader for both).
