package com.calmotter.app.ui.screens

import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.Icons
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import com.calmotter.app.durationWords
import com.calmotter.app.waveCountWords
import androidx.compose.ui.platform.LocalContext
import com.calmotter.app.ui.theme.muted
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calmotter.app.EndReason
import com.calmotter.app.Mood
import com.calmotter.app.PauseOrigin
import com.calmotter.app.R
import com.calmotter.app.BreathOutcome
import com.calmotter.app.BreathRecord
import com.calmotter.app.SessionRecord
import com.calmotter.app.SessionStreak
import com.calmotter.app.TogetherActivities
import com.calmotter.app.WeeklyGoal
import com.calmotter.app.historyMonths
import com.calmotter.app.ui.mascot.OtterZenMark
import com.calmotter.app.ui.mascot.SprigMark
import com.calmotter.app.ui.mascot.OtterHistoryIcon
import java.text.SimpleDateFormat
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.Tab
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.pager.HorizontalPager

// Formatter con giorno della settimana esteso. Locale.getDefault(), non
// Locale.ITALY: era hardcoded in italiano, quindi ogni riga mostrava sempre
// "Domenica 13 set" anche con l'app in inglese (dove il resto della
// schermata usa correttamente values-en/strings.xml) — stesso bug di
// WeeklyChart.kt ("Lu"/"Ma"/... e "oggi" hardcoded).
//
// **Non più un `val` a livello di file.** Un `val` top-level in Kotlin
// gira nell'inizializzatore statico della classe che lo racchiude,
// eseguito una sola volta per processo — non a ogni ricomposizione né a
// ogni ricreazione di HistoryActivity. `Locale.getDefault()` veniva quindi
// letto una volta sola e restava quello per tutta la vita del processo:
// chi cambiava lingua di sistema mentre l'app era già in esecuzione (senza
// forzarne la chiusura, cosa che Android non fa per un cambio lingua)
// continuava a vedere le date nella lingua di prima. Segnalato in
// TODO.md ("1.3").
//
// **Non `Locale.getDefault()` nemmeno dentro la composable.** Il primo
// tentativo lo leggeva lì (con `remember(locale)` per ricreare il
// formatter solo al cambio) — lint lo boccia comunque
// (`NonObservableLocale`): `Locale.getDefault()` non è stato letto tramite
// stato osservabile da Compose, quindi anche dentro una composable non è
// garantito che la ricomposizione lo rilegga quando cambia. `LocalLocale
// .current` è la fonte corretta — è un `CompositionLocal`, quindi *è*
// stato osservabile, e la ricomposizione scatta davvero quando il locale
// cambia.
@Composable
private fun rememberHistoryDateFormat(): SimpleDateFormat {
    val locale = LocalLocale.current.platformLocale
    return remember(locale) { SimpleDateFormat("EEEE d MMM · HH:mm", locale) }
}

/** Le schede della Cronologia; Together solo se c'è almeno una pausa di gruppo. */
enum class HistoryTab { Overview, Sessions, Together }

/**
 * Schermata cronologia (ultimo step della migrazione a Compose — il più
 * articolato: statistiche, streak, grafico settimanale disegnato a mano,
 * obiettivo opzionale con dialog, lista sessioni, stato vuoto), divisa in
 * due schede: Riepilogo e Sessioni.
 *
 * **La barra statistiche scorre con il resto della pagina.** Riproduceva
 * esattamente la struttura della vecchia activity_history.xml, dove restava
 * fissa in alto mentre tutto il resto scorreva sotto — comportamento
 * volutamente preservato nella prima migrazione a Compose, poi segnalato:
 * su una pagina che si apre raramente e si legge dall'alto in giù, un
 * pannello fisso non aggiunge nulla che lo scorrimento non dia già, e la
 * pagina intera come un'unica regione è più semplice da capire di due
 * regioni con comportamenti diversi. Le righe sessione restano comunque
 * composable semplici dentro la Column scrollabile (sessions.forEach
 * { ... }), NON una LazyColumn annidata — una LazyColumn dentro una Column
 * scrollabile è la traduzione sbagliata per questo layout, indipendentemente
 * da cosa scorre fisso e cosa no.
 *
 * Nessun refresh legato a onResume(): la vecchia bindAll() veniva chiamata
 * solo da onCreate() e dopo lo svuotamento della cronologia, mai da
 * onResume() — comportamento volutamente preservato qui.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    sessions: List<SessionRecord>,
    // I respiri di "Un respiro prima" (specs/breath-before/): solo nella
    // scheda delle sessioni, mescolati alle pause. Non contano nel Riepilogo.
    breaths: List<BreathRecord> = emptyList(),
    goal: WeeklyGoal?,
    onEditGoal: () -> Unit,
    // "Adesso", di default l'ora vera: fissabile negli screenshot test,
    // dove "oggi" e la settimana devono restare gli stessi ogni giorno.
    now: Long = System.currentTimeMillis(),
    initialTab: HistoryTab = HistoryTab.Overview,
    onTabChange: (HistoryTab) -> Unit = {},
    // "Condividi la settimana" sotto la settimana, se c'è stata almeno una pausa.
    onShareWeek: (() -> Unit)? = null,
) {
    if (sessions.isEmpty() && breaths.isEmpty()) {
        EmptyHistory()
        return
    }

    // Schede invece di un'unica colonna lunga (segnalato: "la pagina è un
    // po' lunga"): "Riepilogo" (come sto andando), "Sessioni" (il registro,
    // per mese) e, se c'è almeno una pausa di gruppo, "Insieme"
    // (specs/together-history/). Insieme era un filtro "Tutte / Insieme"
    // sopra le prime due, che sotto le schede si leggeva come un secondo
    // livello di schede; ora è una scheda e le altre mostrano tutto.
    val together = remember(sessions) { sessions.filter { it.isGroupSession } }
    val tabs = if (together.isEmpty()) HistoryTab.entries - HistoryTab.Together else HistoryTab.entries
    val pager = rememberPagerState(initialPage = tabs.indexOf(initialTab).coerceAtLeast(0)) { tabs.size }
    val scope = rememberCoroutineScope()
    LaunchedEffect(pager.currentPage) { onTabChange(tabs[pager.currentPage]) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .pageWidth()
    ) {
        PrimaryTabRow(
            selectedTabIndex = pager.currentPage,
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.primary,
            // Il divisore di default usa outlineVariant, un ruolo che le
            // palette non personalizzano (vedi CLAUDE.md).
            divider = { HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)) },
        ) {
            tabs.forEach { tab ->
                Tab(
                    selected = pager.currentPage == tab.ordinal,
                    onClick = { scope.launch { pager.animateScrollToPage(tab.ordinal) } },
                    selectedContentColor = MaterialTheme.colorScheme.primary,
                    unselectedContentColor = MaterialTheme.colorScheme.muted(0.6f),
                    text = {
                        Text(
                            stringResource(
                                when (tab) {
                                    HistoryTab.Overview -> R.string.history_tab_overview
                                    HistoryTab.Sessions -> R.string.history_tab_sessions
                                    HistoryTab.Together -> R.string.history_filter_together
                                }
                            ),
                            fontWeight = FontWeight.SemiBold,
                        )
                    },
                )
            }
        }
        HorizontalPager(state = pager, modifier = Modifier.weight(1f), verticalAlignment = Alignment.Top) { page ->
            when (tabs[page]) {
                HistoryTab.Overview -> OverviewPage(sessions = sessions, goal = goal, onEditGoal = onEditGoal, now = now, onShareWeek = onShareWeek)
                HistoryTab.Sessions -> PageColumn { MonthList(sessions = sessions, now = now, breaths = breaths) }
                HistoryTab.Together -> PageColumn {
                    // Stesso passo di 12dp fra le card del Riepilogo.
                    StatsBar(
                        sessions = together,
                        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, top = 12.dp, end = 16.dp),
                    )
                    TogetherCard(
                        sessions = sessions,
                        now = now,
                        modifier = Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp),
                    )
                    MonthList(sessions = together, now = now)
                }
            }
        }
    }
}

/** "Riepilogo": totali, l'obiettivo, la settimana e la frase che chiude. */
@Composable
private fun OverviewPage(
    sessions: List<SessionRecord>,
    goal: WeeklyGoal?,
    onEditGoal: () -> Unit,
    now: Long,
    onShareWeek: (() -> Unit)? = null,
) {
    val streak = SessionStreak.currentStreakDays(sessions, now)
    val (minutesByDay, weekSessions, weekMinutes) = weeklyChartData(sessions, now)
    val summaryText = if (weekSessions == 0) {
        stringResource(R.string.weekly_summary_none)
    } else {
        pluralStringResource(R.plurals.weekly_summary_sessions, weekSessions, weekSessions, durationWords(LocalContext.current, weekMinutes))
    }

    // Un solo passo fra le card, 12dp, invece del padding verticale di
    // ciascuna (12, 4, 8, 20): gli spazi venivano 16, 12 e 28 — segnalato.
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = PageMargin, vertical = 12.dp),
    ) {
        StatsBar(sessions = sessions, modifier = Modifier.fillMaxWidth())
        if (onShareWeek != null && weekSessions > 0) {
            ShareWeekTile(onClick = onShareWeek)
        }
        WeeklyGoalCard(
            goal = goal,
            weekSessions = weekSessions,
            weekMinutes = weekMinutes,
            onEditGoal = onEditGoal,
        )
        WeekOverviewCard(
            streak = streak,
            minutesByDay = minutesByDay,
            summaryText = summaryText,
            now = now,
        )
        ClosingPhraseCard(now = now)
    }
}

/** Il contenuto di una scheda: una colonna che scorre per conto suo. */
@Composable
private fun PageColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()), content = content)
}

/**
 * Le sessioni per mese (specs/history-by-month/): all'apertura il mese
 * corrente e il precedente, poi un mese in più a ogni tocco. Con una pausa al
 * giorno la lista intera diventava lunga e lenta da comporre; il Riepilogo
 * conta comunque tutto. In Sessioni con tutte le pause, in Insieme con
 * quelle di gruppo.
 */
@Composable
private fun MonthList(sessions: List<SessionRecord>, now: Long, breaths: List<BreathRecord> = emptyList()) {
    var extraMonths by rememberSaveable { mutableIntStateOf(0) }
    val view = remember(sessions, breaths, extraMonths) { historyMonths(sessions, now, extraMonths, breaths = breaths) }
    val locale = LocalConfiguration.current.locales[0]
    val monthFormat = remember(locale) { DateTimeFormatter.ofPattern("LLLL yyyy", locale) }

    view.months.forEach { group ->
        Text(
            text = group.month.format(monthFormat).replaceFirstChar { it.uppercase(locale) },
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = PageMargin, top = 14.dp, end = PageMargin, bottom = 4.dp),
        )
        if (group.isEmpty) {
            Text(
                text = stringResource(R.string.history_month_empty),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.muted(0.6f),
                modifier = Modifier.padding(horizontal = PageMargin, vertical = 4.dp),
            )
        }
        // Pause e respiri insieme, dal più recente.
        val rows = group.sessions.map { it.startTimeMs to it } + group.breaths.map { it.timeMs to it }
        rows.sortedByDescending { it.first }.forEach { (_, row) ->
            when (row) {
                is SessionRecord -> SessionRow(row)
                is BreathRecord -> BreathRow(row)
            }
        }
    }
    if (view.hasEarlier) {
        TextButton(
            onClick = { extraMonths++ },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        ) {
            Text(stringResource(R.string.history_show_earlier))
        }
    }
    Spacer(modifier = Modifier.height(16.dp))
}

// ── Statistiche totali ──────────────────────────────────────────────────

@Composable
private fun StatsBar(sessions: List<SessionRecord>, modifier: Modifier = Modifier) {
    val total = sessions.size
    val totalMinutes = sessions.sumOf { it.effectiveMinutes }
    val completedCount = sessions.count { it.completedNaturally }

    // Card tinta invece della precedente barra piatta su colorScheme.surface
    // (coincide con background nella palette chiara, vedi CalmOtterTheme.kt —
    // la stessa "trappola" già corretta in AllowedAppsScreen.kt) — stesso
    // linguaggio a card delle sezioni di SettingsScreen.kt.
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.06f),
        modifier = modifier,
    ) {
        // Un VerticalDivider fra ciascuna colonna — segnalato mancante,
        // confrontato col mockup ("divide-x"). Tenue quanto gli altri
        // divisori della pagina (onSurface all'8%), e alto quanto il
        // contenuto della riga (IntrinsicSize.Min sulla Row) invece che
        // riempire tutta l'altezza della card.
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp).height(IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatColumn(
                value = total.toString(),
                label = stringResource(R.string.stat_sessions),
                modifier = Modifier.weight(1f)
            )
            VerticalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
            StatColumn(
                value = formatHistoryMinutes(totalMinutes),
                label = stringResource(R.string.stat_minutes),
                modifier = Modifier.weight(1f)
            )
            VerticalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
            StatColumn(
                value = stringResource(R.string.stat_completed_fraction, completedCount, total),
                label = stringResource(R.string.stat_completed),
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun StatColumn(value: String, label: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = label,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

// ── Streak + grafico settimanale + obiettivo (card unica) ────────────────

@Composable
private fun SessionRow(session: SessionRecord) {
    // Card tinta invece di background(colorScheme.surface): nella palette
    // chiara surface coincide con background (vedi CalmOtterTheme.kt), quindi
    // ogni riga era visivamente indistinguibile dalla pagina — stessa
    // "trappola" già corretta in AllowedAppsScreen.kt.
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = PageMargin, vertical = 4.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.04f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SessionOutcomeIcon(
                isGroupSession = session.isGroupSession,
                completedNaturally = session.completedNaturally,
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 14.dp)
            ) {
                val rawDate = rememberHistoryDateFormat().format(Date(session.startTimeMs))
                Text(
                    text = rawDate.replaceFirstChar { it.uppercase() },
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                // Un giro di onde (specs/waves/): quante su quante, sempre.
                val rounds = when {
                    session.waves == 0 -> null
                    session.wavesDone == 0 -> stringResource(R.string.history_waves_none)
                    else -> stringResource(
                        R.string.history_waves, waveCountWords(LocalContext.current, session.wavesDone), session.waves,
                    )
                }
                Text(
                    text = when {
                        session.completedNaturally && rounds != null -> rounds
                        session.completedNaturally -> stringResource(R.string.history_item_natural)
                        session.endReason == EndReason.SLOW_EXIT -> stringResource(R.string.history_item_slow_exit)
                        session.endReason == EndReason.EMERGENCY -> stringResource(R.string.history_item_emergency)
                        session.endReason == EndReason.NFC_KEY -> stringResource(R.string.history_item_nfc_key)
                        rounds != null -> rounds
                        else -> stringResource(R.string.history_item_early, durationWords(LocalContext.current, session.plannedMinutes))
                    },
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 2.dp)
                )
                // Con chi, quando lo si sa. L'icona diceva già "di gruppo" ma
                // non con chi: a distanza di settimane è proprio quella la
                // cosa che si vuole ritrovare. Vuoto per le pause di gruppo
                // nate da QR/codice, che non hanno nomi da registrare.
                val companions = session.companions.split("\n").filter { it.isNotBlank() }
                // L'attività proposta, come icona della sua categoria
                // (specs/together-activity/): la frase intera non starebbe in
                // una riga. TalkBack legge il nome della categoria.
                val category = TogetherActivities.byId(session.activityId)?.category
                if (companions.isNotEmpty() || category != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = 2.dp),
                    ) {
                        if (companions.isNotEmpty()) {
                            Text(
                                text = stringResource(
                                    R.string.history_with_companions,
                                    companions.joinToString(", "),
                                ),
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        if (category != null) {
                            Icon(
                                painter = painterResource(category.icon),
                                contentDescription = stringResource(category.label),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .padding(start = if (companions.isNotEmpty()) 6.dp else 0.dp)
                                    .size(14.dp),
                            )
                        }
                    }
                }
                // Scelta al posto di un'app (specs/breath-before/): si dice,
                // ma non quale.
                if (session.origin == PauseOrigin.BREATH.name) {
                    Text(
                        text = stringResource(R.string.pause_origin_breath),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                // Prima di dormire, al risveglio (specs/sleep-pauses/), onde (specs/waves/): icona e nome.
                val origin = PauseOrigin.fromName(session.origin)
                if (origin.iconRes != 0) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                        Icon(
                            painter = painterResource(origin.iconRes),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(end = 6.dp).size(14.dp),
                        )
                        Text(
                            text = stringResource(
                                when (origin) {
                                    PauseOrigin.WAKE -> R.string.sleep_wake_title
                                    PauseOrigin.WAVES -> R.string.waves_name
                                    else -> R.string.sleep_bedtime_title
                                }
                            ),
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                // Il momento di chiusura (specs/closing-moment/): la risposta e
                // la nota, se ci sono. Senza nessuna delle due la riga resta
                // com'era.
                val moodLabel = when (session.mood) {
                    Mood.CALM -> stringResource(R.string.mood_calm)
                    Mood.ORDINARY -> stringResource(R.string.mood_ordinary)
                    Mood.HARD -> stringResource(R.string.mood_hard)
                    else -> null
                }
                val reflection = listOfNotNull(moodLabel, session.note.takeIf { it.isNotBlank() })
                if (reflection.isNotEmpty()) {
                    Text(
                        text = reflection.joinToString(" · "),
                        fontSize = 13.sp,
                        fontStyle = FontStyle.Italic,
                        color = MaterialTheme.colorScheme.muted(0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }

            Text(
                text = formatHistoryMinutes(session.effectiveMinutes),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

/**
 * Un respiro di "Un respiro prima": quando e com'è andata, mai quale app
 * (specs/breath-before/). Stessa card delle pause ma più quieta: l'anello
 * del respiro al posto della lontra e nessuna durata a destra.
 */
@Composable
private fun BreathRow(breath: BreathRecord) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = PageMargin, vertical = 4.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.04f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val tint = MaterialTheme.colorScheme.primary
            Surface(shape = CircleShape, color = tint.copy(alpha = 0.10f), modifier = Modifier.size(38.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(R.drawable.ic_breath),
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Column(modifier = Modifier.weight(1f).padding(start = 14.dp)) {
                val rawDate = rememberHistoryDateFormat().format(Date(breath.timeMs))
                Text(
                    text = rawDate.replaceFirstChar { it.uppercase() },
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = stringResource(
                        when (breath.outcome) {
                            BreathOutcome.OPENED -> R.string.history_breath_opened
                            BreathOutcome.PAUSED -> R.string.history_breath_paused
                            else -> R.string.history_breath_let_go
                        }
                    ),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

/**
 * Sostituisce il vecchio pallino verde/rosso + etichetta testuale "Pausa di
 * gruppo": un solo chip colorato (tinta "primary" se completata, grigio
 * tenue se interrotta prima — stesso linguaggio a card tinte già usato in
 * questa schermata e in "Gestisci app consentite", non un terzo modo di
 * comunicare stato) che ospita [OtterHistoryIcon] — sagoma da sola per una
 * pausa singola, con gli archi "segnale" sopra la testa se
 * [isGroupSession] (Tempo Insieme). Nessuna etichetta testuale: i due
 * segnali (colore del chip, forma dell'icona) bastano da soli.
 */
@Composable
private fun SessionOutcomeIcon(isGroupSession: Boolean, completedNaturally: Boolean) {
    // Interrotta prima: grigio tenue, non `error`. Il rosso era l'unico
    // colore acceso dell'app e diceva "sbagliato" a una scelta che questa
    // app non giudica; la riga lo dice già a parole.
    val tint = if (completedNaturally) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.muted(0.6f)
    // Tonda, non quadrata arrotondata (redesign): la riga della sessione è
    // l'unico punto della pagina con una forma piena piccola, e il cerchio la
    // lega alle pastiglie di azione della pausa invece che alle card.
    Surface(
        shape = CircleShape,
        color = tint.copy(alpha = 0.14f),
        modifier = Modifier.size(38.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            OtterHistoryIcon(markSize = 20.dp, showSignal = isGroupSession, tint = tint)
        }
    }
}

// ── Stato vuoto ──────────────────────────────────────────────────────────

/**
 * Otter, titolo, una frase. Nient'altro: niente obiettivo settimanale.
 *
 * [WeeklyGoalCard] compariva anche qui (con `weekSessions`/`weekMinutes`
 * a 0), per una richiesta precedente di tenere "Imposta obiettivo" sempre
 * visibile; la richiesta è stata poi ritirata — chiedere un obiettivo a chi
 * non ha ancora fatto una pausa suona come un impegno da prendere prima di
 * cominciare, e questa app non spinge. L'obiettivo resta dov'è utile:
 * dentro [WeekOverviewCard], cioè quando c'è già qualcosa da misurare.
 *
 * L'otter è grande quanto quello della Home e sta dentro un alone
 * circolare tinto: a 100dp su una pagina per il resto bianca sembrava un
 * segnaposto più che il mascotte, e l'alone è ciò che rende questa pagina
 * parte dello stesso "stagno" invece di una schermata di errore. È statico
 * di proposito — le increspature animate della Home dicono "in attesa di
 * cominciare", che è vero lì, non su una pagina di sola lettura.
 *
 * La frase sotto è pescata a caso da `history_empty_phrases` a ogni
 * apertura (`remember`, quindi non cambia a ogni ricomposizione). Array
 * suo, **non** `pause_phrases`: quelle passano da [PhraseManager], che le
 * restituisce null se l'utente ha disattivato le frasi durante la pausa —
 * una preferenza su tutt'altro contesto che qui lascerebbe un buco.
 */
@Composable
private fun EmptyHistory() {
    val phrases = stringArrayResource(R.array.history_empty_phrases)
    val phrase = remember(phrases) { phrases.random() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .pageWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .size(180.dp)
                    .background(
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.05f),
                        shape = CircleShape,
                    )
            )
            OtterZenMark(markSize = 132.dp)
        }
        Text(
            text = stringResource(R.string.history_empty),
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 20.dp, bottom = 20.dp)
        )
        CalmCard {
            Text(
                text = phrase,
                fontSize = 15.sp,
                lineHeight = 23.sp,
                fontStyle = FontStyle.Italic,
                color = MaterialTheme.colorScheme.muted(0.75f),
                textAlign = TextAlign.Center,
            )
        }
    }
}

// ── Utility (calcolo puro, non legato a Compose) ─────────────────────────

internal fun formatHistoryMinutes(minutes: Int): String {
    val h = minutes / 60
    val m = minutes % 60
    return when {
        h == 0 -> "${m}m"
        m == 0 -> "${h}h"
        else -> "${h}h ${m}m"
    }
}

// ── Dialog dell'obiettivo settimanale e di conferma svuotamento ──────────
//
// Prima costruiti in HistoryActivity con AlertDialog.Builder + View native
// (RadioGroup, EditText, LinearLayout) — non Material, uniformati agli
// altri dialog Compose dell'app (vedi PasswordVerifyDialog.kt) su richiesta
// esplicita, dopo che lo stesso era già stato fatto per il prompt password
// di Settings. HistoryActivity ora possiede solo i due booleani
// "show dialog" e cosa fare a salvataggio/conferma riusciti — tutto lo
// stato del form (tipo obiettivo, testo del target, errore di validazione)
// vive qui dentro, non hoisted, per lo stesso motivo di PasswordVerifyDialog:
// essendo invocati solo dentro un `if (show) { ... }`, Compose distrugge il
// loro `remember` alla chiusura, quindi riaprirli parte sempre pulito senza
// reset manuali.

/** Conferma prima di svuotare la cronologia — operazione non reversibile. */
@Composable
fun ClearHistoryConfirmDialog(onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.history_clear)) },
        text = { Text(stringResource(R.string.history_clear_confirm)) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.cancel))
            }
        },
    )
}

/**
 * Chiusura della lista: una frase riflessiva, pescata a caso a ogni apertura
 * (redesign). Stessa idea dello stato vuoto, all'altro capo della pagina.
 *
 * Legge `pause_phrases` **direttamente dalle risorse**, non tramite
 * [com.calmotter.app.PhraseManager]. Quel gestore risponde alla preferenza
 * "mostra frasi durante la pausa", che è scritta così perché riguarda
 * esattamente quello: cosa compare mentre sei bloccato e la frase te la
 * trovi davanti. Qui è l'ultima riga di una pagina che hai scelto di aprire
 * e da cui esci quando vuoi — contesto diverso, preferenza diversa.
 */
@Composable
private fun ClosingPhraseCard(now: Long, modifier: Modifier = Modifier) {
    // La frase del giorno, non una a caso a ogni apertura: stessa frase per
    // tutta la giornata (e stabile negli screenshot test, dove `now` è fisso;
    // da quando il Riepilogo è una scheda corta la card è in vista).
    val phrases = stringArrayResource(R.array.pause_phrases)
    val phrase = remember(phrases, now) { phrases[Math.floorMod(now / 86_400_000L, phrases.size.toLong()).toInt()] }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.06f),
        modifier = modifier.fillMaxWidth(),
    ) {
        // Segnalato senza icona: la citazione chiudeva la pagina da sola,
        // senza il piccolo segno che nel resto dell'app accompagna sempre
        // una frase riflessiva (Impostazioni → Esperienza di pausa, il
        // pallino verde della pausa attiva). SprigMark sopra il testo,
        // come nel mockup, non dentro la riga: qui non introduce niente,
        // è la firma della frase.
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(20.dp),
        ) {
            SprigMark(markSize = 18.dp)
            Text(
                text = phrase,
                fontSize = 15.sp,
                lineHeight = 23.sp,
                fontStyle = FontStyle.Italic,
                color = MaterialTheme.colorScheme.muted(0.75f),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

/**
 * L'invito a condividere la settimana, in alto nel Riepilogo: una tessera
 * piena del colore della palette, con l'otter, che parla della settimana
 * ("5 giorni su 7 con una pausa") prima di chiedere qualcosa. Un link in
 * fondo alla pagina non lo vedeva nessuno.
 */
@Composable
private fun ShareWeekTile(onClick: () -> Unit) {
    // Tenue come le altre card del Riepilogo: un invito, non un pulsante che chiama.
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(colors.primary.copy(alpha = 0.06f))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OtterZenMark(markSize = 36.dp)
        Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(
                stringResource(R.string.share_week_tile_title),
                style = MaterialTheme.typography.titleSmall,
                color = colors.onSurface,
            )
            Text(
                stringResource(R.string.share_week_tile_body),
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted(0.7f),
            )
        }
        Icon(
            Icons.Default.Share,
            contentDescription = null,
            tint = colors.muted(0.6f),
            modifier = Modifier.size(20.dp),
        )
    }
}
