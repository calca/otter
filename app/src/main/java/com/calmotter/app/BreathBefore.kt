package com.calmotter.app

import android.content.Context
import androidx.core.content.edit
import java.time.LocalDate

/**
 * Un respiro prima (specs/breath-before/): fuori da una pausa, aprire una
 * delle app scelte mostra prima un respiro, poi "Lascia stare" / "Apri" /
 * "Pausa di 10 minuti". Qui la parte pura (quando mostrarlo, cosa ricordare)
 * e il suo salvataggio; il collegamento sta in [AppBlockerAccessibilityService]
 * e la schermata in [BreathBeforeActivity].
 */

/** Quanto aspetta, dopo "Apri", prima di chiedere di nuovo per la stessa app. */
internal val BREATH_GRACE_OPTIONS = listOf(5, 10, 30)
internal const val BREATH_GRACE_DEFAULT = 10

/** La pausa che "Pausa di 10 minuti" avvia: quella del respiro. */
internal const val BREATH_PAUSE_MINUTES = 10

/**
 * Il margine libero di ogni app scelta, prima del primo respiro del giorno:
 * nessuno, qualche apertura o qualche minuto. Una regola alla volta.
 */
enum class BreathAllowance { NONE, OPENS, MINUTES }

internal val BREATH_FREE_OPENS_OPTIONS = listOf(1, 3, 5)
internal const val BREATH_FREE_OPENS_DEFAULT = 3
internal val BREATH_FREE_MINUTES_OPTIONS = listOf(5, 15, 30)
internal const val BREATH_FREE_MINUTES_DEFAULT = 15

data class BreathBeforeRule(
    val enabled: Boolean = false,
    val packages: Set<String> = emptySet(),
    val graceMinutes: Int = BREATH_GRACE_DEFAULT,
    val allowance: BreathAllowance = BreathAllowance.NONE,
    val freeOpens: Int = BREATH_FREE_OPENS_DEFAULT,
    val freeMinutes: Int = BREATH_FREE_MINUTES_DEFAULT,
)

/**
 * Cosa si ricorda, e solo per le app scelte: quante volte oggi il respiro è
 * comparso ([counts]), fino a quando un'app è "aperta per scelta"
 * ([graceUntil]) e, per il margine libero, quante volte è stata aperta
 * ([opens]) e quanto tempo ci si è passato ([usedMillis]). Un [day] diverso
 * da oggi vale come stato vuoto: a mezzanotte si riparte.
 */
data class BreathBeforeState(
    val day: Long = 0L,
    val counts: Map<String, Int> = emptyMap(),
    val graceUntil: Map<String, Long> = emptyMap(),
    val opens: Map<String, Int> = emptyMap(),
    val usedMillis: Map<String, Long> = emptyMap(),
) {
    /** Lo stato valido per [today]: vuoto se è di un altro giorno. */
    fun forDay(today: Long): BreathBeforeState =
        if (day == today) this else BreathBeforeState(day = today)

    /** Solo le app ancora scelte: un'app tolta dalla lista non lascia traccia. */
    fun keepOnly(packages: Set<String>): BreathBeforeState = copy(
        counts = counts.filterKeys { it in packages },
        graceUntil = graceUntil.filterKeys { it in packages },
        opens = opens.filterKeys { it in packages },
        usedMillis = usedMillis.filterKeys { it in packages },
    )
}

/** Le regole, senza Android: provate da sole in BreathBeforeGateTest. */
internal object BreathBeforeGate {

    /**
     * Mostrare il respiro per [pkg], adesso? (La pausa attiva la esclude il
     * chiamante.) L'apertura in corso va già contata con [onOpened].
     */
    fun shouldShow(pkg: String, rule: BreathBeforeRule, state: BreathBeforeState, now: Long, today: Long): Boolean {
        if (!rule.enabled || pkg !in rule.packages) return false
        val current = state.forDay(today)
        if (withinAllowance(pkg, rule, current)) return false
        return now >= (current.graceUntil[pkg] ?: 0L)
    }

    /**
     * Ancora nel margine libero? Le prime [BreathBeforeRule.freeOpens]
     * aperture del giorno, o finché il tempo passato oggi nell'app resta
     * sotto [BreathBeforeRule.freeMinutes]. A minuti si guarda solo
     * all'apertura: chi è già dentro non viene interrotto.
     */
    private fun withinAllowance(pkg: String, rule: BreathBeforeRule, current: BreathBeforeState): Boolean =
        when (rule.allowance) {
            BreathAllowance.NONE -> false
            BreathAllowance.OPENS -> (current.opens[pkg] ?: 0) <= rule.freeOpens
            BreathAllowance.MINUTES -> (current.usedMillis[pkg] ?: 0L) < rule.freeMinutes * 60_000L
        }

    /** [pkg] è appena stata aperta: un'apertura in più oggi, solo se è scelta e conta. */
    fun onOpened(pkg: String, rule: BreathBeforeRule, state: BreathBeforeState, today: Long): BreathBeforeState {
        if (!rule.enabled || pkg !in rule.packages || rule.allowance != BreathAllowance.OPENS) return state
        val current = state.forDay(today).keepOnly(rule.packages)
        return current.copy(opens = current.opens + (pkg to (current.opens[pkg] ?: 0) + 1))
    }

    /** [millis] passati in [pkg]: si sommano a oggi, solo se è scelta e il margine è a minuti. */
    fun onUsed(pkg: String, millis: Long, rule: BreathBeforeRule, state: BreathBeforeState, today: Long): BreathBeforeState {
        if (!rule.enabled || pkg !in rule.packages || rule.allowance != BreathAllowance.MINUTES || millis <= 0) return state
        val current = state.forDay(today).keepOnly(rule.packages)
        return current.copy(usedMillis = current.usedMillis + (pkg to (current.usedMillis[pkg] ?: 0L) + millis))
    }

    /** Il respiro è comparso: una volta in più oggi. */
    fun onShown(pkg: String, rule: BreathBeforeRule, state: BreathBeforeState, today: Long): BreathBeforeState {
        val current = state.forDay(today).keepOnly(rule.packages)
        return current.copy(counts = current.counts + (pkg to (current.counts[pkg] ?: 0) + 1))
    }

    /** "Apri": per [BreathBeforeRule.graceMinutes] quell'app non chiede di nuovo. */
    fun onOpen(pkg: String, rule: BreathBeforeRule, state: BreathBeforeState, now: Long, today: Long): BreathBeforeState {
        val current = state.forDay(today).keepOnly(rule.packages)
        return current.copy(graceUntil = current.graceUntil + (pkg to now + rule.graceMinutes * 60_000L))
    }

    /** Quante volte oggi, per la riga "Instagram, 4 volte oggi". */
    fun countToday(pkg: String, state: BreathBeforeState, today: Long): Int =
        state.forDay(today).counts[pkg] ?: 0
}

/**
 * Il tratto di tempo in corso in un'app scelta, per il margine a minuti. Solo
 * in memoria: [switchTo] a ogni cambio d'app (o schermo spento, con `null`)
 * chiude il tratto precedente e lo restituisce, da sommare con
 * [BreathBeforeGate.onUsed]. Se il processo muore si perde al più un tratto.
 */
internal class BreathUsageClock {
    private var pkg: String? = null
    private var since = 0L

    fun switchTo(newPkg: String?, at: Long): Pair<String, Long>? {
        val closed = pkg?.let { p -> (at - since).takeIf { it > 0 }?.let { p to it } }
        pkg = newPkg
        since = at
        return closed
    }
}

/**
 * Le app che non si possono scegliere: Calm Otter (tutte e due le versioni),
 * Telefono, il launcher e Impostazioni. Fermare il launcher o Impostazioni
 * con un respiro renderebbe il telefono scomodo senza fermare nessun gesto
 * automatico.
 */
internal fun breathBeforeExcluded(context: Context): Set<String> {
    val ownBase = context.packageName.removeSuffix(".beta")
    val home = context.packageManager.resolveActivity(
        android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_HOME),
        0,
    )?.activityInfo?.packageName
    return setOfNotNull(ownBase, "$ownBase.beta", dialerPackageName(context), home, SETTINGS_PACKAGE)
}

private const val SETTINGS_PACKAGE = "com.android.settings"

/** Regola e stato, in SharedPreferences semplici. Uno per app, in [AppGraph]. */
class BreathBeforeManager internal constructor(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun rule(): BreathBeforeRule = BreathBeforeRule(
        enabled = prefs.getBoolean(KEY_ENABLED, false),
        packages = prefs.getStringSet(KEY_PACKAGES, emptySet()).orEmpty().toSet(),
        graceMinutes = prefs.getInt(KEY_GRACE, BREATH_GRACE_DEFAULT).takeIf { it in BREATH_GRACE_OPTIONS }
            ?: BREATH_GRACE_DEFAULT,
        allowance = BreathAllowance.entries.firstOrNull { it.name == prefs.getString(KEY_ALLOWANCE, null) }
            ?: BreathAllowance.NONE,
        freeOpens = prefs.getInt(KEY_FREE_OPENS, BREATH_FREE_OPENS_DEFAULT).takeIf { it in BREATH_FREE_OPENS_OPTIONS }
            ?: BREATH_FREE_OPENS_DEFAULT,
        freeMinutes = prefs.getInt(KEY_FREE_MINUTES, BREATH_FREE_MINUTES_DEFAULT)
            .takeIf { it in BREATH_FREE_MINUTES_OPTIONS } ?: BREATH_FREE_MINUTES_DEFAULT,
    )

    fun saveRule(rule: BreathBeforeRule) {
        prefs.edit {
            putBoolean(KEY_ENABLED, rule.enabled)
            putStringSet(KEY_PACKAGES, rule.packages)
            putInt(KEY_GRACE, rule.graceMinutes)
            putString(KEY_ALLOWANCE, rule.allowance.name)
            putInt(KEY_FREE_OPENS, rule.freeOpens)
            putInt(KEY_FREE_MINUTES, rule.freeMinutes)
        }
        // Un'app tolta dalla lista non lascia conteggi né attese.
        saveState(state().keepOnly(rule.packages))
    }

    fun state(): BreathBeforeState = BreathBeforeState(
        day = prefs.getLong(KEY_DAY, 0L),
        counts = decode(prefs.getString(KEY_COUNTS, null)).mapValues { it.value.toInt() },
        graceUntil = decode(prefs.getString(KEY_GRACE_UNTIL, null)),
        opens = decode(prefs.getString(KEY_OPENS, null)).mapValues { it.value.toInt() },
        usedMillis = decode(prefs.getString(KEY_USED, null)),
    )

    private fun saveState(state: BreathBeforeState) = prefs.edit {
        putLong(KEY_DAY, state.day)
        putString(KEY_COUNTS, encode(state.counts.mapValues { it.value.toLong() }))
        putString(KEY_GRACE_UNTIL, encode(state.graceUntil))
        putString(KEY_OPENS, encode(state.opens.mapValues { it.value.toLong() }))
        putString(KEY_USED, encode(state.usedMillis))
    }

    fun shouldShow(pkg: String, now: Long = System.currentTimeMillis(), today: LocalDate = LocalDate.now()): Boolean =
        BreathBeforeGate.shouldShow(pkg, rule(), state(), now, today.toEpochDay())

    /**
     * [pkg] è appena stata aperta: conta l'apertura e, se tocca al respiro,
     * lo segna come mostrato. Ritorna quante volte oggi (questa compresa), o
     * `null` se il respiro non va mostrato.
     */
    fun onAppOpened(pkg: String, now: Long = System.currentTimeMillis(), today: LocalDate = LocalDate.now()): Int? {
        val rule = rule()
        val opened = BreathBeforeGate.onOpened(pkg, rule, state(), today.toEpochDay())
        saveState(opened)
        if (!BreathBeforeGate.shouldShow(pkg, rule, opened, now, today.toEpochDay())) return null
        return recordShown(pkg, today)
    }

    /** Tempo passato in [pkg], per il margine a minuti. */
    fun addUsage(pkg: String, millis: Long, today: LocalDate = LocalDate.now()) {
        val rule = rule()
        if (rule.allowance != BreathAllowance.MINUTES || pkg !in rule.packages) return
        saveState(BreathBeforeGate.onUsed(pkg, millis, rule, state(), today.toEpochDay()))
    }

    /** Segna il respiro come mostrato e ritorna quante volte oggi, questa compresa. */
    fun recordShown(pkg: String, today: LocalDate = LocalDate.now()): Int {
        val updated = BreathBeforeGate.onShown(pkg, rule(), state(), today.toEpochDay())
        saveState(updated)
        return BreathBeforeGate.countToday(pkg, updated, today.toEpochDay())
    }

    fun recordOpen(pkg: String, now: Long = System.currentTimeMillis(), today: LocalDate = LocalDate.now()) {
        saveState(BreathBeforeGate.onOpen(pkg, rule(), state(), now, today.toEpochDay()))
    }

    companion object {
        private const val PREFS_NAME = "calm_otter_breath_before"
        private const val KEY_ENABLED = "enabled"
        private const val KEY_PACKAGES = "packages"
        private const val KEY_GRACE = "grace_minutes"
        private const val KEY_DAY = "day"
        private const val KEY_COUNTS = "counts"
        private const val KEY_GRACE_UNTIL = "grace_until"
        private const val KEY_ALLOWANCE = "allowance"
        private const val KEY_FREE_OPENS = "free_opens"
        private const val KEY_FREE_MINUTES = "free_minutes"
        private const val KEY_OPENS = "opens"
        private const val KEY_USED = "used_millis"

        // "pkg=valore" separati da a-capo: i nomi di pacchetto non hanno né
        // "=" né a-capo.
        internal fun encode(map: Map<String, Long>): String =
            map.entries.joinToString("\n") { "${it.key}=${it.value}" }

        internal fun decode(raw: String?): Map<String, Long> =
            raw.orEmpty().lineSequence()
                .mapNotNull { line ->
                    val key = line.substringBefore('=', "")
                    val value = line.substringAfter('=', "").toLongOrNull()
                    if (key.isEmpty() || value == null) null else key to value
                }
                .toMap()

        fun getInstance(context: Context): BreathBeforeManager = context.appGraph.breathBeforeManager
    }
}
