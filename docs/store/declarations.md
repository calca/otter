# Play Console declarations

Answers for the forms under *Policy → App content*. They describe what the
code actually does as of the commit that last touched this file; if a
feature changes, check them again.

## Data safety

| Question | Answer |
|---|---|
| Does your app collect or share any of the required user data types? | **No** |
| Is all of the user data collected by your app encrypted in transit? | Not applicable: no data leaves the device (the app has no `INTERNET` permission) |
| Do you provide a way for users to request that their data is deleted? | Not applicable: nothing is collected. On-device data is deleted by uninstalling or clearing app storage; History can also be cleared in the app |

Why "no" is correct: Play's definition of *collected* is data transmitted
off the device. Everything Calm Otter stores (history, settings, the
password hash, and, only with "After long use" on, a few timestamps of
screen-on time with no app names; only with "A breath before" on, the apps
the user chose, today's opens and optionally time for each, and each breath's time and outcome without the app) stays in the app's private storage, and the short-range
Bluetooth/NFC exchange of a shared pause goes phone-to-phone, never to the
developer or a third party. See `docs/privacy-policy.md`.
Android's own backup (`allowBackup`, password excluded) goes to the user's
own Google account under their control and is not "collection" by the app;
the privacy policy says so explicitly.

## Accessibility API

Calm Otter is **not** an accessibility tool (`android:isAccessibilityTool="false"`
in `res/xml/accessibility_service_config.xml`), so Play requires:

1. **In-app prominent disclosure and consent** — done: the dialog "How Calm
   Otter uses Accessibility" (`AccessibilityDisclosure.kt`) appears before
   every path to the system Accessibility settings, with "Agree and
   continue" / "Not now".
2. **The declaration form.** Suggested text for "Describe the core
   functionality that uses the Accessibility API":

   > Calm Otter is a digital-wellbeing app: the user (or a person they
   > trust) starts a timed pause during which every app except the phone
   > dialer and a short list of allowed apps is covered by a full-screen
   > pause screen. The AccessibilityService listens to
   > TYPE_WINDOW_STATE_CHANGED events to learn which app is in the
   > foreground, and during an active pause, if it isn't allowed, shows the
   > pause screen on top of it. It keeps the last foreground app in memory
   > only, so that a pause starting by itself (a scheduled pause) covers
   > the app already open. If the user turns on the optional "After long
   > use" feature, the same events and the screen on/off broadcasts are
   > used to count continuous screen-on time and start a short pause when
   > it passes the user's limit; only a few timestamps are stored on the
   > device, never which apps were used. For that feature only, the
   > service also receives view-click, scroll and text-change events and
   > uses just the moment they happen (never their content or the app) to
   > tell a phone resting on a wireless charger from one being used. If the
   > user turns on the optional bubble (off by default), the service also
   > draws a small TYPE_ACCESSIBILITY_OVERLAY window over other apps that
   > shows the time left in the pause, or the minutes before a scheduled
   > pause starts; tapping it opens Calm Otter. If the user turns on the
   > optional "A breath before" (off by default) and picks some apps, then
   > outside a pause, when one of those apps comes to the foreground, the
   > service covers it with a short breathing screen; the user then
   > chooses to open the app anyway, go to the home screen, or start a
   > 10-minute pause. The user can give each chosen app a few free opens
   > or minutes a day first; for that, the service notes when a chosen
   > app comes to or leaves the foreground. Only the chosen apps and
   > today's opens or time for each are stored on the device, plus each
   > breath's time and outcome (never the app) for the in-app History. It does not retrieve window
   > content (canRetrieveWindowContent=false), does not read text or user
   > input, does not perform actions on other apps, and transmits nothing:
   > the app has no INTERNET permission.

3. **A short video** (unlisted YouTube link) showing: the disclosure
   dialog, enabling the service, starting a pause, opening a blocked app
   and seeing the pause screen. Since 1.1 the bubble is a new use of the
   API: record a new video that also turns on the bubble in Settings and
   shows it over an allowed app during a pause, and update the form with
   the text above (the bubble sentences are new) and the in-app disclosure
   (`a11y_disclosure_what`, which now mentions the bubble).

## Foreground service: special use

`SessionForegroundService` declares `foregroundServiceType="specialUse"`
with the subtype "Keeps a user-started focus pause running until it ends:
the timer notification, Do Not Disturb and the app block stay active".
Suggested justification for the form:

> The service runs only while a pause the user started is active (from 10
> minutes to 4 hours). It shows the remaining time in an ongoing
> notification and keeps the process alive so the pause (Do Not Disturb
> and the app block) is not interrupted by the system. It stops as soon as
> the pause ends. None of the specific foreground service types describes
> a user-started focus/blocking session.

## Foreground service: media playback (since 1.1)

When the user picks a relax sound (off by default), the same
`SessionForegroundService` also declares `foregroundServiceType=
"mediaPlayback"` (`specialUse|mediaPlayback` in the manifest,
`FOREGROUND_SERVICE_MEDIA_PLAYBACK` permission) and plays a sound the app
generates itself (rain, waves, brown noise, drone; no files, no network)
for the length of the pause. Play Console asks for the media playback
declaration under *App content → Foreground service permissions*.
Suggested text:

> During a pause the user started, Calm Otter can play a calming sound it
> generates itself (rain, waves, brown noise or a drone), if the user has
> chosen one. The sound plays through the media volume with audio focus,
> can be switched off from the pause screen, and stops when the pause
> ends. The service is the same one that keeps the pause running.

Declared on 2026-12-07 (task: Media playback) with the video
https://www.youtube.com/watch?v=_IaXKrM9G_0 (unlisted): a pause with rain,
the sound switched off and on from the pause screen, the pause
notification, and the bubble over the Phone keypad. Recorded on the
emulator; the audio is the app's own rain generator muxed in afterwards,
because `screenrecord` doesn't capture sound.

Play only lists a new foreground service type after a bundle that uses it
has been uploaded, and the API upload is refused until it is declared: the
1.1.0 bundle had to be uploaded from the Console (internal track) first.

## Other permissions

No special declaration needed for: `ACCESS_NOTIFICATION_POLICY`,
`POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED`, `CAMERA`, Bluetooth
(`BLUETOOTH_SCAN` with `neverForLocation`, `CONNECT`, `ADVERTISE`), `NFC`.
Not used (so nothing to declare): `QUERY_ALL_PACKAGES` (the app uses a
`<queries>` block), `USE_EXACT_ALARM`, SMS, call log, location.
`SCHEDULE_EXACT_ALARM` is declared but user-granted ("Alarms & reminders")
and optional: it only makes scheduled pauses start on the minute; it needs
no Play declaration.

## Content rating (IARC questionnaire)

Category: *Utility, productivity, communication or other*. No violence,
sexual content, profanity, drugs, gambling or user-generated content shared
with others, no purchases. Expected rating: **Everyone / PEGI 3**.

## Target audience and content

- **Target age: 16 and over** (suggested). The app is not designed for
  children, and a lower age group would bring in the Families policy
  requirements for no benefit.
- **Ads**: none. **In-app purchases**: none. **News app**: no.
  **Government app**: no. **Financial features**: none. **Health app**:
  no (it's digital wellbeing, not health).
