package com.calmotter.app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import com.calmotter.app.ui.screens.BreathBeforeScreen
import com.calmotter.app.ui.theme.CalmOtterTheme
import java.lang.ref.WeakReference

/**
 * Un respiro prima (specs/breath-before/), lanciata da
 * [AppBlockerAccessibilityService] quando fuori da una pausa si apre una
 * delle app scelte. L'app non viene chiusa, solo coperta: "Apri" chiude
 * questa schermata e l'app è lì sotto; "Lascia stare" (e indietro) va alla
 * Home; "Pausa di 10 minuti" avvia la pausa del respiro, e il blocco della
 * pausa prende il posto di questa schermata.
 */
class BreathBeforeActivity : BaseActivity() {

    private lateinit var targetPackage: String
    /** L'esito di questo respiro è già in Cronologia (vedi [record]). */
    private var recorded = false

    override fun onResume() {
        super.onResume()
        // Come BlockOverlayActivity: la finestra-ponte può andare via.
        AppBlockerAccessibilityService.notifyBlockScreenVisible()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        targetPackage = intent.getStringExtra(EXTRA_PACKAGE) ?: run { finish(); return }
        val count = intent.getIntExtra(EXTRA_COUNT, 1)
        val label = appLabel(this, targetPackage)
        current = WeakReference(this)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = letGo()
        })

        setContent {
            CalmOtterTheme(appTheme = ThemeManager.getTheme(this)) {
                BreathBeforeScreen(
                    appLabel = label,
                    countToday = count,
                    onLetGo = ::letGo,
                    onOpen = {
                        BreathBeforeManager.getInstance(applicationContext).recordOpen(targetPackage)
                        record(BreathOutcome.OPENED)
                        finish()
                    },
                    onPause = ::startPause,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Un'altra app scelta mentre questa schermata era già aperta: si
        // riparte da capo, con il suo nome e il suo conto.
        setIntent(intent)
        recreate()
    }

    override fun onDestroy() {
        if (current?.get() === this) current = null
        // Chiusa senza una scelta (Home, un'altra app, una pausa partita da
        // sé): l'app non si è aperta, quindi è un "lasciato stare". Non
        // quando la schermata si ricrea (un'altra app scelta, onNewIntent).
        if (!isChangingConfigurations && ::targetPackage.isInitialized) record(BreathOutcome.LET_GO)
        super.onDestroy()
    }

    /** Il respiro in Cronologia, una volta sola e senza l'app. */
    private fun record(outcome: String) {
        if (recorded) return
        recorded = true
        SessionHistoryManager.getInstance(applicationContext).addBreath(outcome)
    }

    private fun letGo() {
        record(BreathOutcome.LET_GO)
        startActivity(
            Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        finish()
    }

    /** Come il sasso da 10 minuti del widget: stessi controlli dei permessi. */
    private fun startPause() {
        val permissionsOk = BuildConfig.DEBUG ||
            (isAccessibilityServiceEnabled(this) && isDndAccessGranted(this))
        val sessionManager = SessionManager.getInstance(applicationContext)
        if (!permissionsOk) {
            startActivity(
                Intent(this, MainActivity::class.java)
                    .putExtra(MainActivity.EXTRA_SHOW_PERMISSIONS, true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            finish()
            return
        }
        record(BreathOutcome.PAUSED)
        if (!sessionManager.isSessionActive()) {
            sessionManager.startSession(
                BREATH_PAUSE_MINUTES,
                // Scelta al posto di un'app: non cambia la durata che la Home propone.
                rememberDuration = false,
                origin = PauseOrigin.BREATH,
            )
        }
        startActivity(
            Intent(this, BlockOverlayActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        )
        finish()
    }

    companion object {
        const val EXTRA_PACKAGE = "package"
        const val EXTRA_COUNT = "count"

        @Volatile private var current: WeakReference<BreathBeforeActivity>? = null

        fun intent(context: Context, pkg: String, count: Int): Intent =
            Intent(context, BreathBeforeActivity::class.java)
                .putExtra(EXTRA_PACKAGE, pkg)
                .putExtra(EXTRA_COUNT, count)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)

        /** Una pausa è partita: la pausa decide, il respiro si chiude. */
        fun closeIfOpen() {
            current?.get()?.let { activity -> activity.runOnUiThread { activity.finish() } }
        }

        /** Il nome dell'app, letto al momento e mai salvato. */
        internal fun appLabel(context: Context, pkg: String): String = try {
            val pm = context.packageManager
            pm.getApplicationInfo(pkg, 0).loadLabel(pm).toString()
        } catch (e: Exception) {
            pkg
        }
    }
}
