# Share the week: design

- **`WeekShareCards.kt`**: `WeekCardData` (`weekCardDataOf` builds it from
  history with `weeklyChartData` and `SessionStreak`) and `WeekShareCard`,
  one card of 360×640 dp per style.
  - **RHYTHM**: seven small ponds (4 + 3), one per day. A pond is full on a
    day with at least one pause and a light outline otherwise. The otter
    sits in today's pond. Below, "5 of 7 / days with a pause".
  - **STREAK**: primary background, the otter in the pond, and one figure:
    the consecutive days if there are at least 2, otherwise the week's
    pauses.
  - **PHRASE**: one of the app's phrases (`PhraseManager.randomPhrase()`),
    falling back to `share_week_default_phrase`.

  The first draft had a bar chart, with the total time in large type and
  the minutes per day. The user found it "too much about performance": it
  invited comparing days. The numbers under the other two cards were
  removed for the same reason.
- **`WeekShareSheet.kt`**: `ModalBottomSheet` around `WeekShareChooser`.
  Container and drag handle colours are set by hand (`surfaceContainerHigh`,
  as in dialogs, and `muted`): the M3 defaults use roles `CalmOtterTheme`
  does not set, and came out lilac on every palette.
  - Each thumbnail draws the real card at a fixed `Density(3f, fontScale
    1f)` (1080×1920 px), shrinks it with `graphicsLayer`, and records it in
    a `GraphicsLayer` (`drawWithContent { layer.record { … } }`).
  - "Share" calls `toImageBitmap()` on the selected layer.
  - For TalkBack, each thumbnail is a `selectable(Role.RadioButton)` named
    after the card. The card's own text is hidden with
    `clearAndSetSemantics`.
- **`HistoryActivity`**:
  - `showShareSheet` survives recreation.
  - The last chosen card is stored in the `share_card` preference.
  - `EXTRA_SHARE_WEEK` opens the sheet.
  - The PNG goes to `cacheDir/calm_otter_week.png` and is shared through the
    same `FileProvider` as the CSV export.
- **`WeeklySummary`**: the notification gets an action (requestCode 1)
  pointing to History with `EXTRA_SHARE_WEEK`.
- **Tests**:
  - `week-card-{rhythm,streak,phrase}` and `week-share-chooser`
    screenshots, Sage light and dark.
  - Checked on an emulator: the shared PNG is 1080×1920.
