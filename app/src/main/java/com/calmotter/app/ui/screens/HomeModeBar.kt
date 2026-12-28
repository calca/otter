package com.calmotter.app.ui.screens

import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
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
 * ciò che sta sotto. Staccata dai bordi e tonda come le pillole, non la
 * `NavigationBar` di M3 a tutta larghezza. Il segmento scelto non è pieno di
 * `primary`: quello resta alla durata.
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
    val position by animateFloatAsState(selected.ordinal.toFloat(), tween(260), label = "homeMode")
    val track = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f)
    val thumb = MaterialTheme.colorScheme.background
    // Tre voci in una riga: oltre 1.5 non ci stanno, come nelle barre di
    // sistema, che il testo lo ingrandiscono fino a un certo punto.
    CompositionLocalProvider(
        LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.5f)),
    ) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .clip(CircleShape)
                .drawBehind {
                    drawRect(track)
                    val inset = 4.dp.toPx()
                    val width = (size.width - inset * 2) / HomeMode.entries.size
                    val height = size.height - inset * 2
                    drawRoundRect(
                        color = thumb,
                        topLeft = Offset(inset + width * position, inset),
                        size = Size(width, height),
                        cornerRadius = CornerRadius(height / 2),
                    )
                }
                .padding(4.dp)
                .selectableGroup(),
        ) {
            HomeMode.entries.forEach { mode ->
                ModeItem(
                    mode = mode,
                    selected = mode == selected,
                    hasNfc = hasNfc,
                    stacked = density.fontScale > STACKED_FONT_SCALE,
                    onClick = { onSelect(mode) },
                    modifier = Modifier.weight(1f),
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
    val color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.muted(0.65f)
    val icon: @Composable () -> Unit = {
        when (mode) {
            // Non l'otter: ce n'è già uno grande al centro.
            HomeMode.PAUSE -> Icon(painterResource(R.drawable.ic_pause), contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
            HomeMode.WAVES -> Icon(painterResource(R.drawable.ic_waves), contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
            // Non sotto i 20dp: i polpastrelli si impastano in una macchia.
            HomeMode.TOGETHER -> if (hasNfc) {
                OtterTapMark(markSize = 20.dp, backAlpha = 0.75f, modifier = Modifier.alpha(if (selected) 1f else 0.65f))
            } else {
                TogetherMark(markSize = 20.dp, tint = color)
            }
        }
    }
    val label: @Composable () -> Unit = {
        Text(
            text = stringResource(mode.label),
            maxLines = 1,
            fontSize = 14.sp,
            color = color,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(CircleShape)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .heightIn(min = 48.dp),
    ) {
        // Con il testo grande l'icona va sopra: di fianco non ci sta.
        if (stacked) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(vertical = 8.dp)) {
                icon()
                label()
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                icon()
                Spacer(Modifier.width(6.dp))
                label()
            }
        }
    }
}

private const val STACKED_FONT_SCALE = 1.15f
