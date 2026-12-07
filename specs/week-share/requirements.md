# Share the week: requirements

Status: implemented (1.3, branch `rc-1.3`).

## User story

As a person using Calm Otter, I want to share my week on social media with a
clean image, so I can tell others about it without exposing private details.

## Acceptance criteria

1. History → Overview has a "Your calm week" tile near the top, under the totals and before the goal and the chart ("If you like, share it with someone."). It is quiet like the other Overview cards (a light palette tint, a small otter, no count), but only if the
   last 7 days include at least one pause.
2. The Sunday-evening note has a "Share my week" action. It opens History
   with the sheet already open.
3. The sheet shows three cards side by side, each with its name: *Rhythm*,
   *Milestone* and *Phrase*.
   - Tapping a card selects it, and the app remembers the choice next time.
   - "Share" sends the selected card.
4. The image is 1080×1920 PNG (9:16, the stories format) and uses the
   user's palette. It is the same size on every phone and at every text
   size.
5. It goes to the Android share sheet together with the text "My week with
   Calm Otter 🦦" and the Play link. The app does not send anything on its
   own.
6. The cards show only numbers: days with a pause, consecutive days, and the
   number of pauses. Under "Calm Otter" every card shows `duea.page/otter`: stories drop the text with the Play link, but the address stays in the image.
   - No companions, notes or mood.
   - No competitive tone: no minutes per day, no bars, no comparisons with
     other weeks.
