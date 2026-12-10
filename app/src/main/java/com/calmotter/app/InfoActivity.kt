package com.calmotter.app

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.core.net.toUri
import com.calmotter.app.ui.screens.InfoScreen
import com.calmotter.app.ui.theme.CalmOtterTheme

// Repo pubblico su GitHub — unica fonte per link "codice sorgente",
// "licenza" (file LICENSE nello stesso repo) e "segnala un problema".
private const val GITHUB_REPO_URL = "https://github.com/calca/otter"
// Il sito dello sviluppatore (anche Caravella) e la pagina per sostenerlo:
// gli stessi link del piè di pagina e di "Offrimi un caffè" di Caravella.
private const val DEVELOPER_SITE_URL = "https://duea.page"
private const val SUPPORT_URL = "https://ko-fi.com/calca"
private const val STABLE_PACKAGE = "com.calmotter.app"
private const val PLAY_STORE_PACKAGE = "com.android.vending"

/**
 * Info e supporto, aperta dall'ultima riga delle Impostazioni: l'unico
 * punto dell'app che apre un browser esterno, sempre su un tocco
 * dell'utente (vedi CLAUDE.md, "no network calls").
 */
class InfoActivity : BaseActivity() {

    override val themeVariant = ThemeVariant.WITH_ACTION_BAR

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportActionBar?.apply {
            title = getString(R.string.settings_info_title)
            setDisplayHomeAsUpEnabled(true)
        }
        setContent {
            CalmOtterTheme(appTheme = ThemeManager.getTheme(this)) {
                InfoScreen(
                    onOpenSource = { openUrl(GITHUB_REPO_URL) },
                    onFeedback = { openUrl(feedbackUrl()) },
                    onRate = ::openPlayStoreListing,
                    onSupport = { openUrl(SUPPORT_URL) },
                    onDeveloperSite = { openUrl(DEVELOPER_SITE_URL) },
                    onLicense = { openUrl("$GITHUB_REPO_URL/blob/main/LICENSE") },
                )
            }
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    /**
     * "Segnala un problema": una issue GitHub con il modulo della beta
     * (.github/ISSUE_TEMPLATE/beta-feedback.yml), versione e telefono già
     * compilati. È il browser che apre la pagina su un tocco dell'utente:
     * l'app non manda nulla.
     */
    private fun feedbackUrl(): String {
        val version = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
        val device = "${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE}"
        return "$GITHUB_REPO_URL/issues/new".toUri().buildUpon()
            .appendQueryParameter("template", "beta-feedback.yml")
            .appendQueryParameter("version", version)
            .appendQueryParameter("device", device)
            .build().toString()
    }

    private fun openUrl(url: String) {
        startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
    }

    /**
     * La scheda di Calm Otter nell'app Play Store, dove si lascia il voto;
     * senza Play Store (o se non risponde), la stessa pagina sul web. Sempre
     * la versione stable, anche dalla beta, come [Share.PLAY_STORE_URL].
     */
    private fun openPlayStoreListing() {
        val market = Intent(Intent.ACTION_VIEW, "market://details?id=$STABLE_PACKAGE".toUri())
            .setPackage(PLAY_STORE_PACKAGE)
        runCatching { startActivity(market) }
            .onFailure { openUrl(Share.PLAY_STORE_URL) }
    }
}
