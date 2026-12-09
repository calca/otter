package com.calmotter.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate

/** Le regole di "Un respiro prima" (specs/breath-before/). */
class BreathBeforeGateTest {

    private val rule = BreathBeforeRule(enabled = true, packages = setOf(INSTA, TIKTOK), graceMinutes = 10)
    private val today = 20_000L
    private val now = 1_000_000L

    @Test
    fun onlyChosenAppsWhenOn() {
        val state = BreathBeforeState()
        assertTrue(BreathBeforeGate.shouldShow(INSTA, rule, state, now, today))
        assertFalse(BreathBeforeGate.shouldShow("com.other", rule, state, now, today))
        assertFalse(BreathBeforeGate.shouldShow(INSTA, rule.copy(enabled = false), state, now, today))
    }

    @Test
    fun openGivesGraceForThatAppOnly() {
        val state = BreathBeforeGate.onOpen(INSTA, rule, BreathBeforeState(), now, today)
        assertFalse(BreathBeforeGate.shouldShow(INSTA, rule, state, now + 9 * MINUTE, today))
        assertTrue(BreathBeforeGate.shouldShow(INSTA, rule, state, now + 10 * MINUTE, today))
        // Un'altra app scelta ha il suo respiro.
        assertTrue(BreathBeforeGate.shouldShow(TIKTOK, rule, state, now + MINUTE, today))
    }

    @Test
    fun countsAreForTodayOnly() {
        var state = BreathBeforeState()
        repeat(3) { state = BreathBeforeGate.onShown(INSTA, rule, state, today) }
        assertEquals(3, BreathBeforeGate.countToday(INSTA, state, today))
        assertEquals(0, BreathBeforeGate.countToday(INSTA, state, today + 1))
        // Dopo mezzanotte si riparte da uno.
        state = BreathBeforeGate.onShown(INSTA, rule, state, today + 1)
        assertEquals(1, BreathBeforeGate.countToday(INSTA, state, today + 1))
    }

    @Test
    fun graceEndsAtMidnight() {
        val state = BreathBeforeGate.onOpen(INSTA, rule, BreathBeforeState(), now, today)
        assertTrue(BreathBeforeGate.shouldShow(INSTA, rule, state, now + MINUTE, today + 1))
    }

    @Test
    fun appsNoLongerChosenLeaveNoTrace() {
        var state = BreathBeforeGate.onShown(INSTA, rule, BreathBeforeState(), today)
        state = BreathBeforeGate.onShown(TIKTOK, rule.copy(packages = setOf(TIKTOK)), state, today)
        assertEquals(setOf(TIKTOK), state.counts.keys)
    }

    private companion object {
        const val INSTA = "com.instagram.android"
        const val TIKTOK = "com.zhiliaoapp.musically"
        const val MINUTE = 60_000L
    }
}

@RunWith(RobolectricTestRunner::class)
class BreathBeforeManagerTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun offByDefaultWithNoApps() {
        val rule = BreathBeforeManager.getInstance(context).rule()
        assertFalse(rule.enabled)
        assertTrue(rule.packages.isEmpty())
        assertEquals(BREATH_GRACE_DEFAULT, rule.graceMinutes)
    }

    @Test
    fun recordsSurviveARestartAndShrinkWithTheList() {
        val manager = BreathBeforeManager.getInstance(context)
        manager.saveRule(BreathBeforeRule(enabled = true, packages = setOf("a", "b")))
        val day = LocalDate.of(2026, 12, 9)
        assertEquals(1, manager.recordShown("a", day))
        assertEquals(2, manager.recordShown("a", day))
        manager.recordOpen("b", now = 5_000L, today = day)

        val restarted = BreathBeforeManager(context)
        assertEquals(3, restarted.recordShown("a", day))
        assertFalse(restarted.shouldShow("b", now = 6_000L, today = day))

        restarted.saveRule(restarted.rule().copy(packages = setOf("b")))
        assertTrue(restarted.state().counts.isEmpty())
    }

    @Test
    fun encodingRoundTrips() {
        val map = mapOf("com.a" to 3L, "com.b.c" to 1_700_000_000_000L)
        assertEquals(map, BreathBeforeManager.decode(BreathBeforeManager.encode(map)))
        assertEquals(emptyMap<String, Long>(), BreathBeforeManager.decode(null))
    }
}
