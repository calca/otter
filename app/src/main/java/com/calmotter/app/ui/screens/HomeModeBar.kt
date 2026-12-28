package com.calmotter.app.ui.screens

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calmotter.app.R
import com.calmotter.app.ui.mascot.OtterTapMark
import com.calmotter.app.ui.mascot.TogetherMark
import com.calmotter.app.ui.theme.muted

/**
 * I modi di fare una pausa, nell'ordine della barra in fondo alla Home:
 * quella di sempre al centro, sotto Otter.
 */
enum class HomeMode(@param:StringRes val label: Int) {
    WAVES(R.string.waves_name),
    PAUSE(R.string.home_mode_pause),
    TOGETHER(R.string.home_mode_together),
}

/**
 * La barra in fondo alla Home: non le sezioni dell'app, ma i modi di fare una
 * pausa. Otter resta fermo e il suo tocco avvia quello scelto; cambia solo
 * ciò che sta sotto.
 *
 * Piatta: nessun fondo, il nome solo sul modo scelto, in una pillola tenue;
 * gli altri sono icone (il nome lo legge TalkBack). Tre posti fissi e
 * simmetrici, così "Pausa" resta sotto Otter e niente si sposta scegliendo.
 */
@Composable
internal fun HomeModeBar(
    selected: HomeMode,
    onSelect: (HomeMode) -> Unit,
    // Con l'NFC "Insieme" passa dal tocco fra i telefoni: cambia l'icona.
    hasNfc: Boolean,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    // Oltre 1.5 il nome non sta nel suo terzo: come nelle barre di sistema, il
    // testo cresce fino a un certo punto.
    CompositionLocalProvider(
        LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.5f)),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier.fillMaxWidth().selectableGroup()) {
            HomeMode.entries.forEach { mode ->
                ModeItem(
                    mode = mode,
                    selected = mode == selected,
                    hasNfc = hasNfc,
                    stacked = density.fontScale > STACKED_FONT_SCALE,
                    onClick = { onSelect(mode) },
                    // I due lati uguali fra loro e un po' più larghi: "Together" è il nome più lungo.
                    modifier = Modifier.weight(if (mode == HomeMode.PAUSE) 1f else 1.15f),
                )
            }
        }
    }
}

@Composable
private fun ModeItem(
    mode: HomeMode,
    selected: Boolean,
    hasNfc: Boolean,
    stacked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val name = stringResource(mode.label)
    val color by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.muted(0.65f),
        tween(MODE_MILLIS), label = "modeColor",
    )
    val tonal = calmTonalColor()
    val pill by animateColorAsState(if (selected) tonal else tonal.copy(alpha = 0f), tween(MODE_MILLIS), label = "modePill")
    val icon: @Composable () -> Unit = {
        when (mode) {
            // Non l'otter: ce n'è già uno grande al centro.
            HomeMode.PAUSE -> Icon(painterResource(R.drawable.ic_pause), contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
            HomeMode.WAVES -> Icon(painterResource(R.drawable.ic_waves), contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
            // Più grande: sotto i 20dp i polpastrelli si impastano in una macchia.
            HomeMode.TOGETHER -> if (hasNfc) {
                OtterTapMark(markSize = 24.dp, backAlpha = 0.75f, modifier = Modifier.alpha(if (selected) 1f else 0.65f))
            } else {
                TogetherMark(markSize = 24.dp, tint = color)
            }
        }
    }
    val label: @Composable (Modifier) -> Unit = {
        Text(
            text = name,
            maxLines = 1,
            softWrap = false,
            fontSize = 14.sp,
            color = color,
            fontWeight = FontWeight.SemiBold,
            // Il nome sta sul bottone, scelto o no: qui sarebbe letto due volte.
            modifier = it.clearAndSetSemantics {},
        )
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(CircleShape)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .semantics { contentDescription = name }
            .heightIn(min = 48.dp),
    ) {
        val shape = Modifier.clip(CircleShape).background(pill).heightIn(min = 48.dp)
        // Con il testo grande il nome va sotto l'icona: di fianco non ci sta.
        if (stacked) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = shape.padding(horizontal = 8.dp, vertical = 8.dp),
            ) {
                icon()
                AnimatedVisibility(selected, enter = fadeIn(tween(MODE_MILLIS)) + expandVertically(), exit = fadeOut(tween(MODE_MILLIS)) + shrinkVertically()) {
                    label(Modifier)
                }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = shape.padding(horizontal = 10.dp)) {
                icon()
                AnimatedVisibility(selected, enter = fadeIn(tween(MODE_MILLIS)) + expandHorizontally(), exit = fadeOut(tween(MODE_MILLIS)) + shrinkHorizontally()) {
                    label(Modifier.padding(start = 6.dp))
                }
            }
        }
    }
}

private const val STACKED_FONT_SCALE = 1.15f
private const val MODE_MILLIS = 200
