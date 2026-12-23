package com.calmotter.app

import android.app.AlarmManager
import android.content.Context
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Il tipo di una pausa programmata: creata dall'utente, o una delle due
 * fisse di "Sonno e risveglio" (specs/sleep-pauses/). Il nome è salvato.
 */
enum class PauseKind { CUSTOM, BEDTIME, WAKE }

/** Le due pause fisse prima che qualcuno le tocchi: spente, ogni giorno. */
fun defaultSleepPause(kind: PauseKind): ScheduledPause = ScheduledPause(
    id = 0,
    days = 0b1111111,
    startMinuteOfDay = if (kind == PauseKind.WAKE) 7 * 60 else 22 * 60 + 30,
    durationMinutes = if (kind == PauseKind.WAKE) 30 else 60,
    enabled = false,
    kind = kind,
)

/**
 * "Al risveglio" parte un minuto dopo la sveglia, non insieme: nello stesso
 * istante la schermata di blocco si contenderebbe lo schermo con quella
 * della sveglia, e potrebbe coprire "Stop".
 */
const val WAKE_LEAD_MILLIS = 60_000L

/**
 * Per quanto, dopo l'ora prevista, una partenza non ancora arrivata è solo
 * in ritardo (allarmi inesatti) e non va ricalcolata.
 */
private const val WAKE_GRACE_MILLIS = 15 * 60_000L

/** Una sveglia conta come risveglio fra le 4:00 e mezzogiorno. */
private val WAKE_HOURS = 4 until 12

/**
 * La prossima partenza di "Al risveglio" dopo [now]. Nel giorno di
 * [alarmAt] (la prossima sveglia, se è del mattino) un minuto dopo la
 * sveglia; negli altri giorni scelti all'ora di riserva. Una sola al giorno:
 * alla partenza il ricevitore porta [ScheduledPause.skipUntil] a fine
 * giornata, altrimenti dopo la sveglia delle 6:30 partirebbe anche la
 * riserva delle 7:00.
 * Protetta da password non guarda la sveglia: spostarla sarebbe un modo per
 * evitare la pausa. Pura, per i test.
 */
fun nextWakeStart(
    schedule: ScheduledPause,
    alarmAt: Long?,
    now: Long,
    zone: ZoneId = ZoneId.systemDefault(),
): Long? {
    if (schedule.days == 0) return null
    fun local(millis: Long) = ZonedDateTime.ofInstant(Instant.ofEpochMilli(millis), zone)
    val alarm = alarmAt?.takeIf { followsAlarm(schedule, it, zone) }
    val alarmDate = alarm?.let { local(it).toLocalDate() }
    val today = local(now).toLocalDate()
    for (offset in 0..14) {
        val date = today.plusDays(offset.toLong())
        if (!schedule.runsOn(date.dayOfWeek.value)) continue
        val at = if (alarm != null && date == alarmDate) {
            alarm + WAKE_LEAD_MILLIS
        } else {
            date.atTime(LocalTime.of(schedule.startMinuteOfDay / 60, schedule.startMinuteOfDay % 60))
                .atZone(zone).toInstant().toEpochMilli()
        }
        if (at > now && at > schedule.skipUntil) return at
    }
    return null
}

/** `true` se la sveglia di [alarmAt] fa da risveglio per questa pausa: del mattino, in un giorno scelto, non protetta. */
fun followsAlarm(schedule: ScheduledPause, alarmAt: Long, zone: ZoneId = ZoneId.systemDefault()): Boolean {
    val at = ZonedDateTime.ofInstant(Instant.ofEpochMilli(alarmAt), zone)
    return !schedule.locked && at.hour in WAKE_HOURS && schedule.runsOn(at.dayOfWeek.value)
}

/**
 * `true` se la partenza prevista sta arrivando proprio adesso. Appena la
 * sveglia suona, Android passa alla successiva e avvisa: ricalcolare in
 * quel momento perderebbe la pausa di oggi.
 */
fun isWakeStartImminent(schedule: ScheduledPause, now: Long): Boolean =
    schedule.drawnAt > 0L && now in (schedule.drawnAt - WAKE_LEAD_MILLIS)..(schedule.drawnAt + WAKE_GRACE_MILLIS)

/** Mezzanotte alla fine del giorno di [at]: "salta la prossima" salta il giorno, anche se la sveglia si sposta. */
fun endOfDay(at: Long, zone: ZoneId = ZoneId.systemDefault()): Long =
    ZonedDateTime.ofInstant(Instant.ofEpochMilli(at), zone).toLocalDate().plusDays(1)
        .atStartOfDay(zone).toInstant().toEpochMilli() - 1

/**
 * L'ora della prossima sveglia, o null. Android ne mostra una sola, di
 * qualunque app: quelle che non vengono da un'app sveglia (un calendario,
 * un'app aziendale) non dicono quando ci si alza e si ignorano. Nessun
 * permesso, e l'ora non esce dal telefono.
 */
fun nextClockAlarm(context: Context): Long? {
    val info = context.getSystemService(AlarmManager::class.java)?.nextAlarmClock ?: return null
    return info.triggerTime.takeIf { info.showIntent?.creatorPackage in alarmAppPackages(context) }
}
