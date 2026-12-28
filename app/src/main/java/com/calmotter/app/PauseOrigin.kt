package com.calmotter.app

import android.content.Context

/**
 * Da dove è partita la pausa in corso. Le pause che nessuno ha avviato in
 * quel momento (programmata, a sorpresa, dopo troppo uso) arrivano senza un
 * gesto dell'utente, e la schermata di blocco identica a quella di una pausa
 * avviata a mano lasciava sorpresi senza un perché (segnalato): l'origine
 * prende il posto di "In pausa" nell'etichetta di stato e nel titolo della
 * notifica fissa, e all'arrivo dà un benvenuto (vedi
 * [SessionManager.consumeArrivalWelcome]). Vedi specs/pause-origin/.
 *
 * [detail] dipende dall'origine: l'ora d'inizio della pausa programmata (in
 * minuti dal mezzanotte, quella che l'utente ha impostato, non l'ora reale
 * di partenza, che con allarmi inesatti può slittare), i minuti di schermo
 * della regola d'uso; 0 per le altre.
 */
enum class PauseOrigin {
    MANUAL,
    SCHEDULED,
    SURPRISE,
    USAGE,
    // Scelta da "Un respiro prima" (specs/breath-before/) al posto di
    // un'app: l'ha avviata l'utente, ma vale la pena dirlo, nella pausa e
    // poi in Cronologia. Senza dire quale app.
    BREATH,
    // Le due pause fisse di "Sonno e risveglio" (specs/sleep-pauses/).
    BEDTIME,
    WAKE,
    // Un'onda di "Onde" (specs/waves/). detail: onda e totale, vedi waveDetail().
    WAVES;

    /** Arriva con un benvenuto: tutte tranne quella avviata a mano. */
    val isAutomatic: Boolean get() = this != MANUAL

    /** Il benvenuto di una pausa: la prima onda l'ha avviata l'utente, le altre arrivano da sole. */
    fun welcomes(detail: Int): Boolean = if (this == WAVES) detail / 100 > 1 else isAutomatic

    /** "Pausa delle 21:00", "Pausa a sorpresa"…; null per una pausa avviata a mano. */
    fun label(context: Context, detail: Int): String? = when (this) {
        MANUAL -> null
        // Lo stesso formato della lista delle pause programmate: l'ora come
        // l'utente l'ha impostata. A sorpresa l'ora non si dice, come nel preavviso.
        SCHEDULED -> context.getString(R.string.pause_origin_scheduled, "%02d:%02d".format(detail / 60, detail % 60))
        SURPRISE -> context.getString(R.string.pause_origin_surprise)
        USAGE -> context.getString(R.string.pause_origin_usage, durationWords(context, detail))
        BREATH -> context.getString(R.string.pause_origin_breath)
        BEDTIME -> context.getString(R.string.pause_origin_bedtime)
        WAKE -> context.getString(R.string.pause_origin_wake)
        WAVES -> context.getString(R.string.waves_label, detail / 100, detail % 100)
    }

    /** Luna, sole o onde accanto al nome, per distinguerle a colpo d'occhio; 0 per le altre. */
    val iconRes: Int
        get() = when (this) {
            BEDTIME -> R.drawable.ic_moon
            WAKE -> R.drawable.ic_wake
            WAVES -> R.drawable.ic_waves
            else -> 0
        }

    /** La frase dell'otter all'arrivo di una pausa automatica; 0 per una avviata a mano. */
    val welcomeRes: Int
        get() = when (this) {
            MANUAL -> 0
            SCHEDULED -> R.string.pause_welcome_scheduled
            SURPRISE -> R.string.pause_welcome_surprise
            USAGE -> R.string.pause_welcome_usage
            BREATH -> R.string.pause_welcome_breath
            BEDTIME -> R.string.pause_welcome_bedtime
            WAKE -> R.string.pause_welcome_wake
            WAVES -> R.string.pause_welcome_waves
        }

    companion object {
        fun fromName(name: String?): PauseOrigin = entries.firstOrNull { it.name == name } ?: MANUAL
    }
}
