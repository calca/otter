package com.calmotter.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** Quando compare l'invito a recensire (ReviewPrompt, specs/closing-moment/). */
@RunWith(RobolectricTestRunner::class)
class ReviewPromptTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        installedBy(ReviewPrompt.PLAY_STORE_PACKAGE)
    }

    private fun installedBy(installer: String?) =
        shadowOf(context.packageManager).setInstallSourceInfo(context.packageName, installer, installer)

    private fun pause(endReason: String) = SessionRecord(
        startTimeMs = 0L,
        plannedMinutes = 30,
        effectiveMinutes = 30,
        completedNaturally = endReason == EndReason.NATURAL,
        endReason = endReason,
    )

    private fun completed(n: Int) = List(n) { pause(EndReason.NATURAL) }

    @Test
    fun afterTheThirdCompletedPause() {
        assertFalse(ReviewPrompt.shouldAsk(context, completed(2)))
        assertTrue(ReviewPrompt.shouldAsk(context, completed(3)))
    }

    @Test
    fun pausesEndedEarlyDoNotCount() {
        val history = completed(2) + pause(EndReason.PASSWORD) + pause(EndReason.SLOW_EXIT) + pause(EndReason.EMERGENCY)
        assertFalse(ReviewPrompt.shouldAsk(context, history))
    }

    @Test
    fun onlyOnce() {
        ReviewPrompt.markShown(context)
        assertFalse(ReviewPrompt.shouldAsk(context, completed(10)))
    }

    @Test
    fun notOutsideThePlayStore() {
        installedBy("org.fdroid.fdroid")
        assertFalse(ReviewPrompt.shouldAsk(context, completed(3)))
        installedBy(null)
        assertFalse(ReviewPrompt.shouldAsk(context, completed(3)))
    }
}
