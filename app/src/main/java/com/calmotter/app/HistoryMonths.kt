package com.calmotter.app

import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

/**
 * Le sessioni di un mese, per l'elenco della Cronologia
 * (specs/history-by-month/), e i respiri di "Un respiro prima" dello stesso
 * mese (specs/breath-before/), che l'elenco mescola alle pause per ora.
 */
data class MonthGroup(
    val month: YearMonth,
    val sessions: List<SessionRecord>,
    val breaths: List<BreathRecord> = emptyList(),
) {
    val isEmpty: Boolean get() = sessions.isEmpty() && breaths.isEmpty()
}

/** I mesi da mostrare e se ce ne sono di più vecchi da caricare. */
data class HistoryMonthsView(val months: List<MonthGroup>, val hasEarlier: Boolean)

/**
 * Quali mesi mostrare nell'elenco: sempre il mese corrente e il precedente
 * (anche vuoti, così il 1° del mese non sparisce tutto), più [extraMonths]
 * mesi più vecchi fra quelli che hanno sessioni, uno per ogni "Mostra mesi
 * precedenti". Limita solo ciò che si compone: le statistiche in cima
 * contano comunque tutto. Pura, per i test.
 */
fun historyMonths(
    sessions: List<SessionRecord>,
    now: Long,
    extraMonths: Int,
    zone: ZoneId = ZoneId.systemDefault(),
    breaths: List<BreathRecord> = emptyList(),
): HistoryMonthsView {
    fun monthOf(ms: Long) = YearMonth.from(Instant.ofEpochMilli(ms).atZone(zone))
    val byMonth = sessions
        .groupBy { monthOf(it.startTimeMs) }
        .mapValues { (_, list) -> list.sortedByDescending { it.startTimeMs } }
    val breathsByMonth = breaths
        .groupBy { monthOf(it.timeMs) }
        .mapValues { (_, list) -> list.sortedByDescending { it.timeMs } }
    fun group(month: YearMonth) = MonthGroup(month, byMonth[month].orEmpty(), breathsByMonth[month].orEmpty())
    val current = monthOf(now)
    val previous = current.minusMonths(1)
    val recent = listOf(current, previous).map { group(it) }
    val older = (byMonth.keys + breathsByMonth.keys).filter { it < previous }.sortedDescending()
    val shownOlder = older.take(extraMonths).map { group(it) }
    return HistoryMonthsView(recent + shownOlder, hasEarlier = older.size > extraMonths)
}
