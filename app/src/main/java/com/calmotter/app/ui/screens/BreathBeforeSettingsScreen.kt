package com.calmotter.app.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.calmotter.app.BREATH_GRACE_OPTIONS
import com.calmotter.app.BreathBeforeRule
import com.calmotter.app.R
import com.calmotter.app.ui.theme.muted

/**
 * Un respiro prima (specs/breath-before/), sul modello di "Dopo un uso
 * lungo": l'interruttore, poi le app e quanto aspetta prima di chiedere di
 * nuovo. Si salva a ogni modifica e non c'è password: è una spinta che ci si
 * dà da soli, non un patto.
 *
 * [appNames] sono i nomi delle app scelte, già letti dall'Activity.
 */
@Composable
fun BreathBeforeSettingsScreen(
    rule: BreathBeforeRule,
    appNames: List<String>,
    accessibilityOn: Boolean,
    onChange: (BreathBeforeRule) -> Unit,
    onPickApps: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = PageMargin, vertical = 16.dp),
    ) {
        Text(
            text = stringResource(R.string.breath_before_explain),
            color = MaterialTheme.colorScheme.muted(0.75f),
            modifier = Modifier.padding(bottom = 16.dp),
        )
        if (!accessibilityOn) {
            Text(
                text = stringResource(R.string.breath_before_needs_permissions),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(bottom = 16.dp),
            )
        }

        EditorCard {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                SwitchRow(
                    label = stringResource(R.string.breath_before_title),
                    hint = if (rule.enabled && appNames.isEmpty()) stringResource(R.string.breath_before_none) else null,
                    checked = rule.enabled,
                    onCheckedChange = { onChange(rule.copy(enabled = it)) },
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.ic_breath),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                )
            }
        }

        EditorCard(modifier = Modifier.padding(top = 16.dp)) {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                SettingsActionRow(
                    label = stringResource(R.string.breath_before_apps),
                    value = appsSummary(appNames) ?: stringResource(R.string.breath_before_none),
                    onClick = onPickApps,
                    icon = { RowIcon(Icons.AutoMirrored.Filled.List) },
                )
                CardDivider()
                OptionStepper(
                    label = stringResource(R.string.breath_before_grace),
                    options = BREATH_GRACE_OPTIONS,
                    value = rule.graceMinutes,
                    lessDescription = stringResource(R.string.breath_before_grace_less),
                    moreDescription = stringResource(R.string.breath_before_grace_more),
                    onChange = { onChange(rule.copy(graceMinutes = it)) },
                )
            }
        }

        Text(
            text = stringResource(R.string.breath_before_rules),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.muted(0.65f),
            modifier = Modifier.padding(top = 16.dp),
        )
    }
}

/** "Instagram, TikTok +1": le prime due per nome, le altre contate. */
internal fun appsSummary(names: List<String>): String? = when {
    names.isEmpty() -> null
    names.size <= 2 -> names.joinToString(", ")
    else -> names.take(2).joinToString(", ") + " +${names.size - 2}"
}
