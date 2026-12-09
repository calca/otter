package com.calmotter.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.calmotter.app.BREATH_FREE_MINUTES_OPTIONS
import com.calmotter.app.BREATH_FREE_OPENS_OPTIONS
import com.calmotter.app.BREATH_GRACE_OPTIONS
import com.calmotter.app.BreathAllowance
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
                AllowanceChoice(rule = rule, onChange = onChange)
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

/**
 * Il margine libero prima del primo respiro del giorno, per ogni app: subito,
 * dopo qualche apertura o dopo qualche minuto. Una regola alla volta; sotto,
 * il contatore del valore e una riga che lo dice per intero.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AllowanceChoice(rule: BreathBeforeRule, onChange: (BreathBeforeRule) -> Unit) {
    Column(modifier = Modifier.padding(vertical = 12.dp)) {
        Text(
            text = stringResource(R.string.breath_before_allowance),
            color = MaterialTheme.colorScheme.onSurface,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 10.dp),
        ) {
            listOf(
                BreathAllowance.NONE to R.string.breath_before_allowance_none,
                BreathAllowance.OPENS to R.string.breath_before_allowance_opens,
                BreathAllowance.MINUTES to R.string.breath_before_allowance_minutes,
            ).forEach { (allowance, label) ->
                CalmPill(
                    label = stringResource(label),
                    selected = rule.allowance == allowance,
                    size = CalmPillSize.Small,
                    onClick = { onChange(rule.copy(allowance = allowance)) },
                )
            }
        }
        when (rule.allowance) {
            BreathAllowance.NONE -> Unit
            BreathAllowance.OPENS -> OptionStepper(
                label = stringResource(R.string.breath_before_free_opens),
                options = BREATH_FREE_OPENS_OPTIONS,
                value = rule.freeOpens,
                lessDescription = stringResource(R.string.breath_before_free_less),
                moreDescription = stringResource(R.string.breath_before_free_more),
                onChange = { onChange(rule.copy(freeOpens = it)) },
                valueLabel = { it.toString() },
                icon = { RowIcon(Icons.AutoMirrored.Filled.List) },
            )
            BreathAllowance.MINUTES -> OptionStepper(
                label = stringResource(R.string.breath_before_free_minutes),
                options = BREATH_FREE_MINUTES_OPTIONS,
                value = rule.freeMinutes,
                lessDescription = stringResource(R.string.breath_before_free_less),
                moreDescription = stringResource(R.string.breath_before_free_more),
                onChange = { onChange(rule.copy(freeMinutes = it)) },
            )
        }
        Text(
            text = when (rule.allowance) {
                BreathAllowance.NONE -> stringResource(R.string.breath_before_allowance_none_hint)
                BreathAllowance.OPENS ->
                    pluralStringResource(R.plurals.breath_before_allowance_opens_hint, rule.freeOpens, rule.freeOpens)
                BreathAllowance.MINUTES ->
                    pluralStringResource(R.plurals.breath_before_allowance_minutes_hint, rule.freeMinutes, rule.freeMinutes)
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.muted(0.65f),
            modifier = Modifier.padding(top = if (rule.allowance == BreathAllowance.NONE) 10.dp else 0.dp),
        )
    }
}

/** "Instagram, TikTok +1": le prime due per nome, le altre contate. */
internal fun appsSummary(names: List<String>): String? = when {
    names.isEmpty() -> null
    names.size <= 2 -> names.joinToString(", ")
    else -> names.take(2).joinToString(", ") + " +${names.size - 2}"
}
