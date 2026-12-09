package com.calmotter.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.calmotter.app.R
import com.calmotter.app.ui.mascot.OtterZenMark
import com.calmotter.app.ui.theme.muted
import kotlinx.coroutines.delay

/** Un respiro intero: inspiro più espiro, lo stesso della pausa breve. */
internal const val ONE_BREATH_MILLIS = INHALE_MILLIS + EXHALE_MILLIS

/**
 * Un respiro prima (specs/breath-before/): l'otter e l'anello che respira
 * per un respiro, poi le tre scelte. Stesso contenitore della schermata di
 * blocco ([OtterAnchoredScreen]), così l'otter cade nello stesso punto della
 * finestra-ponte che copre l'app mentre questa schermata arriva.
 *
 * "Lascia stare" è la CTA in fondo; "Apri" e la pausa sono pulsanti di testo
 * sopra, più quieti. Compaiono solo a respiro finito ([ready]); il tasto
 * indietro funziona anche prima, ci pensa l'Activity.
 */
@Composable
fun BreathBeforeScreen(
    appLabel: String,
    countToday: Int,
    onLetGo: () -> Unit,
    onOpen: () -> Unit,
    onPause: () -> Unit,
    // Per gli screenshot: la schermata già a respiro finito.
    startReady: Boolean = false,
) {
    val context = LocalContext.current
    val reduceMotion = remember { animationsDisabled(context) }
    var ready by rememberSaveable { mutableStateOf(startReady) }
    LaunchedEffect(Unit) {
        if (!ready) {
            delay(ONE_BREATH_MILLIS)
            ready = true
        }
    }
    val breathClock = if (!reduceMotion && !ready) rememberBreathClock() else null
    val inhaling by remember(breathClock) {
        derivedStateOf { breathClock?.let { isInhaling(it.value) } }
    }

    OtterAnchoredScreen(
        horizontalPadding = PageMargin,
        // Due pulsanti contornati da 48dp con 8dp sotto ciascuno, la CTA da
        // 48dp, 12dp sopra e 24dp dal fondo.
        footerHeight = 196.dp,
        otter = {
            BreathingRing(
                // A respiro finito l'anello resta mezzo pieno, fermo: il
                // respiro è fatto, ora si sceglie.
                fullness = { breathClock?.let { breathFullness(it.value) } ?: 0.5f },
                modifier = Modifier.size(182.dp).clearAndSetSemantics {},
            )
            val floatOffset = rememberOtterFloatOffset(periodMillis = 5200)
            Box(modifier = Modifier.graphicsLayer { translationY = floatOffset.value * density }) {
                OtterZenMark(markSize = OtterMarkSize)
            }
        },
        footer = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Durante il respiro, al posto delle scelte, una riga che dice
                // cosa succede dopo (segnalato: senza, non si capiva che
                // l'app si può aprire lo stesso). Alta quanto i due pulsanti,
                // così al cambio la CTA in fondo non si sposta.
                if (!ready) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 112.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.breath_before_after, appLabel),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.muted(0.75f),
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                // "Apri" e la pausa arrivano a respiro finito: contornati e a
                // tutta larghezza come la CTA sotto, ma più quieti (segnalato:
                // da pulsanti di testo non sembravano a tutta larghezza).
                // Il contorno di M3 (`outline`) non segue la palette: resta
                // grigio. Primary attenuato, come le altre cornici dell'app.
                val quietBorder = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                val quietColors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary)
                AnimatedVisibility(visible = ready, enter = fadeIn(tween(600))) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { liveRegion = LiveRegionMode.Polite },
                    ) {
                        OutlinedButton(
                            onClick = onOpen,
                            contentPadding = CtaPadding,
                            border = quietBorder,
                            colors = quietColors,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) {
                            Text(stringResource(R.string.breath_before_open, appLabel))
                        }
                        OutlinedButton(
                            onClick = onPause,
                            contentPadding = CtaPadding,
                            border = quietBorder,
                            colors = quietColors,
                            modifier = Modifier
                                .padding(top = 8.dp, bottom = 8.dp)
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                        ) {
                            Text(stringResource(R.string.breath_before_pause))
                        }
                    }
                }
                // "Lascia stare" c'è dal primo secondo: durante il respiro
                // non deve sembrare una trappola (segnalato: per 10 secondi
                // non si vedeva nessun modo di uscire).
                Button(
                    onClick = onLetGo,
                    contentPadding = CtaPadding,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.breath_before_let_go))
                }
            }
        },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.breath_before_title).uppercase(),
                style = MaterialTheme.typography.labelSmall,
                letterSpacing = 0.12.em,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Text(
            text = when (inhaling) {
                true -> stringResource(R.string.breathing_in)
                false -> stringResource(R.string.breathing_out)
                null -> stringResource(R.string.breathing_slowly)
            },
            color = MaterialTheme.colorScheme.primary,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp),
        )
        Text(
            text = pluralStringResource(R.plurals.breath_before_count, countToday, appLabel, countToday),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.muted(0.75f),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}
