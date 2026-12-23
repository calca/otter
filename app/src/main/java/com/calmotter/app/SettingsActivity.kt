package com.calmotter.app

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.calmotter.app.ui.screens.SettingsScreen
import com.calmotter.app.ui.theme.CalmOtterTheme

/**
 * Configurazione: personalizzazione (palette), stato di accessibilità/DND
 * (spostati qui dalla Home — vedi MainScreen.kt — perché
 * non bloccano l'avvio di una pausa, solo la sua applicazione più rigorosa,
 * e controllarli ogni volta che si apre l'app era percepito come fastidioso,
 * vedi home-and-settings/requirements.md), le due azioni protette da
 * password (cambio password, elenco app consentite), le preferenze non
 * critiche, e una riga verso [InfoActivity] (voto, link esterni, versione).
 *
 * A differenza della versione precedente di questa Activity, ora HA un
 * resumeSignal: lo stato di accessibilità/DND può cambiare mentre
 * l'utente è nelle Impostazioni di sistema (aperte da qui) e torna indietro
 * — stesso pattern di MainActivity/OnboardingActivity, dato che setContent
 * {} viene chiamato una sola volta in onCreate.
 */
class SettingsActivity : BaseActivity() {

    override val themeVariant = ThemeVariant.WITH_ACTION_BAR

    private lateinit var passwordManager: PasswordManager
    private lateinit var phraseManager: PhraseManager

    private var resumeSignal by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        supportActionBar?.apply {
            title = getString(R.string.settings_title)
            setDisplayHomeAsUpEnabled(true)
        }

        passwordManager = PasswordManager.getInstance(applicationContext)
        phraseManager = PhraseManager.getInstance(applicationContext)

        setContent {
            CalmOtterTheme(appTheme = ThemeManager.getTheme(this)) {
                SettingsScreen(
                    currentTheme = ThemeManager.getTheme(this),
                    partnerName = passwordManager.getPartnerName(),
                    passwordManager = passwordManager,
                    phraseManager = phraseManager,
                    resumeSignal = resumeSignal,
                    isAccessibilityServiceEnabled = { isAccessibilityServiceEnabled(this) },
                    isDndAccessGranted = { isDndAccessGranted(this) },
                    onGrantAccessibility = { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
                    onGrantDnd = { startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) },
                    onPickTheme = { theme -> pickTheme(theme) },
                    onManageAppsVerified = { startActivity(Intent(this, ProfilesActivity::class.java)) },
                    onScheduledPauses = { startActivity(Intent(this, ScheduledPausesActivity::class.java)) },
                    onSleepPauses = { startActivity(Intent(this, SleepPausesActivity::class.java)) },
                    onUsagePause = { startActivity(Intent(this, UsagePauseActivity::class.java)) },
                    onBreathBefore = { startActivity(Intent(this, BreathBeforeSettingsActivity::class.java)) },
                    onChangePassword = { startActivity(Intent(this, ChangePasswordActivity::class.java)) },
                    onInfo = { startActivity(Intent(this, InfoActivity::class.java)) },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        resumeSignal++
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    private fun pickTheme(theme: AppTheme) {
        if (ThemeManager.getTheme(this) == theme) return
        ThemeManager.setTheme(this, theme)
        // Ricrea l'activity per applicare il nuovo tema immediatamente
        recreate()
    }
}
