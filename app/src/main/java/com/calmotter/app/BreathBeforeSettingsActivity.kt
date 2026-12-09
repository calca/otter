package com.calmotter.app

import android.content.Intent
import android.os.Bundle
import android.view.MenuItem
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.calmotter.app.ui.screens.BreathBeforeSettingsScreen
import com.calmotter.app.ui.theme.CalmOtterTheme

/**
 * Impostazioni di "Un respiro prima" (specs/breath-before/). Senza password:
 * si accende, si spegne e si cambia liberamente.
 */
class BreathBeforeSettingsActivity : BaseActivity() {

    override val themeVariant = ThemeVariant.WITH_ACTION_BAR

    private lateinit var manager: BreathBeforeManager
    private var rule by mutableStateOf(BreathBeforeRule())
    private var appNames by mutableStateOf<List<String>>(emptyList())
    private var accessibilityOn by mutableStateOf(true)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportActionBar?.apply {
            title = getString(R.string.breath_before_title)
            setDisplayHomeAsUpEnabled(true)
        }
        manager = BreathBeforeManager.getInstance(applicationContext)

        setContent {
            CalmOtterTheme(appTheme = ThemeManager.getTheme(this)) {
                BreathBeforeSettingsScreen(
                    rule = rule,
                    appNames = appNames,
                    accessibilityOn = accessibilityOn,
                    onChange = { updated ->
                        manager.saveRule(updated)
                        rule = updated
                    },
                    onPickApps = { startActivity(Intent(this, BreathBeforeAppsActivity::class.java)) },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Le app si scelgono in un'altra pagina: al ritorno si rilegge.
        rule = manager.rule()
        appNames = rule.packages
            .map { BreathBeforeActivity.appLabel(this, it) }
            .sortedBy { it.lowercase() }
        accessibilityOn = BuildConfig.DEBUG || isAccessibilityServiceEnabled(this)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            finish()
            return true
        }
        return super.onOptionsItemSelected(item)
    }
}
