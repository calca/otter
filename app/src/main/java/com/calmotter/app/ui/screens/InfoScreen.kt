package com.calmotter.app.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.calmotter.app.BuildConfig
import com.calmotter.app.R
import com.calmotter.app.Share
import com.calmotter.app.ui.theme.muted

/**
 * Info e supporto: voto, inviti, il progetto open source e la versione. Era
 * in fondo alle Impostazioni (due sezioni e il piè di pagina); dal
 * 2026-12-10 è una pagina a parte, una riga nelle Impostazioni, perché la
 * pagina era diventata troppo lunga. Le sezioni restano quelle di Caravella.
 */
@Composable
fun InfoScreen(
    onOpenSource: () -> Unit,
    onFeedback: () -> Unit = {},
    onRate: () -> Unit = {},
    onSupport: () -> Unit = {},
    onDeveloperSite: () -> Unit = {},
    onLicense: () -> Unit = {},
    // Per gli screenshot test: in CI cambia a ogni run.
    versionName: String = BuildConfig.VERSION_NAME,
    versionCode: Int = BuildConfig.VERSION_CODE,
) {
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .pageWidth()
            .padding(horizontal = PageMargin, vertical = 24.dp),
    ) {
        // Info e piè di pagina come in Caravella, l'altra app di duea.page:
        // stesse sezioni, stesse voci, stesso piè di pagina, così chi usa
        // tutte e due ritrova le cose allo stesso posto.
        SectionLabel(stringResource(R.string.settings_app_section), topPadding = 0.dp)
        InfoCard {
            // La scheda su Play, per chi vuole lasciare un voto. Una riga che
            // si tocca se si vuole, non il popup di valutazione di Google: è
            // una libreria chiusa in più, e un'interruzione decisa dall'app.
            InfoLinkRow(
                label = stringResource(R.string.settings_info_rate),
                subtitle = stringResource(R.string.settings_info_rate_subtitle),
                onClick = onRate,
            )
            InfoDivider()
            // Non un link esterno: apre il menu di condivisione (vedi Share).
            InfoLinkRow(
                label = stringResource(R.string.settings_info_recommend),
                subtitle = stringResource(R.string.settings_info_recommend_subtitle),
                onClick = { Share.invite(context) },
                external = false,
            )
        }

        SectionLabel(stringResource(R.string.settings_open_source_section))
        InfoCard {
            InfoLinkRow(
                label = stringResource(R.string.settings_info_support),
                subtitle = stringResource(R.string.settings_info_support_subtitle),
                onClick = onSupport,
            )
            InfoDivider()
            InfoLinkRow(
                label = stringResource(R.string.settings_info_source),
                subtitle = stringResource(R.string.settings_info_source_subtitle),
                onClick = onOpenSource,
            )
            InfoDivider()
            // Apre una segnalazione su GitHub già compilata (InfoActivity.feedbackUrl).
            InfoLinkRow(
                label = stringResource(R.string.settings_info_feedback),
                subtitle = stringResource(R.string.settings_info_feedback_subtitle),
                onClick = onFeedback,
            )
        }

        // Piè di pagina. La versione non è decorazione: da quando la CI
        // timbra versionCode e patch col numero di run (vedi
        // app/build.gradle.kts), questa riga è l'unico modo, telefono alla
        // mano, di sapere quale build si sta usando — durante il debug di un
        // bug su S22 si è persa mezz'ora proprio perché due APK diverse si
        // dichiaravano identiche. Per questo, a differenza di Caravella,
        // tiene anche il numero di build.
        Text(
            text = stringResource(
                R.string.settings_version,
                versionName,
                versionCode,
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.muted(0.6f),
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 28.dp)
        )
        Row(
            modifier = Modifier.align(Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FooterLink(stringResource(R.string.settings_footer_made_by), onDeveloperSite)
            Text(
                text = "·",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.muted(0.6f),
                modifier = Modifier.clearAndSetSemantics {},
            )
            FooterLink(stringResource(R.string.settings_footer_license), onLicense)
        }
    }
}
