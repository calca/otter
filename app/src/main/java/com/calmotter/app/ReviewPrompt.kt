package com.calmotter.app

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.edit
import androidx.core.net.toUri

/**
 * L'invito a lasciare una recensione (specs/closing-moment/, "Invito a
 * recensire"). A dicembre 2026 la scheda Play aveva zero voti e convertiva
 * il 5–8% delle visite: senza voti chi la trova non si fida.
 *
 * Compare **una volta sola**, alla fine del momento di chiusura della terza
 * pausa arrivata in fondo da sola ([EndReason.NATURAL]): a quel punto l'app
 * si conosce e la pausa è appena andata bene. Non dipende dalla risposta a
 * "Com'è andata?": chiedere il voto solo a chi ha risposto "Calma" sarebbe
 * scegliere chi recensisce, e Play lo vieta. Solo se l'app viene dal Play
 * Store: chi l'ha presa da F-Droid o da GitHub non ha lì una scheda da votare.
 * Niente rete: il tocco apre la scheda nell'app Play Store, come "Valuta
 * Calm Otter" in Info e supporto.
 */
object ReviewPrompt {
    private const val PREFS = "calm_otter_ui"
    private const val KEY_SHOWN = "review_prompt_shown"

    /** Le pause completate che servono prima di chiedere. */
    const val COMPLETED_PAUSES = 3

    private const val STABLE_PACKAGE = "com.calmotter.app"
    internal const val PLAY_STORE_PACKAGE = "com.android.vending"

    fun shouldAsk(context: Context, history: List<SessionRecord>): Boolean =
        !prefs(context).getBoolean(KEY_SHOWN, false) &&
            history.count { it.endReason == EndReason.NATURAL } >= COMPLETED_PAUSES &&
            isFromPlayStore(context)

    /** Segnato appena il dialogo compare: non torna, comunque si risponda. */
    fun markShown(context: Context) = prefs(context).edit { putBoolean(KEY_SHOWN, true) }

    /**
     * La scheda di Calm Otter nell'app Play Store, dove si lascia il voto;
     * senza Play Store (o se non risponde), la stessa pagina sul web. Sempre
     * la versione stable, anche dalla beta, come [Share.PLAY_STORE_URL].
     */
    fun openPlayStoreListing(context: Context) {
        val market = Intent(Intent.ACTION_VIEW, "market://details?id=$STABLE_PACKAGE".toUri())
            .setPackage(PLAY_STORE_PACKAGE)
        runCatching { context.startActivity(market) }
            .onFailure { context.startActivity(Intent(Intent.ACTION_VIEW, Share.PLAY_STORE_URL.toUri())) }
    }

    private fun isFromPlayStore(context: Context): Boolean = runCatching {
        val pm = context.packageManager
        val installer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            pm.getInstallSourceInfo(context.packageName).installingPackageName
        } else {
            @Suppress("DEPRECATION")
            pm.getInstallerPackageName(context.packageName)
        }
        installer == PLAY_STORE_PACKAGE
    }.getOrDefault(false)

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
