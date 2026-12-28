package com.calmotter.app

import androidx.core.app.AlarmManagerCompat
import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.net.toUri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import java.text.DateFormat
import java.util.Date

/**
 * Allarmi delle pause programmate (specs/scheduled-pauses/): uno cinque
 * minuti prima (avviso silenzioso) e uno alla partenza. Ogni giro arma solo
 * la prossima occorrenza.
 *
 * **Devono arrivare anche a telefono fermo.** Prima erano `setWindow`, che
 * in Doze (schermo spento, telefono immobile: proprio la sera) viene
 * rinviato alla prossima finestra di manutenzione, anche di ore — segnalato
 * da un test sul telefono: "non è partita la pausa". Ora:
 * - con il permesso "Sveglie e promemoria" (`SCHEDULE_EXACT_ALARM`, che
 *   l'utente concede dalla lista delle pause programmate):
 *   `setExactAndAllowWhileIdle`, all'ora giusta anche in Doze, e con
 *   l'esenzione che permette di avviare subito il servizio della pausa;
 * - senza: `setAndAllowWhileIdle`, inesatto ma consegnato anche in Doze.
 */
object ScheduleAlarms {
    private const val HEADS_UP_MILLIS = 5 * 60_000L

    /** Riarma tutte le programmazioni: dopo una modifica, al riavvio, a ogni apertura (rete di sicurezza). */
    fun armAll(context: Context) {
        ScheduleManager.getInstance(context).all().forEach { arm(context, it) }
    }

    /** La prossima sveglia è cambiata: si sposta solo "Al risveglio" (specs/sleep-pauses/). */
    fun armWake(context: Context) {
        ScheduleManager.getInstance(context).all().filter { it.kind == PauseKind.WAKE }.forEach { arm(context, it) }
    }

    /** [afterStart]: la partenza prevista è appena arrivata, si passa alla successiva. */
    fun arm(context: Context, schedule: ScheduledPause, afterStart: Boolean = false) {
        val now = System.currentTimeMillis()
        if (schedule.kind == PauseKind.WAKE && schedule.enabled && !afterStart && isWakeStartImminent(schedule, now)) {
            // Rimessa com'era, non saltata: dopo un riavvio l'allarme non c'è più.
            set(
                context.getSystemService(Context.ALARM_SERVICE) as AlarmManager, schedule.drawnAt,
                pendingIntent(context, schedule.id, schedule.drawnAt, ScheduledPauseReceiver.ACTION_START),
            )
            return
        }
        cancel(context, schedule.id)
        if (!schedule.enabled) return
        val at = when {
            schedule.kind == PauseKind.WAKE -> wakeStart(context, schedule, now)
            schedule.isSurprise -> surpriseStart(context, schedule, now)
            else -> nextOccurrence(schedule, now)
        } ?: return
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        // Al risveglio niente preavviso: arriverebbe mentre si dorme.
        if (schedule.kind != PauseKind.WAKE && at - HEADS_UP_MILLIS > now) {
            set(am, at - HEADS_UP_MILLIS, pendingIntent(context, schedule.id, at, ScheduledPauseReceiver.ACTION_HEADS_UP))
        }
        set(am, at, pendingIntent(context, schedule.id, at, ScheduledPauseReceiver.ACTION_START))
    }

    /**
     * L'estrazione già fatta se è ancora davanti, altrimenti una nuova,
     * salvata subito: [armAll] gira a ogni apertura dell'app, e senza
     * salvarla ogni apertura tirerebbe di nuovo i dadi
     * (specs/surprise-pauses/).
     */
    private fun surpriseStart(context: Context, schedule: ScheduledPause, now: Long): Long? {
        if (schedule.drawnAt > now && schedule.drawnAt > schedule.skipUntil) return schedule.drawnAt
        val drawn = nextSurpriseStart(schedule, now) ?: return null
        val manager = ScheduleManager.getInstance(context)
        manager.byId(schedule.id)?.let { manager.save(it.copy(drawnAt = drawn)) }
        return drawn
    }

    /** La partenza di "Al risveglio", salvata per riconoscerla quando arriva ([isWakeStartImminent]). */
    private fun wakeStart(context: Context, schedule: ScheduledPause, now: Long): Long? {
        val at = nextWakeStart(schedule, nextClockAlarm(context), now) ?: return null
        val manager = ScheduleManager.getInstance(context)
        manager.byId(schedule.id)?.let { manager.save(it.copy(drawnAt = at)) }
        return at
    }

    /** `true` se gli allarmi possono essere esatti (permesso "Sveglie e promemoria"). */
    fun canBeExact(context: Context): Boolean =
        AlarmManagerCompat.canScheduleExactAlarms(context.getSystemService(Context.ALARM_SERVICE) as AlarmManager)

    /** Esatto se si può, altrimenti il più vicino possibile: anche per le onde ([WaveAlarms]). */
    internal fun set(am: AlarmManager, at: Long, pi: PendingIntent) {
        if (AlarmManagerCompat.canScheduleExactAlarms(am)) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    fun cancel(context: Context, id: Int) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(pendingIntent(context, id, 0L, ScheduledPauseReceiver.ACTION_HEADS_UP))
        am.cancel(pendingIntent(context, id, 0L, ScheduledPauseReceiver.ACTION_START))
    }

    private fun pendingIntent(context: Context, id: Int, at: Long, action: String): PendingIntent {
        val intent = Intent(context, ScheduledPauseReceiver::class.java)
            .setAction(action)
            .putExtra(ScheduledPauseReceiver.EXTRA_ID, id)
            .putExtra(ScheduledPauseReceiver.EXTRA_AT, at)
        val code = AlarmIds.schedule(id, start = action == ScheduledPauseReceiver.ACTION_START)
        return PendingIntent.getBroadcast(
            context, code, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}

/** Apre "Sveglie e promemoria" per Calm Otter (Android 12+; prima non serve). */
internal fun Context.openExactAlarmSettings() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    ignoringErrors {
        startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, "package:$packageName".toUri()))
    }
}

class ScheduledPauseReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val manager = ScheduleManager.getInstance(context)
        val schedule = manager.byId(intent.getIntExtra(EXTRA_ID, 0)) ?: return
        val at = intent.getLongExtra(EXTRA_AT, 0L)
        val sessionManager = SessionManager.getInstance(context)

        when (intent.action) {
            ACTION_HEADS_UP -> {
                if (schedule.enabled && at > schedule.skipUntil && !sessionManager.isSessionActive()) {
                    // A sorpresa l'ora non si dice nemmeno qui: "tra 5 minuti".
                    val duration = durationWords(context, schedule.durationMinutes)
                    val (title, text) = if (schedule.isSurprise) {
                        context.getString(R.string.schedule_surprise_heads_up) to
                            context.getString(R.string.schedule_surprise_heads_up_text, duration)
                    } else {
                        context.getString(
                            if (schedule.kind == PauseKind.BEDTIME) R.string.sleep_bedtime_heads_up else R.string.schedule_heads_up,
                            DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(at)),
                        ) to
                            context.getString(R.string.schedule_heads_up_text, duration)
                    }
                    AppBlockerAccessibilityService.onPauseUpcoming(at)
                    notify(context, HEADS_UP_NOTIFICATION_ID + schedule.id, title, text,
                        // L'avviso vale fino alla partenza: dopo non dice più nulla.
                        timeoutMillis = (at - System.currentTimeMillis()).coerceAtLeast(1L))
                }
            }
            ACTION_START -> {
                AppBlockerAccessibilityService.onPauseUpcoming(0L)
                // L'avviso "alle 21:00 inizia…" non serve più, comunque vada:
                // restava nella tendina anche a pausa partita (segnalato).
                NotificationManagerCompat.from(context).cancel(HEADS_UP_NOTIFICATION_ID + schedule.id)
                when {
                    !schedule.enabled -> Unit
                    at <= schedule.skipUntil -> manager.save(schedule.copy(skipUntil = 0L))
                    sessionManager.isSessionActive() -> Unit // mai una seconda pausa, mai allungare quella in corso
                    !permissionsGranted(context) ->
                        // Il tocco apre la Home sulla spiegazione dei permessi
                        // (come il widget), non una Home qualunque.
                        notifyNotStarted(context)
                    else -> sessionManager.startSession(
                        schedule.durationMinutes,
                        // Nessuno l'ha scelta adesso: non cambia la durata proposta in Home.
                        rememberDuration = false,
                        profileId = schedule.profileId,
                        origin = when {
                            schedule.kind == PauseKind.BEDTIME -> PauseOrigin.BEDTIME
                            schedule.kind == PauseKind.WAKE -> PauseOrigin.WAKE
                            schedule.isSurprise -> PauseOrigin.SURPRISE
                            else -> PauseOrigin.SCHEDULED
                        },
                        originDetail = schedule.startMinuteOfDay,
                    )
                }
                // Al risveglio, una sola pausa al giorno (vedi nextWakeStart).
                if (schedule.kind == PauseKind.WAKE) {
                    manager.byId(schedule.id)?.let { manager.save(it.copy(skipUntil = endOfDay(at))) }
                }
                manager.byId(schedule.id)?.let { ScheduleAlarms.arm(context, it, afterStart = true) }
            }
        }
    }

    companion object {
        const val ACTION_HEADS_UP = "com.calmotter.app.action.SCHEDULE_HEADS_UP"
        const val ACTION_START = "com.calmotter.app.action.SCHEDULE_START"
        const val EXTRA_ID = "schedule_id"
        const val EXTRA_AT = "schedule_at"
        private const val CHANNEL_ID = "calm_otter_schedules"
        private const val HEADS_UP_NOTIFICATION_ID = 4000
        private const val START_FAILED_NOTIFICATION_ID = 3999

        internal fun permissionsGranted(context: Context): Boolean =
            BuildConfig.DEBUG || (isAccessibilityServiceEnabled(context) && isDndAccessGranted(context))

        /** "La pausa non è partita": per le pause programmate e per quelle dopo un uso lungo. */
        internal fun notifyNotStarted(context: Context) = notify(
            context, START_FAILED_NOTIFICATION_ID,
            context.getString(R.string.pause_not_started_title),
            context.getString(R.string.pause_not_started_text),
            showPermissions = true,
        )

        /**
         * Il titolo dice cosa succede, il testo aggiunge un dettaglio: il
         * nome dell'app Android lo mostra già sopra, ripeterlo come titolo
         * spingeva tutto il messaggio in una riga lunga.
         */
        private fun notify(context: Context, id: Int, title: String, text: String, timeoutMillis: Long? = null, showPermissions: Boolean = false) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) return
            val nm = context.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, context.getString(R.string.schedule_channel_name), NotificationManager.IMPORTANCE_LOW)
            )
            val open = PendingIntent.getActivity(
                context, if (showPermissions) 1 else 0,
                Intent(context, MainActivity::class.java)
                    .putExtra(MainActivity.EXTRA_SHOW_PERMISSIONS, showPermissions)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_tile_otter)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(open)
                .setAutoCancel(true)
                .apply { if (timeoutMillis != null) setTimeoutAfter(timeoutMillis) }
                .build()
            NotificationManagerCompat.from(context).notify(id, notification)
        }
    }
}
