package com.calmotter.app

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** Un giro di onde (specs/waves/): da un'onda alla riva alla successiva, e tutti i modi di finire. */
@RunWith(RobolectricTestRunner::class)
@Suppress("DEPRECATION") // ScheduledAlarm.operation: Robolectric non dà un'alternativa.
class WaveManagerTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val waves get() = WaveManager.getInstance(context)
    private val session get() = SessionManager.getInstance(context)
    private val rows get() = SessionHistoryManager.getInstance(context).getAll()

    @Before
    fun setUp() {
        shadowOf(context as android.app.Application).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        waves.savePlan(WavePlan(waveMinutes = 25, breakMinutes = 5, count = 3))
    }

    private fun finishWave() = session.endSession(completedNaturally = true, markBackgroundSummary = true)

    /** Sposta indietro l'inizio e la fine dell'onda, come se fosse passato quel tempo. */
    private fun waveEnded(millisAgo: Long) {
        val end = System.currentTimeMillis() - millisAgo
        context.getSharedPreferences("calm_otter_session", Context.MODE_PRIVATE).edit(commit = true) {
            putLong("session_start_time", end - 25 * 60_000L)
            putLong("session_end_time", end)
        }
    }

    private fun breakEnded(millisAgo: Long) =
        context.getSharedPreferences("calm_otter_waves", Context.MODE_PRIVATE)
            .edit(commit = true) { putLong("break_end", System.currentTimeMillis() - millisAgo) }

    private fun waveAlarms() = shadowOf(context.getSystemService(AlarmManager::class.java)).scheduledAlarms
        .filter { shadowOf(it.operation).savedIntent.component?.className == WaveReceiver::class.java.name }

    private fun notificationTitles() = shadowOf(context.getSystemService(NotificationManager::class.java))
        .allNotifications.map { it.extras.getString("android.title") }

    @Test
    fun aWholeRoundIsOneRowWithOnlyTheCalmMinutes() {
        waves.start()
        repeat(2) {
            assertTrue(session.isSessionActive())
            finishWave()
            assertTrue(waves.isAshore())
            assertFalse("a riva il telefono è libero", session.isSessionActive())
            assertEquals("nessuna domanda a metà giro", 0L, session.pendingReflectionId())
            assertTrue(waves.startNextWave())
        }
        finishWave()

        val row = rows.single()
        assertEquals(75, row.effectiveMinutes)
        assertEquals(75, row.plannedMinutes)
        assertEquals(3, row.waves)
        assertEquals(3, row.wavesDone)
        assertTrue(row.completedNaturally)
        assertEquals(EndReason.NATURAL, row.endReason)
        assertEquals(row.id, session.pendingReflectionId())
        assertEquals(75, session.consumePendingBackgroundSummary()?.effectiveMinutes)
        assertEquals(0, waves.currentWave())
        assertTrue(waveAlarms().isEmpty())
    }

    @Test
    fun theLabelSaysWhichWaveAndOnlyTheLaterOnesWelcome() {
        waves.start()
        assertEquals(context.getString(R.string.waves_label, 1, 3), session.originLabel())
        assertFalse(session.consumeArrivalWelcome())
        finishWave()
        waves.startNextWave()
        assertEquals(context.getString(R.string.waves_label, 2, 3), session.originLabel())
        assertTrue(session.consumeArrivalWelcome())
    }

    @Test
    fun wavesLeaveTheHomeDurationAlone() {
        LastDuration.save(context, 90)
        waves.start()
        assertEquals(90, LastDuration.get(context))
    }

    @Test
    fun ashoreArmsTheHeadsUpAndTheRestart() {
        waves.start()
        finishWave()
        val end = waves.breakEndMillis()
        assertEquals(setOf(end - 60_000L, end), waveAlarms().map { it.triggerAtMs }.toSet())
        assertEquals(listOf(context.resources.getQuantityString(R.plurals.waves_notification_ashore, 5, 5)), notificationTitles().filterNotNull().filter { "5" in it })
    }

    @Test
    fun leavingAWaveWithThePasswordEndsTheRound() {
        waves.start()
        finishWave()
        waves.startNextWave()
        session.endSession(reason = EndReason.PASSWORD)

        assertFalse(waves.isAshore())
        assertEquals(0, waves.currentWave())
        val row = rows.single()
        assertEquals(1, row.wavesDone)
        assertEquals(25, row.effectiveMinutes)
        assertFalse(row.completedNaturally)
        assertEquals(EndReason.PASSWORD, row.endReason)
        assertEquals(0L, session.pendingReflectionId())
    }

    @Test
    fun stoppingAshoreKeepsWhatWasDone() {
        waves.start()
        finishWave()
        waves.stopAshore(EndReason.PASSWORD)
        assertEquals(1, rows.single().wavesDone)
        assertEquals(EndReason.PASSWORD, rows.single().endReason)
        assertTrue(waveAlarms().isEmpty())
        assertFalse(waves.startNextWave())
    }

    @Test
    fun aRequestedSlowExitEndsTheRoundEvenIfTheWaveFinishesFirst() {
        waves.start()
        session.startSlowExit(10)
        finishWave()
        assertFalse(waves.isAshore())
        assertEquals(EndReason.SLOW_EXIT, rows.single().endReason)
        assertEquals(1, rows.single().wavesDone)
    }

    @Test
    fun anotherPauseStartedAshoreTakesOver() {
        waves.start()
        finishWave()
        session.startSession(60, origin = PauseOrigin.SCHEDULED, originDetail = 21 * 60)
        assertFalse(waves.isAshore())
        assertEquals(PauseOrigin.SCHEDULED, session.origin())
        assertTrue(waveAlarms().isEmpty())
        session.endSession(completedNaturally = true)
        assertEquals("due righe: il giro e la pausa", 2, rows.size)
        assertEquals(1, rows.single { it.waves > 0 }.wavesDone)
    }

    @Test
    fun theSameExpirySeenTwiceCountsOnce() {
        waves.start()
        waveEnded(0)
        assertFalse(session.isSessionActive())
        val end = waves.breakEndMillis()
        finishWave()
        waves.recordWave(0L, 0L, 25, completed = true, reason = EndReason.NATURAL, leaving = false)
        assertEquals(end, waves.breakEndMillis())
        assertEquals(25, rows.single().effectiveMinutes)
    }

    @Test
    fun aSmallDelayKeepsTheAnnouncedTimesALongerOneKeepsTheFreeMinutes() {
        waves.start()
        waveEnded(30_000L)
        val planned = session.endTimeMillis()
        finishWave()
        assertEquals(planned + 5 * 60_000L, waves.breakEndMillis())

        waves.startNextWave()
        waveEnded(4 * 60_000L)
        finishWave()
        assertEquals(5, minutesLeft(waves.breakEndMillis(), System.currentTimeMillis()))
    }

    @Test
    fun withThePhoneOffForLongTheRoundEndsInsteadOfStartingBySurprise() {
        waves.start()
        waveEnded(60 * 60_000L)
        AppScheduler.reconcile(context)
        assertFalse(waves.isAshore())
        assertFalse(session.isSessionActive())
        assertEquals(1, rows.single().wavesDone)
        assertEquals("non conta l'ora a telefono spento", 25, rows.single().effectiveMinutes)

        waves.start()
        finishWave()
        breakEnded(60 * 60_000L)
        AppScheduler.reconcile(context)
        assertFalse(waves.isAshore())
        assertFalse(session.isSessionActive())
    }

    @Test
    fun movingTheClockBackDoesNotStretchTheFreeMinutes() {
        waves.start()
        finishWave()
        breakEnded(-120 * 60_000L)
        AppScheduler.reconcile(context)
        assertEquals(5, minutesLeft(waves.breakEndMillis(), System.currentTimeMillis()))
    }

    @Test
    fun aLateAlarmIsRecoveredWhenTheAppOpens() {
        waves.start()
        finishWave()
        breakEnded(2 * 60_000L)
        AppScheduler.reconcile(context)
        assertTrue(session.isSessionActive())
        assertEquals(2, waves.currentWave())
    }

    @Test
    fun theAlarmStartsTheWaveOnlyWhenItIsTime() {
        waves.start()
        finishWave()
        val receiver = WaveReceiver()
        receiver.onReceive(context, Intent(WaveReceiver.ACTION_START))
        assertTrue("allarme vecchio, non è ancora ora", waves.isAshore())
        receiver.onReceive(context, Intent(WaveReceiver.ACTION_START_NOW))
        assertTrue(session.isSessionActive())
        receiver.onReceive(context, Intent(WaveReceiver.ACTION_START))
        assertEquals(2, waves.currentWave())
    }

    @Test
    fun aPlanAddsUp() {
        assertEquals(100, WavePlan().calmMinutes)
        assertEquals(115, WavePlan().totalMinutes)
        assertNotEquals(WavePlan(), waves.plan())
    }
}
