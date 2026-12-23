package com.calmotter.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** "Prima di dormire" e "Al risveglio" (specs/sleep-pauses/). */
@RunWith(RobolectricTestRunner::class)
class SleepPausesTest {

    private val rome = ZoneId.of("Europe/Rome")
    private fun at(d: Int, h: Int, mi: Int) = LocalDateTime.of(2026, 10, d, h, mi).atZone(rome).toInstant().toEpochMilli()
    private val minute = 60_000L

    // Riserva alle 7:00, ogni giorno. Il 1° ottobre 2026 è giovedì.
    private val wake = defaultSleepPause(PauseKind.WAKE).copy(id = 1, enabled = true)

    @Test
    fun startsAMinuteAfterTheMorningAlarm() {
        assertEquals(at(2, 6, 31), nextWakeStart(wake, at(2, 6, 30), at(1, 22, 0), rome))
        // Anche se è più tardi della riserva: quel giorno vale la sveglia.
        assertEquals(at(2, 8, 1), nextWakeStart(wake, at(2, 8, 0), at(1, 22, 0), rome))
    }

    @Test
    fun withoutAnAlarmThatDayItUsesTheFallback() {
        assertEquals(at(2, 7, 0), nextWakeStart(wake, null, at(1, 22, 0), rome))
        // La prossima sveglia è lunedì: venerdì vale la riserva.
        assertEquals(at(2, 7, 0), nextWakeStart(wake, at(5, 6, 30), at(1, 22, 0), rome))
    }

    @Test
    fun anAfternoonAlarmIsNotAWakeUp() {
        assertEquals(at(2, 7, 0), nextWakeStart(wake, at(1, 15, 0), at(1, 14, 0), rome))
        assertEquals(at(2, 7, 0), nextWakeStart(wake, at(2, 3, 30), at(1, 22, 0), rome))
    }

    @Test
    fun onlyOnTheChosenDays() {
        val weekend = wake.copy(days = 0b1100000)
        assertEquals(at(3, 7, 0), nextWakeStart(weekend, at(2, 6, 30), at(1, 22, 0), rome))
        assertNull(nextWakeStart(wake.copy(days = 0), at(2, 6, 30), at(1, 22, 0), rome))
    }

    @Test
    fun aProtectedOneIgnoresTheAlarm() {
        assertEquals(at(2, 7, 0), nextWakeStart(wake.copy(locked = true), at(2, 9, 0), at(1, 22, 0), rome))
    }

    @Test
    fun aDayAlreadyUsedOrSkippedHasNoSecondStart() {
        // Partita alle 6:31: la riserva delle 7:00 dello stesso giorno non deve partire.
        val used = wake.copy(skipUntil = endOfDay(at(2, 6, 31), rome))
        assertEquals(at(3, 7, 0), nextWakeStart(used, null, at(2, 6, 45), rome))
        // "Salta la prossima" vale per il giorno, anche se la sveglia si sposta più tardi.
        assertEquals(at(3, 7, 0), nextWakeStart(used, at(2, 9, 0), at(1, 23, 0), rome))
    }

    @Test
    fun whileTheAlarmIsRingingThePlannedStartIsKept() {
        val planned = wake.copy(drawnAt = at(2, 6, 31))
        assertFalse(isWakeStartImminent(planned, at(2, 6, 30) - 1))
        assertTrue(isWakeStartImminent(planned, at(2, 6, 30)))
        assertTrue(isWakeStartImminent(planned, at(2, 6, 40))) // allarme inesatto in ritardo
        assertFalse(isWakeStartImminent(planned, at(2, 7, 30)))
        assertFalse(isWakeStartImminent(wake, at(2, 6, 30))) // mai armata
    }

    @Test
    fun kindIsSavedAndOldRowsAreCustom() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val prefs = context.getSharedPreferences("calm_otter_schedules", Context.MODE_PRIVATE)
        prefs.edit().putString("schedules", "3|31|1260|60|1|0|0|0|-1|0").commit()
        val manager = ScheduleManager(context)
        assertEquals(PauseKind.CUSTOM, manager.byId(3)!!.kind)
        // Mai toccata: quella proposta, spenta e non salvata.
        assertEquals(defaultSleepPause(PauseKind.BEDTIME), manager.sleepPause(PauseKind.BEDTIME))
        assertEquals(1, manager.all().size)
        val saved = manager.save(manager.sleepPause(PauseKind.WAKE).copy(enabled = true))
        assertEquals(4, saved.id)
        assertEquals(saved, ScheduleManager(context).sleepPause(PauseKind.WAKE))
    }

    // --- Con gli allarmi del sistema ------------------------------------------

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val alarms get() = context.getSystemService(AlarmManager::class.java)
    private val manager get() = ScheduleManager.getInstance(context)

    /** Domani alle [hour]:30, ora del telefono. */
    private fun tomorrow(hour: Int) = ZonedDateTime.now().plusDays(1)
        .withHour(hour).withMinute(30).withSecond(0).withNano(0).toInstant().toEpochMilli()

    /** Una sveglia di sistema: l'app che la mette è questa, che va o no fra le app sveglia. */
    private fun setClock(at: Long, isAlarmApp: Boolean = true) {
        if (isAlarmApp) {
            @Suppress("DEPRECATION")
            shadowOf(context.packageManager).addResolveInfoForIntent(
                Intent(android.provider.AlarmClock.ACTION_SET_ALARM),
                android.content.pm.ResolveInfo().apply {
                    activityInfo = android.content.pm.ActivityInfo().apply { packageName = context.packageName; name = "Clock" }
                },
            )
        }
        val show = PendingIntent.getActivity(context, 77, Intent("clock"), PendingIntent.FLAG_IMMUTABLE)
        alarms.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), PendingIntent.getBroadcast(context, 78, Intent("ring"), PendingIntent.FLAG_IMMUTABLE))
    }

    @Test
    fun movingTheAlarmMovesThePause() {
        val saved = manager.save(wake.copy(id = 0))
        setClock(tomorrow(8))
        BootReceiver().onReceive(context, Intent(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED))
        assertEquals(tomorrow(8) + minute, manager.byId(saved.id)!!.drawnAt)
        setClock(tomorrow(9))
        BootReceiver().onReceive(context, Intent(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED))
        assertEquals(tomorrow(9) + minute, manager.byId(saved.id)!!.drawnAt)
    }

    @Test
    fun anAlarmFromAnotherKindOfAppIsIgnored() {
        setClock(tomorrow(8), isAlarmApp = false)
        assertNull(nextClockAlarm(context))
    }

    @Test
    fun theStartOpensAPauseWithItsOwnNameAndUsesUpTheDay() {
        val now = System.currentTimeMillis()
        val saved = manager.save(wake.copy(id = 0, drawnAt = now))
        ScheduledPauseReceiver().onReceive(
            context,
            Intent(ScheduledPauseReceiver.ACTION_START)
                .putExtra(ScheduledPauseReceiver.EXTRA_ID, saved.id)
                .putExtra(ScheduledPauseReceiver.EXTRA_AT, now),
        )
        val session = SessionManager.getInstance(context)
        assertTrue(session.isSessionActive())
        assertEquals(PauseOrigin.WAKE, session.origin())
        assertEquals(context.getString(R.string.pause_origin_wake), session.originLabel())
        // Riarmare subito dopo (apertura dell'app) non deve programmare un'altra pausa oggi.
        ScheduleAlarms.armAll(context)
        assertTrue(manager.byId(saved.id)!!.drawnAt > endOfDay(now))
    }

    @Test
    fun bedtimeIsAScheduledPauseWithItsOwnName() {
        val saved = manager.save(manager.sleepPause(PauseKind.BEDTIME).copy(enabled = true))
        ScheduledPauseReceiver().onReceive(
            context,
            Intent(ScheduledPauseReceiver.ACTION_START)
                .putExtra(ScheduledPauseReceiver.EXTRA_ID, saved.id)
                .putExtra(ScheduledPauseReceiver.EXTRA_AT, System.currentTimeMillis()),
        )
        assertEquals(PauseOrigin.BEDTIME, SessionManager.getInstance(context).origin())
    }
}
