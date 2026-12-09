package com.calmotter.app

import android.os.Bundle
import android.view.MenuItem
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.calmotter.app.ui.screens.AllowedAppsScreen
import com.calmotter.app.ui.screens.AppItem
import com.calmotter.app.ui.theme.CalmOtterTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Le app di "Un respiro prima" (specs/breath-before/): la stessa lista dei
 * profili, senza suono né regola, e senza le app che non si possono
 * scegliere ([breathBeforeExcluded]). Si salva a ogni tocco.
 */
class BreathBeforeAppsActivity : BaseActivity() {

    override val themeVariant = ThemeVariant.WITH_ACTION_BAR

    private lateinit var manager: BreathBeforeManager
    private var isLoading by mutableStateOf(true)
    private var apps by mutableStateOf<List<AppItem>>(emptyList())
    private var loadJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportActionBar?.apply {
            title = getString(R.string.breath_before_apps)
            setDisplayHomeAsUpEnabled(true)
        }
        manager = BreathBeforeManager.getInstance(applicationContext)

        setContent {
            CalmOtterTheme(appTheme = ThemeManager.getTheme(this)) {
                AllowedAppsScreen(
                    isLoading = isLoading,
                    apps = apps,
                    onToggle = ::toggle,
                    onRefresh = ::refresh,
                    countText = { getString(R.string.breath_before_picked, it) },
                )
            }
        }
        refresh()
    }

    private fun refresh() {
        loadJob?.cancel()
        isLoading = true
        loadJob = lifecycleScope.launch {
            val selected = manager.rule().packages
            val excluded = breathBeforeExcluded(applicationContext)
            apps = withContext(Dispatchers.IO) { loadLauncherApps(applicationContext, selected, excluded) }
            isLoading = false
        }
    }

    private fun toggle(item: AppItem) {
        val rule = manager.rule()
        val packages = if (item.isAllowed) rule.packages - item.packageName else rule.packages + item.packageName
        manager.saveRule(rule.copy(packages = packages))
        apps = apps.map { if (it.packageName == item.packageName) it.copy(isAllowed = !item.isAllowed) else it }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            finish()
            return true
        }
        return super.onOptionsItemSelected(item)
    }
}
