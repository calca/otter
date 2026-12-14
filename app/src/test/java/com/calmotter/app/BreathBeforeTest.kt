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
    fun opensAreForTodayOnlyWhateverTheRule() {
        // Contate con ogni regola: la riga "aperta 4 volte oggi" le mostra.
        var state = BreathBeforeState()
        repeat(3) { state = BreathBeforeGate.onOpened(INSTA, rule, state, today) }
        assertEquals(3, BreathBeforeGate.opensToday(INSTA, state, today))
        assertEquals(0, BreathBeforeGate.opensToday(INSTA, state, today + 1))
        // Dopo mezzanotte si riparte da uno.
        state = BreathBeforeGate.onOpened(INSTA, rule, state, today + 1)
        assertEquals(1, BreathBeforeGate.opensToday(INSTA, state, today + 1))
        // Un'app non scelta non lascia traccia.
        assertEquals(setOf(INSTA), BreathBeforeGate.onOpened("com.other", rule, state, today + 1).opens.keys)
    }

    @Test
    fun graceEndsAtMidnight() {
        val state = BreathBeforeGate.onOpen(INSTA, rule, BreathBeforeState(), now, today)
        assertTrue(BreathBeforeGate.shouldShow(INSTA, rule, state, now + MINUTE, today + 1))
    }

    @Test
    fun appsNoLongerChosenLeaveNoTrace() {
        var state = BreathBeforeGate.onOpened(INSTA, rule, BreathBeforeState(), today)
        state = BreathBeforeGate.onOpened(TIKTOK, rule.copy(packages = setOf(TIKTOK)), state, today)
        assertEquals(setOf(TIKTOK), state.opens.keys)
    }

    @Test
    fun firstOpensOfTheDayAreFree() {
        val opens = rule.copy(allowance = BreathAllowance.OPENS, freeOpens = 3)
        var state = BreathBeforeState()
        repeat(3) {
            state = BreathBeforeGate.onOpened(INSTA, opens, state, today)
            assertFalse(BreathBeforeGate.shouldShow(INSTA, opens, state, now, today))
        }
        state = BreathBeforeGate.onOpened(INSTA, opens, state, today)
        assertTrue(BreathBeforeGate.shouldShow(INSTA, opens, state, now, today))
        // Per ogni app: TikTok ha le sue.
        state = BreathBeforeGate.onOpened(TIKTOK, opens, state, today)
        assertFalse(BreathBeforeGate.shouldShow(TIKTOK, opens, state, now, today))
        // Domani si riparte.
        val tomorrow = BreathBeforeGate.onOpened(INSTA, opens, state, today + 1)
        assertFalse(BreathBeforeGate.shouldShow(INSTA, opens, tomorrow, now, today + 1))
    }

    @Test
    fun firstMinutesOfTheDayAreFree() {
        val minutes = rule.copy(allowance = BreathAllowance.MINUTES, freeMinutes = 15)
        var state = BreathBeforeGate.onUsed(INSTA, 14 * MINUTE, minutes, BreathBeforeState(), today)
        assertFalse(BreathBeforeGate.shouldShow(INSTA, minutes, state, now, today))
        state = BreathBeforeGate.onUsed(INSTA, MINUTE, minutes, state, today)
        assertTrue(BreathBeforeGate.shouldShow(INSTA, minutes, state, now, today))
        assertFalse(BreathBeforeGate.shouldShow(TIKTOK, minutes, state, now, today))
        assertFalse(BreathBeforeGate.shouldShow(INSTA, minutes, state, now, today + 1))
    }

    @Test
    fun graceStillAppliesOnceTheAllowanceIsOver() {
        val opens = rule.copy(allowance = BreathAllowance.OPENS, freeOpens = 1)
        var state = BreathBeforeGate.onOpened(INSTA, opens, BreathBeforeState(), today)
        state = BreathBeforeGate.onOpened(INSTA, opens, state, today)
        state = BreathBeforeGate.onOpen(INSTA, opens, state, now, today)
        state = BreathBeforeGate.onOpened(INSTA, opens, state, today)
        assertFalse(BreathBeforeGate.shouldShow(INSTA, opens, state, now + MINUTE, today))
    }

    @Test
    fun nothingIsCountedForTheOtherRules() {
        // Il tempo si ricorda solo con il margine a minuti.
        assertEquals(emptyMap<String, Long>(), BreathBeforeGate.onUsed(INSTA, MINUTE, rule, BreathBeforeState(), today).usedMillis)
        assertEquals(
            emptyMap<String, Long>(),
            BreathBeforeGate.onUsed("com.other", MINUTE, rule.copy(allowance = BreathAllowance.MINUTES), BreathBeforeState(), today).usedMillis,
        )
    }

    @Test
    fun usageClockHandsBackTheClosedStretch() {
        val clock = BreathUsageClock()
        assertEquals(null, clock.switchTo(INSTA, 1_000L))
        assertEquals(INSTA to 4_000L, clock.switchTo(null, 5_000L))
        assertEquals(null, clock.switchTo(TIKTOK, 9_000L))
        assertEquals(TIKTOK to 1_000L, clock.switchTo(INSTA, 10_000L))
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
        assertEquals(1, manager.onAppOpened("a", now = 1_000L, today = day))
        assertEquals(2, manager.onAppOpened("a", now = 2_000L, today = day))
        manager.recordOpen("b", now = 5_000L, today = day)

        val restarted = BreathBeforeManager(context)
        assertEquals(3, restarted.onAppOpened("a", now = 3_000L, today = day))
        assertFalse(restarted.shouldShow("b", now = 6_000L, today = day))

        restarted.saveRule(restarted.rule().copy(packages = setOf("b")))
        assertTrue(restarted.state().opens.isEmpty())
    }

    @Test
    fun allowanceSurvivesARestart() {
        val manager = BreathBeforeManager.getInstance(context)
        val day = LocalDate.of(2026, 12, 9)
        manager.saveRule(BreathBeforeRule(enabled = true, packages = setOf("a"), allowance = BreathAllowance.OPENS, freeOpens = 1))
        assertEquals(null, manager.onAppOpened("a", now = 1_000L, today = day))
        // Il respiro arriva alla seconda apertura, e la riga dice "aperta 2 volte".
        assertEquals(2, manager.onAppOpened("a", now = 2_000L, today = day))

        val restarted = BreathBeforeManager(context)
        assertEquals(BreathAllowance.OPENS, restarted.rule().allowance)
        assertEquals(3, restarted.onAppOpened("a", now = 3_000L, today = day))

        restarted.saveRule(restarted.rule().copy(allowance = BreathAllowance.MINUTES, freeMinutes = 5))
        val minutesDay = day.plusDays(1)
        restarted.addUsage("a", 4 * 60_000L, minutesDay)
        assertEquals(null, restarted.onAppOpened("a", now = 4_000L, today = minutesDay))
        restarted.addUsage("a", 60_000L, minutesDay)
        assertEquals(2, BreathBeforeManager(context).onAppOpened("a", now = 5_000L, today = minutesDay))
    }

    @Test
    fun breathsGoToHistoryAndClearWithIt() {
        val history = SessionHistoryManager.getInstance(context)
        history.addBreath(BreathOutcome.LET_GO, at = 1_000L)
        history.addBreath(BreathOutcome.OPENED, at = 2_000L)
        assertEquals(listOf(BreathOutcome.OPENED, BreathOutcome.LET_GO), history.breaths().map { it.outcome })
        history.clear()
        assertTrue(history.breaths().isEmpty())
    }

    @Test
    fun encodingRoundTrips() {
        val map = mapOf("com.a" to 3L, "com.b.c" to 1_700_000_000_000L)
        assertEquals(map, BreathBeforeManager.decode(BreathBeforeManager.encode(map)))
        assertEquals(emptyMap<String, Long>(), BreathBeforeManager.decode(null))
    }
}
