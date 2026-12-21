package com.calmotter.app.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.calmotter.app.R
import com.calmotter.app.ui.theme.muted
import kotlinx.coroutines.launch

/** Lato lungo dell'immagine condivisa: 1080x1920, il formato delle storie. */
private const val CARD_SCALE = 3f

/**
 * Il foglio "Condividi la settimana": le tre schede affiancate, si tocca
 * quella che piace e "Condividi" ne passa l'immagine a [onShare]. Ricorda
 * l'ultima scelta tramite [initialStyle]/[onStyleChange].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeekShareSheet(
    data: WeekCardData,
    initialStyle: WeekCardStyle,
    onStyleChange: (WeekCardStyle) -> Unit,
    onShare: (Bitmap) -> Unit,
    onDismiss: () -> Unit,
) {
    // Aperto o chiuso, senza la posizione a metà: le schede non ci starebbero.
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        // Lo stesso fondo dei dialog: quello di serie (`surfaceContainerLow`) e
        // la maniglia (`onSurfaceVariant`) sono ruoli che CalmOtterTheme non
        // imposta, e uscivano nel lilla di Material su ogni palette.
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        dragHandle = { BottomSheetDefaults.DragHandle(color = MaterialTheme.colorScheme.muted(0.5f)) },
    ) {
        WeekShareChooser(
            data = data,
            initialStyle = initialStyle,
            onStyleChange = onStyleChange,
            onShare = onShare,
            modifier = Modifier.navigationBarsPadding(),
        )
    }
}

/** Il contenuto del foglio, a parte per poterlo provare negli screenshot test. */
@Composable
fun WeekShareChooser(
    data: WeekCardData,
    initialStyle: WeekCardStyle,
    onStyleChange: (WeekCardStyle) -> Unit,
    onShare: (Bitmap) -> Unit,
    modifier: Modifier = Modifier,
    now: Long = System.currentTimeMillis(),
) {
    var selected by rememberSaveable { mutableStateOf(initialStyle) }
    val layers = WeekCardStyle.entries.associateWith { rememberGraphicsLayer() }
    val scope = rememberCoroutineScope()
    Column(modifier = modifier.fillMaxWidth().padding(horizontal = PageMargin).padding(bottom = 16.dp)) {
        Text(stringResource(R.string.share_week_sheet_title), style = MaterialTheme.typography.titleLarge)
        Text(
            stringResource(R.string.share_week_sheet_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.muted(0.7f),
            modifier = Modifier.padding(top = 4.dp, bottom = 16.dp),
        )
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val gap = 10.dp
            val w = (maxWidth - gap * 2) / 3
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                WeekCardStyle.entries.forEach { style ->
                    CardPreview(
                        style = style,
                        data = data,
                        now = now,
                        layer = layers.getValue(style),
                        selected = style == selected,
                        width = w,
                        label = stringResource(style.labelRes),
                        onSelect = { selected = style; onStyleChange(style) },
                    )
                }
            }
        }
        Button(
            onClick = {
                scope.launch { onShare(layers.getValue(selected).toImageBitmap().asAndroidBitmap()) }
            },
            modifier = Modifier.fillMaxWidth().padding(top = 20.dp).heightIn(min = 48.dp),
            contentPadding = CtaPadding,
        ) { Text(stringResource(R.string.share_week_button)) }
    }
}

/**
 * Una scheda in miniatura. La scheda vera si disegna a densità fissa 3x
 * (1080x1920 px, uguale su ogni telefono e con ogni dimensione del testo) e
 * la si registra in [layer] così com'è; sullo schermo la si vede solo
 * rimpicciolita.
 */
@Composable
private fun CardPreview(
    style: WeekCardStyle,
    data: WeekCardData,
    now: Long,
    layer: GraphicsLayer,
    selected: Boolean,
    width: androidx.compose.ui.unit.Dp,
    label: String,
    onSelect: () -> Unit,
) {
    val density = LocalDensity.current
    val cardW = (WEEK_CARD_WIDTH.value * CARD_SCALE).toInt()
    val cardH = (WEEK_CARD_HEIGHT.value * CARD_SCALE).toInt()
    val height = width * (cardH.toFloat() / cardW)
    val scale = with(density) { width.toPx() } / cardW
    val shape = RoundedCornerShape(14.dp)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Box(
        modifier = Modifier
            .size(width, height)
            .clip(shape)
            .border(
                if (selected) BorderStroke(3.dp, MaterialTheme.colorScheme.primary)
                else BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)),
                shape,
            )
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            // Il nome della scheda per TalkBack: la miniatura da sola non si legge.
            .semantics { contentDescription = label },
    ) {
        Box(
            modifier = Modifier
                .wrapContentSize(Alignment.TopStart, unbounded = true)
                .layout { measurable, _ ->
                    val p = measurable.measure(Constraints.fixed(cardW, cardH))
                    layout(p.width, p.height) { p.place(0, 0) }
                }
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(0f, 0f)
                }
                .drawWithContent {
                    layer.record { this@drawWithContent.drawContent() }
                    drawLayer(layer)
                },
        ) {
            // Per TalkBack la miniatura è solo il suo nome (sopra), non i testi della scheda.
            Box(Modifier.clearAndSetSemantics {}) {
                CompositionLocalProvider(LocalDensity provides Density(CARD_SCALE, 1f)) {
                    WeekShareCard(style = style, data = data, now = now)
                }
            }
        }
    }
    Text(
        label,
        style = MaterialTheme.typography.labelMedium,
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.muted(0.7f),
        modifier = Modifier.padding(top = 6.dp).clearAndSetSemantics {},
    )
    }
}

val WeekCardStyle.labelRes: Int
    get() = when (this) {
        WeekCardStyle.RHYTHM -> R.string.share_card_rhythm
        WeekCardStyle.STREAK -> R.string.share_card_streak
        WeekCardStyle.PHRASE -> R.string.share_card_phrase
    }
