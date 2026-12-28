package com.calmotter.app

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
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import java.text.DateFormat
import java.util.Date

/** Le scelte di "Onde" (specs/waves/): poche, in minuti e in numero. */
val WAVE_MINUTE_OPTIONS = listOf(15, 25, 50)
val WAVE_BREAK_OPTIONS = listOf(5, 10)
val WAVE_COUNT_OPTIONS = (2..6).toList()

/** Quanto dura un'onda, quanti minuti liberi fra due, quante onde. */
data class WavePlan(val waveMinutes: Int = 25, val breakMinutes: Int = 5, val count: Int = 4) {
    /** Solo la calma: i minuti liberi non sono pausa. */
    val calmMinutes: Int get() = waveMinutes * count

    /** Dall'inizio della prima onda alla fine dell'ultima. */
    val totalMinutes: Int get() = calmMinutes + breakMinutes * (count - 1)
}

/** Come si è chiusa un'onda, per [SessionManager.endSession]. */
internal data class WaveEnd(
    val recordId: Long,
    /** Minuti di calma di tutto il giro, fin qui. */
    val calmMinutes: Int,
    val wavesDone: Int,
    /** Era l'ultima, arrivata in fondo: il giro è completo. */
    val completed: Boolean,
)

/**
 * "Onde" (specs/waves/): alcune pause di fila, con qualche minuto di telefono
 * libero fra l'una e l'altra ("a riva"). Ogni onda è una pausa normale di
 * [SessionManager] (origine [PauseOrigin.WAVES]); qui vive solo ciò che le
 * lega: a che onda siamo, quando finiscono i minuti liberi, e la riga unica
 * del giro in Cronologia.
 *
 * A riva non c'è nessuna pausa attiva: `SessionManager.isSessionActive()` è
 * false e il telefono è davvero libero.
 */
class WaveManager internal constructor(private val context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val alarms = WaveAlarms(context)
    private val session get() = SessionManager.getInstance(context)
    private val history get() = SessionHistoryManager.getInstance(context)

    // --- La scelta in Home ---------------------------------------------------

    /** Le onde proposte: le ultime scelte, o 4 da 25 minuti con 5 liberi. */
    fun plan(): WavePlan {
        val default = WavePlan()
        return WavePlan(
            waveMinutes = prefs.getInt(KEY_PLAN_WAVE, 0).takeIf { it in WAVE_MINUTE_OPTIONS } ?: default.waveMinutes,
            breakMinutes = prefs.getInt(KEY_PLAN_BREAK, 0).takeIf { it in WAVE_BREAK_OPTIONS } ?: default.breakMinutes,
            count = prefs.getInt(KEY_PLAN_COUNT, 0).takeIf { it in WAVE_COUNT_OPTIONS } ?: default.count,
        )
    }

    fun savePlan(plan: WavePlan) = prefs.edit {
        putInt(KEY_PLAN_WAVE, plan.waveMinutes)
        putInt(KEY_PLAN_BREAK, plan.breakMinutes)
        putInt(KEY_PLAN_COUNT, plan.count)
    }

    /** In Home è scelto "Onde" invece di una durata. */
    fun isSelected(): Boolean = prefs.getBoolean(KEY_SELECTED, false)

    fun setSelected(selected: Boolean) = prefs.edit { putBoolean(KEY_SELECTED, selected) }

    // --- Il giro in corso ----------------------------------------------------

    /** L'onda in corso, o a riva l'ultima finita; 0 = nessun giro. */
    fun currentWave(): Int = prefs.getInt(KEY_WAVE, 0)

    /** Quante onde ha il giro in corso. */
    fun waveCount(): Int = prefs.getInt(KEY_COUNT, 0)

    /** Quando finiscono i minuti liberi (epoch ms); 0 = non siamo a riva. */
    fun breakEndMillis(): Long = prefs.getLong(KEY_BREAK_END, 0L)

    /** Vero nei minuti liberi fra due onde. */
    fun isAshore(): Boolean = breakEndMillis() > 0L

    /** Parte la prima onda. Non fa nulla se c'è già una pausa. */
    fun start() {
        if (session.isSessionActive()) return
        val plan = plan()
        prefs.edit {
            putInt(KEY_WAVE, 1)
            putInt(KEY_COUNT, plan.count)
            putInt(KEY_WAVE_MINUTES, plan.waveMinutes)
            putInt(KEY_BREAK_MINUTES, plan.breakMinutes)
            putInt(KEY_PROFILE, AllowedAppsManager.getInstance(context).selectedProfileId())
            remove(KEY_BREAK_END)
            remove(KEY_RECORD_ID)
        }
        startWave(1)
    }

    /**
     * I minuti liberi sono finiti, o "Riparti ora".
     * @return true se l'onda è partita.
     */
    fun startNextWave(): Boolean {
        if (!isAshore() || session.isSessionActive()) return false
        if (!ScheduledPauseReceiver.permissionsGranted(context)) {
            // Permessi tolti nel frattempo: lo si dice, come per le programmate.
            ScheduledPauseReceiver.notifyNotStarted(context)
            stopAshore()
            return false
        }
        val next = currentWave() + 1
        leaveShore()
        prefs.edit { putInt(KEY_WAVE, next) }
        startWave(next)
        return true
    }

    private fun startWave(number: Int) = session.startSession(
        prefs.getInt(KEY_WAVE_MINUTES, WavePlan().waveMinutes),
        // Le onde hanno la loro scelta: la durata proposta in Home resta.
        rememberDuration = false,
        profileId = prefs.getInt(KEY_PROFILE, AllowedAppsManager.DEFAULT_PROFILE_ID),
        origin = PauseOrigin.WAVES,
        originDetail = waveDetail(number, waveCount()),
    )

    /**
     * L'ora di ripartire: dall'allarme, dalla schermata "a riva" o
     * dall'apertura dell'app se l'allarme è in ritardo. Con un ritardo lungo
     * (telefono spento) il giro finisce lì: un'onda che parte a sorpresa
     * un'ora dopo non la vuole nessuno.
     */
    fun onBreakOver(now: Long = System.currentTimeMillis()) {
        val breakEnd = breakEndMillis()
        if (breakEnd == 0L || now < breakEnd - EARLY_SLACK_MILLIS) return
        if (now - breakEnd > STALE_MILLIS) stopAshore() else startNextWave()
    }

    /** Il giro finisce a riva: le onde fatte restano in Cronologia. */
    fun stopAshore(reason: String = EndReason.STOPPED) {
        if (!isAshore()) return
        history.byId(prefs.getLong(KEY_RECORD_ID, 0L))?.let { history.update(it.copy(endReason = reason)) }
        leaveShore()
        clearRound()
    }

    /**
     * È partita un'altra pausa (programmata, di gruppo…) nei minuti liberi:
     * vale quella, e il giro si chiude con le onde fatte.
     */
    fun onOtherPauseStarted() = stopAshore()

    /**
     * Un'onda è finita, in un modo o nell'altro: aggiorna la riga del giro e
     * passa a riva, oppure chiude il giro. Una riga sola per tutto il giro,
     * scritta già alla prima onda: se il telefono si spegne a metà, quello
     * che si è fatto resta.
     */
    @Synchronized
    internal fun recordWave(
        startTime: Long,
        plannedEnd: Long,
        effectiveMinutes: Int,
        completed: Boolean,
        reason: String,
        // Un'uscita lenta avviata: chi l'ha chiesta vuole smettere, anche se
        // l'onda finisce prima dell'attesa.
        leaving: Boolean,
        now: Long = System.currentTimeMillis(),
    ): WaveEnd? {
        val wave = currentWave()
        // Già a riva: due chiamate alla stessa scadenza (allarme e schermata).
        if (wave == 0 || isAshore()) return null
        val count = waveCount()
        val waveMinutes = prefs.getInt(KEY_WAVE_MINUTES, 0)
        val done = if (completed) wave else wave - 1
        val roundCompleted = completed && wave == count
        val goesOn = completed && !roundCompleted && !leaving && now - plannedEnd <= STALE_MILLIS

        val previous = history.byId(prefs.getLong(KEY_RECORD_ID, 0L))
        val record = (previous ?: SessionRecord(
            startTimeMs = startTime,
            plannedMinutes = waveMinutes * count,
            effectiveMinutes = 0,
            completedNaturally = false,
            origin = PauseOrigin.WAVES.name,
            waves = count,
        )).let {
            it.copy(
                effectiveMinutes = it.effectiveMinutes +
                    if (completed) waveMinutes else effectiveMinutes.coerceAtMost(waveMinutes),
                wavesDone = done,
                completedNaturally = roundCompleted,
                endReason = when {
                    roundCompleted -> EndReason.NATURAL
                    !completed -> reason
                    leaving -> EndReason.SLOW_EXIT
                    else -> EndReason.STOPPED
                },
            )
        }
        val id = if (previous == null) history.add(record) else record.id.also { history.update(record) }

        if (goesOn) {
            val breakMillis = prefs.getInt(KEY_BREAK_MINUTES, WavePlan().breakMinutes) * 60_000L
            // Dalla fine prevista, così il giro finisce all'ora detta in Home;
            // se ce ne si accorge tardi, i minuti liberi restano interi.
            val from = if (now - plannedEnd <= 60_000L) plannedEnd.coerceAtMost(now) else now
            prefs.edit {
                putLong(KEY_RECORD_ID, id)
                putLong(KEY_BREAK_END, from + breakMillis)
            }
        } else {
            clearRound()
        }
        return WaveEnd(id, record.effectiveMinutes, done, roundCompleted)
    }

    /** Dopo [recordWave], a Non disturbare già ripristinato: allarmi e avvisi. */
    internal fun afterWave(end: WaveEnd) {
        val breakEnd = breakEndMillis()
        if (breakEnd > 0L) {
            alarms.arm(breakEnd)
            AppBlockerAccessibilityService.onPauseUpcoming(breakEnd)
            WaveNotifications.ashore(context, currentWave() + 1, waveCount(), breakEnd)
        } else if (end.completed) {
            WaveNotifications.finished(context, end.wavesDone, end.calmMinutes)
        }
    }

    /** All'apertura, al riavvio, al cambio d'ora: riarma o recupera (vedi [AppScheduler]). */
    fun reconcile() {
        if (currentWave() == 0) return
        // Chiude da sola un'onda scaduta, e può quindi portarci a riva.
        if (session.isSessionActive()) return
        // Orologio spostato indietro: i minuti liberi restano al massimo quelli scelti.
        val latest = System.currentTimeMillis() + prefs.getInt(KEY_BREAK_MINUTES, WavePlan().breakMinutes) * 60_000L
        if (breakEndMillis() > latest) prefs.edit { putLong(KEY_BREAK_END, latest) }
        val breakEnd = breakEndMillis()
        when {
            breakEnd == 0L -> clearRound() // un giro senza onda né riva non esiste
            System.currentTimeMillis() >= breakEnd -> onBreakOver()
            else -> alarms.arm(breakEnd)
        }
    }

    private fun leaveShore() {
        prefs.edit { remove(KEY_BREAK_END) }
        alarms.cancel()
        AppBlockerAccessibilityService.onPauseUpcoming(0L)
        WaveNotifications.cancel(context)
    }

    private fun clearRound() = prefs.edit {
        listOf(KEY_WAVE, KEY_COUNT, KEY_WAVE_MINUTES, KEY_BREAK_MINUTES, KEY_PROFILE, KEY_BREAK_END, KEY_RECORD_ID)
            .forEach { remove(it) }
    }

    companion object {
        private const val PREFS_NAME = "calm_otter_waves"
        private const val KEY_PLAN_WAVE = "plan_wave_minutes"
        private const val KEY_PLAN_BREAK = "plan_break_minutes"
        private const val KEY_PLAN_COUNT = "plan_count"
        private const val KEY_SELECTED = "selected"
        private const val KEY_WAVE = "wave"
        private const val KEY_COUNT = "count"
        private const val KEY_WAVE_MINUTES = "wave_minutes"
        private const val KEY_BREAK_MINUTES = "break_minutes"
        private const val KEY_PROFILE = "profile_id"
        private const val KEY_BREAK_END = "break_end"
        private const val KEY_RECORD_ID = "record_id"

        /** Oltre questo ritardo il giro non riprende. */
        internal const val STALE_MILLIS = 15 * 60_000L
        private const val EARLY_SLACK_MILLIS = 2_000L

        /** L'istanza dell'app: vive in [AppGraph], una per Application (vedi CalmOtterApplication). */
        fun getInstance(context: Context): WaveManager = context.appGraph.waveManager
    }
}

/** Onda e totale in un solo numero, per il dettaglio dell'origine ([SessionManager.originDetail]). */
internal fun waveDetail(wave: Int, count: Int): Int = wave * 100 + count

/** I due allarmi a riva: un minuto prima di ripartire, e la ripartenza. */
internal class WaveAlarms(private val context: Context) {
    private val am get() = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun arm(breakEnd: Long) {
        val headsUp = breakEnd - HEADS_UP_MILLIS
        if (headsUp > System.currentTimeMillis()) {
            ScheduleAlarms.set(am, headsUp, pendingIntent(WaveReceiver.ACTION_HEADS_UP, AlarmIds.WAVE_HEADS_UP))
        }
        ScheduleAlarms.set(am, breakEnd, pendingIntent(WaveReceiver.ACTION_START, AlarmIds.WAVE_START))
    }

    fun cancel() {
        am.cancel(pendingIntent(WaveReceiver.ACTION_HEADS_UP, AlarmIds.WAVE_HEADS_UP))
        am.cancel(pendingIntent(WaveReceiver.ACTION_START, AlarmIds.WAVE_START))
    }

    private fun pendingIntent(action: String, code: Int) = PendingIntent.getBroadcast(
        context, code, Intent(context, WaveReceiver::class.java).setAction(action),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private companion object {
        const val HEADS_UP_MILLIS = 60_000L
    }
}

/** Gli allarmi a riva e "Riparti ora" dalla notifica. */
class WaveReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val waves = WaveManager.getInstance(context)
        when (intent.action) {
            ACTION_HEADS_UP -> if (waves.isAshore()) {
                WaveNotifications.headsUp(context, waves.currentWave() + 1, waves.waveCount(), waves.breakEndMillis())
            }
            ACTION_START -> waves.onBreakOver()
            ACTION_START_NOW -> waves.startNextWave()
        }
    }

    companion object {
        const val ACTION_HEADS_UP = "com.calmotter.app.action.WAVE_HEADS_UP"
        const val ACTION_START = "com.calmotter.app.action.WAVE_START"
        const val ACTION_START_NOW = "com.calmotter.app.action.WAVE_START_NOW"
    }
}

/**
 * Le tre notifiche delle onde, una alla volta (stesso id): a riva, si
 * riparte, finito. Con Calm Otter a schermo non servono: lo dice già lui.
 * A differenza delle altre dell'app si fanno sentire, perché dicono quando
 * si può riprendere in mano il telefono e quando si sta per riposarlo.
 */
internal object WaveNotifications {
    private const val CHANNEL_ID = "calm_otter_waves"
    private const val NOTIFICATION_ID = 3998

    fun ashore(context: Context, next: Int, count: Int, breakEnd: Long) {
        val minutes = minutesLeft(breakEnd, System.currentTimeMillis())
        val startNow = PendingIntent.getBroadcast(
            context, AlarmIds.WAVE_START_NOW,
            Intent(context, WaveReceiver::class.java).setAction(WaveReceiver.ACTION_START_NOW),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        post(
            context,
            title = context.resources.getQuantityString(R.plurals.waves_notification_ashore, minutes, minutes),
            text = context.getString(R.string.waves_next_at, clockTime(breakEnd), next, count),
            timeoutAt = breakEnd,
        ) { addAction(0, context.getString(R.string.waves_start_now), startNow) }
    }

    fun headsUp(context: Context, next: Int, count: Int, breakEnd: Long) = post(
        context,
        title = context.getString(R.string.waves_notification_soon, next, count),
        text = context.getString(R.string.waves_notification_soon_text),
        timeoutAt = breakEnd,
    )

    fun finished(context: Context, waves: Int, calmMinutes: Int) = post(
        context,
        title = wavesOfCalm(context, waves, calmMinutes),
        text = context.getString(R.string.closing_question),
        open = Intent(context, ClosingMomentActivity::class.java),
    )

    fun cancel(context: Context) = NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)

    private fun post(
        context: Context,
        title: String,
        text: String,
        timeoutAt: Long? = null,
        open: Intent = Intent(context, MainActivity::class.java),
        extra: NotificationCompat.Builder.() -> Unit = {},
    ) {
        if (AppForeground.isForeground) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_ID, context.getString(R.string.waves_name), NotificationManager.IMPORTANCE_DEFAULT)
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_waves)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(
                PendingIntent.getActivity(
                    context, AlarmIds.WAVE_START_NOW, open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
            )
            .setAutoCancel(true)
            .apply {
                if (timeoutAt != null) setTimeoutAfter((timeoutAt - System.currentTimeMillis()).coerceAtLeast(1L))
                extra()
            }
            .build()
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }
}

/** Minuti che restano, arrotondati per eccesso: "0 minuti liberi" non vuol dire niente. */
internal fun minutesLeft(until: Long, now: Long): Int = bubbleMinutes(until, now)

/** L'ora come la scrive il telefono (12 o 24 ore). */
internal fun clockTime(at: Long): String = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(at))

/** "4 onde". */
fun waveCountWords(context: Context, count: Int): String =
    context.resources.getQuantityString(R.plurals.waves_count, count, count)

/** "4 onde da 25 minuti". */
fun wavePlanWords(context: Context, plan: WavePlan): String =
    context.getString(R.string.waves_plan, waveCountWords(context, plan.count), durationWords(context, plan.waveMinutes))

/** "4 onde, 1 ora e 40 minuti di calma". */
fun wavesOfCalm(context: Context, waves: Int, calmMinutes: Int): String =
    context.getString(R.string.waves_of_calm, waveCountWords(context, waves), durationWords(context, calmMinutes))
