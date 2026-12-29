package com.calmotter.app

import android.content.Context
import android.provider.Settings

/** L'orologio del telefono a 12 o 24 ore: senza, in inglese i test lo vedrebbero a 12. */
fun useClock(context: Context, hours: Int) {
    Settings.System.putString(context.contentResolver, Settings.System.TIME_12_24, hours.toString())
}
