package com.calmotter.app

import android.content.Context
import android.content.Intent
import android.provider.AlarmClock

/**
 * Le app che sanno impostare una sveglia (`ACTION_SET_ALARM`): l'Orologio del
 * telefono, di qualunque produttore, e le sveglie di terze parti. Chieste al
 * sistema invece che elencate a mano; serve la voce `SET_ALARM` in
 * `<queries>` nel manifest. L'Orologio di Samsung è anche per nome, per
 * prudenza: non l'abbiamo potuto provare.
 */
internal fun alarmAppPackages(context: Context): Set<String> =
    context.packageManager.queryIntentActivities(Intent(AlarmClock.ACTION_SET_ALARM), 0)
        .mapNotNull { it.activityInfo?.packageName }
        .toSet() + SAMSUNG_CLOCK_PACKAGE

private const val SAMSUNG_CLOCK_PACKAGE = "com.sec.android.app.clockpackage"
