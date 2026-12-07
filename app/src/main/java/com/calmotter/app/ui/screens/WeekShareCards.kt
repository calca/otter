package com.calmotter.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calmotter.app.R
import com.calmotter.app.SessionRecord
import com.calmotter.app.SessionStreak
import com.calmotter.app.ui.mascot.OtterZenMark
import com.calmotter.app.ui.theme.muted

/**
 * Le schede "la mia settimana" da condividere sui social: tre storie
 * diverse sugli stessi numeri, e l'utente sceglie quale raccontare.
 *
 * Contengono solo numeri: pause, tempo e giorni di fila. Niente compagni,
 * note o umore, perché chi condivide non deve chiedersi cosa sta mostrando.
 * Niente toni da gara: nessun confronto con altri o con la settimana prima.
 * L'immagine si disegna sul telefono e va al menu di condivisione di
 * Android: l'app non manda nulla da sé.
 *
 * Una scheda misura [WEEK_CARD_WIDTH] x [WEEK_CARD_HEIGHT] (9:16): a 3x
 * fa 1080x1920, il formato delle storie.
 */
enum class WeekCardStyle { WEEK, STREAK, PHRASE }

val WEEK_CARD_WIDTH: Dp = 360.dp
val WEEK_CARD_HEIGHT: Dp = 640.dp

/** I numeri della settimana, gli stessi del Riepilogo in Cronologia (ultimi 7 giorni). */
data class WeekCardData(
    val sessions: Int,
    val minutes: Int,
    val streakDays: Int,
    val minutesByDay: IntArray,
    val phrase: String?,
) {
    /** Senza pause in settimana non c'è nulla da raccontare: niente condivisione. */
    val isShareable: Boolean get() = sessions > 0
}

fun weekCardDataOf(records: List<SessionRecord>, phrase: String?, now: Long = System.currentTimeMillis()): WeekCardData {
    val (minutesByDay, sessions, minutes) = weeklyChartData(records, now)
    return WeekCardData(
        sessions = sessions,
        minutes = minutes,
        streakDays = SessionStreak.currentStreakDays(records, now),
        minutesByDay = minutesByDay,
        phrase = phrase,
    )
}

@Composable
fun WeekShareCard(style: WeekCardStyle, data: WeekCardData, now: Long = System.currentTimeMillis()) {
    when (style) {
        WeekCardStyle.WEEK -> WeekChartCard(data, now)
        WeekCardStyle.STREAK -> StreakCard(data)
        WeekCardStyle.PHRASE -> PhraseCard(data)
    }
}

/**
 * 1. La settimana: il tempo totale in grande e sette barre piene, larghe
 * quanto la scheda, sullo sfondo color stagno. L'otter sta seduto sulla
 * barra di oggi. Non è il grafico della Cronologia rimpicciolito: qui le
 * barre sono il soggetto.
 */
@Composable
private fun WeekChartCard(data: WeekCardData, now: Long) {
    val colors = MaterialTheme.colorScheme
    CardFrame(background = colors.tertiary.copy(alpha = 0.45f).compositeOver(colors.background)) {
        Text(
            stringResource(R.string.share_week_title).uppercase(),
            style = MaterialTheme.typography.labelLarge,
            color = colors.primary,
            letterSpacing = 1.5.sp,
        )
        Spacer(Modifier.height(16.dp))
        Text(
            formatHistoryMinutes(data.minutes),
            fontSize = 64.sp,
            lineHeight = 66.sp,
            fontWeight = FontWeight.Bold,
            color = colors.primary,
        )
        Text(
            stringResource(R.string.share_week_away),
            style = MaterialTheme.typography.titleLarge,
            color = colors.onSurface,
        )
        Spacer(Modifier.height(28.dp))
        WeekBars(data.minutesByDay, now, modifier = Modifier.fillMaxWidth().weight(1f))
        Spacer(Modifier.height(24.dp))
        Text(
            // Il tempo è già la cifra grande in alto.
            statsLine(data, includeMinutes = false),
            style = MaterialTheme.typography.bodyLarge,
            color = colors.onSurface.copy(alpha = 0.75f),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(24.dp))
        Brand(color = colors.primary)
    }
}

/** Sette barre arrotondate (slot 0 = sei giorni fa, 6 = oggi), le iniziali sotto, l'otter su oggi. */
@Composable
private fun WeekBars(minutesByDay: IntArray, now: Long, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val initials = stringArrayResource(R.array.weekday_initials)
    val todayLabel = stringResource(R.string.weekly_chart_today)
    val max = (minutesByDay.maxOrNull() ?: 0).coerceAtLeast(1)
    val calendar = java.util.Calendar.getInstance().apply { timeInMillis = now }
    val todayIndex = calendar.get(java.util.Calendar.DAY_OF_WEEK) - 1
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom,
    ) {
        minutesByDay.forEachIndexed { i, minutes ->
            val isToday = i == 6
            val dayIndex = ((todayIndex - (6 - i)) % 7 + 7) % 7
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom,
            ) {
                if (isToday) {
                    Box(
                        modifier = Modifier.size(46.dp).clip(CircleShape).background(colors.background),
                        contentAlignment = Alignment.Center,
                    ) { OtterZenMark(markSize = 44.dp) }
                    Spacer(Modifier.height(6.dp))
                }
                if (minutes > 0) {
                    Text(
                        formatHistoryMinutes(minutes),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isToday) colors.primary else colors.onSurface.copy(alpha = 0.6f),
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(4.dp))
                }
                // Le barre si dividono l'altezza rimasta; un giorno senza pause è un segno basso.
                Box(
                    modifier = Modifier
                        .width(30.dp)
                        .fillMaxHeight(if (minutes > 0) (minutes.toFloat() / max).coerceIn(0.08f, 1f) * 0.72f else 0.03f)
                        .clip(RoundedCornerShape(15.dp))
                        .background(
                            when {
                                minutes == 0 -> colors.onSurface.copy(alpha = 0.12f)
                                isToday -> colors.primary
                                else -> colors.primary.copy(alpha = 0.45f)
                            }
                        ),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    if (isToday) todayLabel else initials[dayIndex],
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                    color = if (isToday) colors.primary else colors.onSurface.copy(alpha = 0.6f),
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * 2. Il traguardo: l'otter nello stagno e una cifra sola. I giorni di fila,
 * se sono almeno due; altrimenti le pause della settimana, perché "1
 * giorno di fila" non è un traguardo da raccontare.
 */
@Composable
private fun StreakCard(data: WeekCardData) {
    val colors = MaterialTheme.colorScheme
    val onBg = colors.onPrimary
    val useStreak = data.streakDays >= 2
    val figure = if (useStreak) data.streakDays else data.sessions
    val label = if (useStreak) {
        pluralStringResource(R.plurals.share_streak_label, figure)
    } else {
        pluralStringResource(R.plurals.share_pauses_label, figure)
    }
    Box(modifier = Modifier.size(WEEK_CARD_WIDTH, WEEK_CARD_HEIGHT).background(colors.primary)) {
        // Lo stagno: anelli tenui attorno all'otter, come nella Home.
        Canvas(modifier = Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2, size.height * 0.38f)
            listOf(0.62f, 0.48f, 0.34f).forEachIndexed { i, r ->
                drawCircle(onBg.copy(alpha = 0.05f + 0.03f * i), radius = size.width * r, center = c)
            }
            drawCircle(onBg.copy(alpha = 0.10f), radius = size.width * 0.78f, center = c, style = Stroke(1.dp.toPx()))
        }
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(140.dp))
            Box(
                modifier = Modifier.size(132.dp).clip(CircleShape).background(colors.background),
                contentAlignment = Alignment.Center,
            ) { OtterZenMark(markSize = 124.dp) }
            Spacer(Modifier.weight(1f))
            Text(figure.toString(), fontSize = 96.sp, lineHeight = 96.sp, fontWeight = FontWeight.Bold, color = onBg)
            Text(label, style = MaterialTheme.typography.headlineSmall, color = onBg, textAlign = TextAlign.Center)
            Spacer(Modifier.height(16.dp))
            Text(
                statsLine(data, includeStreak = false),
                style = MaterialTheme.typography.bodyLarge,
                color = onBg.copy(alpha = 0.75f),
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.weight(1f))
            Brand(color = onBg)
        }
    }
}

/** 3. La frase: una delle frasi dell'app in grande, i numeri piccoli sotto. */
@Composable
private fun PhraseCard(data: WeekCardData) {
    val colors = MaterialTheme.colorScheme
    val phrase = data.phrase ?: stringResource(R.string.share_week_default_phrase)
    CardFrame(background = colors.secondary.copy(alpha = 0.35f).compositeOver(colors.background)) {
        Spacer(Modifier.weight(1f))
        Text(
            "“",
            fontSize = 96.sp,
            lineHeight = 80.sp,
            color = colors.primary.copy(alpha = 0.35f),
            fontWeight = FontWeight.Bold,
        )
        Text(
            phrase.trim('“', '”', '"'),
            fontSize = 30.sp,
            lineHeight = 40.sp,
            fontStyle = FontStyle.Italic,
            color = colors.onSurface,
        )
        Spacer(Modifier.height(32.dp))
        Box(Modifier.width(40.dp).height(2.dp).background(colors.primary.copy(alpha = 0.5f)))
        Spacer(Modifier.height(16.dp))
        Text(
            statsLine(data),
            style = MaterialTheme.typography.bodyLarge,
            color = colors.muted(0.75f),
        )
        Spacer(Modifier.weight(1f))
        Brand(color = colors.primary)
    }
}

@Composable
private fun CardFrame(background: Color, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .size(WEEK_CARD_WIDTH, WEEK_CARD_HEIGHT)
            .background(background)
            .padding(horizontal = 32.dp, vertical = 40.dp),
        content = content,
    )
}

/** In fondo a ogni scheda: l'otter piccolo e il nome. Il link va nel testo del messaggio. */
@Composable
private fun androidx.compose.foundation.layout.ColumnScope.Brand(color: Color) {
    Row(
        modifier = Modifier.align(Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier.size(30.dp).clip(CircleShape).background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center,
        ) { OtterZenMark(markSize = 28.dp) }
        Text(
            "Calm Otter",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = color,
            modifier = Modifier.padding(start = 10.dp),
        )
    }
}

/** "5 pause · 4h 45m · 5 giorni di fila": i numeri in una riga. */
@Composable
private fun statsLine(data: WeekCardData, includeStreak: Boolean = true, includeMinutes: Boolean = true): String {
    val parts = mutableListOf(pluralStringResource(R.plurals.share_week_pauses, data.sessions, data.sessions))
    if (includeMinutes) parts += formatHistoryMinutes(data.minutes)
    if (includeStreak && data.streakDays >= 2) {
        parts += pluralStringResource(R.plurals.streak_days, data.streakDays, data.streakDays)
    }
    return parts.joinToString(" · ")
}

