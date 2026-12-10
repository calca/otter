package com.calmotter.app

import android.os.Bundle
import android.util.TypedValue
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.drawable.toDrawable

/**
 * Activity base da cui ereditano tutte le schermate dell'app.
 * Applica il tema scelto dall'utente prima che il sistema gonfi
 * il layout, così i colori sono corretti fin dal primo frame.
 *
 * Le sottoclassi possono sovrascrivere [themeVariant] se usano
 * un tema con ActionBar o il tema Block.
 */
abstract class BaseActivity : AppCompatActivity() {

    open val themeVariant: ThemeVariant = ThemeVariant.BASE

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyTheme(this, themeVariant)
        super.onCreate(savedInstanceState)

        // A tutto schermo su ogni versione, non solo da Android 15 (dove
        // targetSdk 37 lo impone): Play segnalava "Edge-to-edge may not
        // display for all users" e l'uso di API deprecate (statusBarColor).
        // Ogni schermata ha già safeDrawingPadding() sulla radice (CLAUDE.md),
        // quindi sotto Android 15 ora si comporta come sopra, dove è provata.
        // Lo stile "auto" sceglie da solo icone scure in chiaro e chiare in
        // scuro, quello che prima si faceva a mano solo da API 35.
        enableEdgeToEdge()

        // La ActionBar nativa (Settings/History/ChangePassword/AllowedApps/
        // Onboarding) di base non è a schermo piatto: Theme.Material3.DayNight
        // le applica di suo un colore di sfondo diverso da quello reale della
        // pagina (android:colorBackground, che questo tema non imposta mai —
        // resta al bianco/viola di base di Material3 — invece del vero
        // android:windowBackground di ogni palette) più un'elevazione, che la
        // fanno leggere come una fascia separata. Impostare `actionBarStyle`/
        // `elevation` da XML risulta ignorato dal decoratore Material3
        // dell'ActionBar nativa (verificato), quindi si forza qui via API,
        // risolvendo il vero colore di sfondo della finestra (non
        // colorBackground, che è un attr Material3 distinto e mai impostato
        // da questo tema).
        supportActionBar?.let { actionBar ->
            val typedValue = TypedValue()
            theme.resolveAttribute(android.R.attr.windowBackground, typedValue, true)
            val backgroundColor = if (typedValue.type in TypedValue.TYPE_FIRST_COLOR_INT..TypedValue.TYPE_LAST_COLOR_INT) {
                typedValue.data
            } else {
                getColor(typedValue.resourceId)
            }
            actionBar.setBackgroundDrawable(backgroundColor.toDrawable())
            actionBar.elevation = 0f
        }
    }
}
