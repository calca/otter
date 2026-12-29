package com.calmotter.app.ui.screens

import com.calmotter.app.ui.theme.muted
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calmotter.app.R
import java.util.Calendar
import kotlin.math.roundToInt

/**
 * Grafico a barre minimalista che mostra i minuti di pausa per ciascuno degli
 * ultimi 7 giorni (ultimo step della migrazione a Compose, sostituisce
 * WeeklyChartView — la View custom con onDraw/Canvas). [data]: indice 0 = 6
 * giorni fa, indice 6 = oggi.
 *
 * Le barre arrotondate usano il drawRoundRect nativo di [DrawScope]
 * (androidx.compose.ui.graphics.drawscope). Le etichette (valore sopra la
 * barra, giorno sotto) passano da [rememberTextMeasurer]: carattere dell'app,
 * misure in sp che seguono il testo grande di sistema, e larghezze vere, così
 * "1h 30m" va su due righe quando non sta nella sua colonna.
 *
 * Sizing: altezza = larghezza * 0.45, più lo spazio che serve al testo
 * quando è ingrandito, così le barre non si schiacciano.
 *
 * **Un giorno vuoto disegna comunque un piccolo segno**, non il vuoto
 * assoluto di prima (`barH` restava 0, letteralmente nulla sullo schermo).
 * Confrontato col mockup ("Calm Otter - History & Journey", progetto Stitch
 * 3158702940609906617), che per i giorni senza sessioni disegna una pillola
 * bassa e grigia invece di lasciare la colonna vuota — un giorno "a riposo"
 * si vede ancora, non sparisce dal grafico. Stessa tinta già usata in
 * questo file per la traccia di [WeeklyGoalCard]'s
 * `LinearProgressIndicator` (`onSurface` a bassa opacità, non
 * `surfaceVariant`: quel ruolo non è personalizzato per palette in
 * CalmOtterTheme.kt, la stessa trappola già documentata più volte in questo
 * codebase).
 */
/**
 * TODO.md "4.2": disegnata con Canvas, quindi altrimenti invisibile a
 * TalkBack — un grafico senza alternativa testuale è un dato che chi usa
 * uno screen reader non può proprio raggiungere. [accessibilityLabel] non
 * inventa una frase nuova: è pensato per ricevere la stessa
 * [summaryText]/`weekly_summary_*` già calcolata e mostrata come `Text`
 * subito sotto questo grafico in [WeekOverviewCard] — non c'è un secondo
 * riepilogo da scrivere e mantenere sincronizzato con quello visibile,
 * solo da rendere raggiungibile anche da qui.
 */
@Composable
fun WeeklyChart(
    data: IntArray,
    modifier: Modifier = Modifier,
    accessibilityLabel: String? = null,
    now: Long = System.currentTimeMillis(),
) {
    // I colori del tema si leggono solo in scope @Composable, non dentro la
    // lambda di disegno di Canvas (DrawScope) — vanno quindi catturati qui,
    // prima di entrare in Canvas { ... }.
    //
    // **Le barre con dati usano `secondary`, non `primary` a bassa
    // opacità.** Segnalato ("il colore dell'istogramma è uguale [al
    // mockup]?") — non lo era: ogni barra, oggi compreso, era una
    // variazione di opacità di `primary`, mentre il mockup tinge le barre
    // dei giorni passati di `secondary` (`#b5ccb8` nelle palette verdi, il
    // colore che CalmOtterTheme.kt riserva a "la mascotte e i controlli",
    // non a onSurface come faceva la vecchia variabile di questo nome) e
    // riserva `primary` a un solo segno: "oggi". `primary` resta quindi
    // solo sulla barra e l'etichetta di oggi — l'unica cosa che questa
    // riga deve far risaltare — mentre le barre degli altri giorni prendono
    // `secondary`, piena e non sbiadita, come nel mockup.
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val mutedColor = MaterialTheme.colorScheme.muted(0.6f)

    // Risolte qui (scope @Composable) e non dentro Canvas{}, stesso motivo dei
    // colori sopra — vale anche per stringResource()/stringArrayResource().
    // Convenzione di indicizzazione dell'array: Calendar.DAY_OF_WEEK - 1.
    // Prima di questo fix i giorni erano hardcoded in italiano ("Lu"/"Ma"/...)
    // e "oggi" era una stringa letterale, quindi questo grafico restava
    // sempre in italiano indipendentemente dalla lingua dell'app (a
    // differenza del grafico gemello che la Home aveva allora, già
    // correttamente localizzato — quello è poi stato rimosso, vedi
    // [SessionsSummaryLink] in MainScreen.kt: le barre degli ultimi 7 giorni
    // vivono ormai solo qui, in Cronologia).
    val weekdayInitials = stringArrayResource(R.array.weekday_initials)
    val todayLabel = stringResource(R.string.weekly_chart_today)

    val measurer = rememberTextMeasurer()
    val valueStyle = MaterialTheme.typography.labelSmall.copy(
        fontSize = 10.sp, lineHeight = 12.sp, letterSpacing = 0.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
    )
    val dayStyle = valueStyle.copy(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium)
    val largeTextExtra = 48.dp * (LocalDensity.current.fontScale - 1f).coerceAtLeast(0f)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .layout { measurable, constraints ->
                val height = (constraints.maxWidth * 0.45f).roundToInt() + largeTextExtra.roundToPx()
                val placeable = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
                layout(placeable.width, placeable.height) { placeable.place(0, 0) }
            }
            .then(
                if (accessibilityLabel != null) {
                    Modifier.semantics { contentDescription = accessibilityLabel }
                } else {
                    Modifier
                }
            )
    ) {
        val barCount = 7
        val totalPadding = 16.dp.toPx()
        val barWidth = (size.width - totalPadding) / barCount
        val barPadding = barWidth * 0.2f
        val cornerRadius = 6.dp.toPx()
        // Il segno di un giorno vuoto: una pillola bassa e ferma, non una
        // barra minima nel colore della barra vera — deve leggersi come
        // "niente qui", non come "pochissimo qui". `CornerRadius` pari a
        // metà della sua stessa altezza la rende una pillola indipendente
        // da [cornerRadius], che invece è tarato sulle barre alte.
        val emptyBarH = 3.dp.toPx()
        val emptyBarColor = mutedColor.copy(alpha = 0.14f)

        // Etichette giorno — calcolate partendo da 6 giorni fa fino a oggi.
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        cal.add(Calendar.DAY_OF_YEAR, -6)
        val initials = List(barCount) {
            val label = weekdayInitials.getOrElse(cal.get(Calendar.DAY_OF_WEEK) - 1) { "" }
            cal.add(Calendar.DAY_OF_YEAR, 1)
            label
        }
        // "oggi" col testo grande può non stare nella colonna: resta la sigla
        // del giorno, in `primary` come la sua barra.
        val days = initials.mapIndexed { i, initial ->
            if (i < barCount - 1) {
                measurer.measure(initial, dayStyle.copy(color = mutedColor))
            } else {
                val today = dayStyle.copy(color = primaryColor, fontWeight = FontWeight.Bold)
                measurer.measure(todayLabel, today).takeIf { it.size.width <= barWidth } ?: measurer.measure(initial, today)
            }
        }
        val values = data.mapIndexed { i, minutes ->
            if (minutes <= 0) return@mapIndexed null
            // I numeri nel colore dei testi, non in quello della barra: il
            // `secondary` chiaro su questa card sta a 2:1.
            val style = valueStyle.copy(color = if (i == barCount - 1) primaryColor else mutedColor)
            val text = formatHistoryMinutes(minutes)
            measurer.measure(text, style).takeIf { it.size.width <= barWidth } ?: measurer.measure(text.replace(' ', '\n'), style)
        }

        val gap = 2.dp.toPx()
        val barAreaTop = (values.maxOfOrNull { it?.size?.height ?: 0 } ?: 0) + gap
        val barAreaBot = size.height - days.maxOf { it.size.height } - 2 * gap
        val barAreaH = barAreaBot - barAreaTop
        val maxVal = data.max().coerceAtLeast(1)

        for (i in 0 until barCount) {
            val cx = totalPadding / 2 + barWidth * i + barWidth / 2
            val value = values[i]
            if (value != null) {
                // Barra vera: altezza proporzionale al valore, con
                // un'altezza minima visibile.
                val barH = (barAreaH * data[i].toFloat() / maxVal).coerceAtLeast(4.dp.toPx())
                drawRoundRect(
                    color = if (i == barCount - 1) primaryColor else secondaryColor,
                    topLeft = Offset(cx - barWidth / 2 + barPadding, barAreaBot - barH),
                    size = Size(barWidth - barPadding * 2, barH),
                    cornerRadius = CornerRadius(cornerRadius, cornerRadius)
                )
                drawText(value, topLeft = Offset(cx - value.size.width / 2f, barAreaBot - barH - gap - value.size.height))
            } else {
                // Giorno senza sessioni: una pillola grigia bassa, vedi il
                // commento di classe. Nessun valore sopra.
                drawRoundRect(
                    color = emptyBarColor,
                    topLeft = Offset(cx - barWidth / 2 + barPadding, barAreaBot - emptyBarH),
                    size = Size(barWidth - barPadding * 2, emptyBarH),
                    cornerRadius = CornerRadius(emptyBarH / 2, emptyBarH / 2)
                )
            }
            drawText(days[i], topLeft = Offset(cx - days[i].size.width / 2f, barAreaBot + 2 * gap))
        }
    }
}
