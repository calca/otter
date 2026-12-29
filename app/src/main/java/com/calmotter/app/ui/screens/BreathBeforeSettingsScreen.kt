package com.calmotter.app.ui.screens

import androidx.annotation.DrawableRes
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.calmotter.app.durationPillLabel
import com.calmotter.app.ui.theme.muted

/**
 * Un respiro prima (specs/breath-before/), sul modello di "Dopo un uso
 * lungo": l'interruttore, poi tre righe con il valore a destra. Ogni valore
 * si sceglie in un dialogo a pillole, come l'uscita senza password nelle
 * Impostazioni: la pagina resta corta e si legge a colpo d'occhio
 * (segnalato: con pillole, contatori e spiegazioni in pagina era troppo).
 * Spenta, mostra solo l'interruttore. Si salva a ogni modifica e non c'è
 * password: è una spinta che ci si dà da soli, non un patto.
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
    var showFree by rememberSaveable { mutableStateOf(false) }
    var showGrace by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .pageWidth()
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

        if (rule.enabled) {
            EditorCard(modifier = Modifier.padding(top = 16.dp)) {
                Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                    SettingsActionRow(
                        label = stringResource(R.string.breath_before_apps),
                        value = appsSummary(appNames) ?: stringResource(R.string.breath_before_none),
                        onClick = onPickApps,
                        icon = { RowIcon(Icons.AutoMirrored.Filled.List) },
                    )
                    CardDivider()
                    SettingsActionRow(
                        label = stringResource(R.string.breath_before_free),
                        value = allowanceLabel(rule.allowance, rule.freeOpens, rule.freeMinutes),
                        onClick = { showFree = true },
                        icon = { SmallIcon(R.drawable.ic_hourglass) },
                    )
                    CardDivider()
                    SettingsActionRow(
                        label = stringResource(R.string.breath_before_grace),
                        value = durationPillLabel(rule.graceMinutes),
                        onClick = { showGrace = true },
                        icon = { SmallIcon(R.drawable.ic_repeat) },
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

    if (showFree) {
        ChoiceDialog(
            title = stringResource(R.string.breath_before_free),
            body = stringResource(R.string.breath_before_free_body),
            groups = listOf(
                listOf(BreathAllowance.NONE to 0),
                BREATH_FREE_OPENS_OPTIONS.map { BreathAllowance.OPENS to it },
                BREATH_FREE_MINUTES_OPTIONS.map { BreathAllowance.MINUTES to it },
            ),
            label = { (allowance, value) -> allowanceLabel(allowance, value, value) },
            isSelected = { (allowance, value) ->
                allowance == rule.allowance && when (allowance) {
                    BreathAllowance.NONE -> true
                    BreathAllowance.OPENS -> value == rule.freeOpens
                    BreathAllowance.MINUTES -> value == rule.freeMinutes
                }
            },
            onPick = { (allowance, value) ->
                onChange(
                    when (allowance) {
                        BreathAllowance.NONE -> rule.copy(allowance = allowance)
                        BreathAllowance.OPENS -> rule.copy(allowance = allowance, freeOpens = value)
                        BreathAllowance.MINUTES -> rule.copy(allowance = allowance, freeMinutes = value)
                    },
                )
                showFree = false
            },
            onDismiss = { showFree = false },
        )
    }
    if (showGrace) {
        ChoiceDialog(
            title = stringResource(R.string.breath_before_grace),
            body = stringResource(R.string.breath_before_grace_body),
            groups = listOf(BREATH_GRACE_OPTIONS),
            label = { durationPillLabel(it) },
            isSelected = { it == rule.graceMinutes },
            onPick = {
                onChange(rule.copy(graceMinutes = it))
                showGrace = false
            },
            onDismiss = { showGrace = false },
        )
    }
}

@Composable
private fun SmallIcon(@DrawableRes icon: Int) = Icon(
    painter = painterResource(icon),
    contentDescription = null,
    tint = MaterialTheme.colorScheme.primary,
    modifier = Modifier.size(18.dp),
)

/** "Subito", "3 aperture", "15 min": il valore del margine libero, in riga e nelle pillole. */
@Composable
private fun allowanceLabel(allowance: BreathAllowance, opens: Int, minutes: Int): String = when (allowance) {
    BreathAllowance.NONE -> stringResource(R.string.breath_before_allowance_none)
    BreathAllowance.OPENS -> pluralStringResource(R.plurals.breath_before_free_opens_value, opens, opens)
    BreathAllowance.MINUTES -> durationPillLabel(minutes)
}

/**
 * Un dialogo di scelta a pillole piccole, come l'uscita senza password nelle
 * Impostazioni: un gruppo per riga, la scelta chiude il dialogo.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> ChoiceDialog(
    title: String,
    body: String,
    groups: List<List<T>>,
    label: @Composable (T) -> String,
    isSelected: (T) -> Boolean,
    onPick: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(text = body, modifier = Modifier.padding(bottom = 4.dp))
                groups.forEach { group ->
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        group.forEach { option ->
                            CalmPill(
                                label = label(option),
                                selected = isSelected(option),
                                size = CalmPillSize.Small,
                                onClick = { onPick(option) },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) }
        },
    )
}

/** "Instagram, TikTok +1": le prime due per nome, le altre contate. */
internal fun appsSummary(names: List<String>): String? = when {
    names.isEmpty() -> null
    names.size <= 2 -> names.joinToString(", ")
    else -> names.take(2).joinToString(", ") + " +${names.size - 2}"
}
