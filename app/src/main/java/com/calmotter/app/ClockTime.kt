package com.calmotter.app

import android.content.Context
import android.text.format.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.TimeZone

/**
 * L'ora come la scrive il telefono: 12 o 24 ore secondo le sue impostazioni,
 * non secondo la lingua. L'unico posto da cui escono gli orari mostrati
 * nell'app (il CSV esportato ha il suo formato fisso).
 */
fun clockTime(context: Context, at: Long): String = clockFormat(context).format(Date(at))

/** Come sopra, per un'ora impostata (minuti dalla mezzanotte), senza un giorno. */
fun clockTime(context: Context, minuteOfDay: Int): String =
    // In UTC: con un giorno vero, al cambio dell'ora legale slitterebbe.
    clockFormat(context).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(minuteOfDay * 60_000L))

private fun clockFormat(context: Context): SimpleDateFormat {
    val locale = context.resources.configuration.locales[0]
    val skeleton = if (DateFormat.is24HourFormat(context)) "Hm" else "hm"
    return SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, skeleton), locale)
}
