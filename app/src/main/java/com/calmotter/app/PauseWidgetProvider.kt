package com.calmotter.app

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import androidx.annotation.ColorRes
import androidx.compose.ui.graphics.Color
import android.os.Build
import androidx.core.content.edit
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.PreviewSizeMode
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.color.ColorProvider
import androidx.glance.unit.ColorProvider as GlanceColor
import com.calmotter.app.ui.theme.paletteFor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Le tre durate che il widget offre quando c'è spazio: la pausa respiro, mezz'ora, un'ora. */
internal val WIDGET_DURATIONS = listOf(10, 30, 60)

/**
 * Come si dispone il widget alla sua misura vera (SizeMode.Exact): lo
 * stagno con la lontra, e accanto (se il widget è largo) o sotto (se è alto)
 * i sassi delle durate — tre se ci stanno, altrimenti uno con l'ultima
 * durata, altrimenti nessuno. Misure in dp.
 */
internal data class WidgetSpec(val vertical: Boolean, val pond: Float, val pebble: Float, val pebbles: Int)

private const val PEBBLE_GAP = 6f
private const val PEBBLE_MIN = 34f

internal fun widgetSpecFor(size: DpSize): WidgetSpec {
    val w = size.width.value
    val h = size.height.value
    return if (w >= h * 1.6f) {
        val pond = minOf(h, w * 0.5f) - 8f
        val room = w - pond - 16f
        var pebble = (h * 0.55f).coerceIn(36f, 52f)
        val three = minOf(pebble, (room - 2 * PEBBLE_GAP) / 3f)
        when {
            three >= PEBBLE_MIN -> WidgetSpec(false, pond, three, 3)
            room >= PEBBLE_MIN -> { pebble = minOf(pebble, room); WidgetSpec(false, pond, pebble, 1) }
            else -> WidgetSpec(false, minOf(w, h) - 8f, 0f, 0)
        }
    } else {
        val three = minOf((w / 3.6f).coerceIn(36f, 52f), (w - 2 * PEBBLE_GAP) / 3f)
        val pondOverThree = minOf(w, h - three - 8f) - 8f
        val one = minOf(40f, w)
        val pondOverOne = minOf(w, h - one - 8f) - 8f
        when {
            three >= PEBBLE_MIN && pondOverThree >= 40f -> WidgetSpec(true, pondOverThree, three, 3)
            one >= PEBBLE_MIN && pondOverOne >= 40f -> WidgetSpec(true, pondOverOne, one, 1)
            else -> WidgetSpec(true, minOf(w, h) - 8f, 0f, 0)
        }
    }
}

/**
 * I colori della palette scelta nell'app, chiaro e scuro: li legge dalle
 * risorse (values e values-night) e li passa a Glance come coppia giorno/notte,
 * così il widget cambia con la modalità scura senza essere ridisegnato.
 */
internal class WidgetColors(context: Context, theme: AppTheme) {
    private val p = paletteFor(theme)
    private val day = modeContext(context, Configuration.UI_MODE_NIGHT_NO)
    private val night = modeContext(context, Configuration.UI_MODE_NIGHT_YES)
    private fun pair(@ColorRes id: Int) = ColorProvider(day = Color(day.getColor(id)), night = Color(night.getColor(id)))

    val background = pair(p.background)
    val onBackground = pair(p.onBackground)
    val primary = pair(p.primary)
    val onPrimary = pair(p.onPrimary)
    val accent = pair(p.accent)
    val veil = pair(p.veil)
    val bright = pair(p.surfaceBright)

    private companion object {
        fun modeContext(context: Context, mode: Int): Context {
            val config = Configuration(context.resources.configuration)
            config.uiMode = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or mode
            return context.createConfigurationContext(config)
        }
    }
}

private val MinutesKey = ActionParameters.Key<Int>("minutes")

/**
 * Widget per la home screen del launcher, in Jetpack Glance: **una
 * scorciatoia per iniziare una pausa**, senza sfondo: la lontra nello
 * stagno della Home e, se c'è spazio, le durate come sassi tondi accanto o
 * sotto ([widgetSpecFor], [WIDGET_DURATIONS]). Si adatta a qualunque misura,
 * con i colori della palette dell'app, chiaro e scuro.
 *
 * Durante una pausa il launcher è coperto dalla schermata della pausa, quindi
 * il widget mostra solo lo stagno col bordo colorato e "In pausa", senza conto alla rovescia: si aggiorna
 * all'inizio e alla fine della pausa, quando cambia la durata scelta in Home
 * e quando cambia la palette.
 *
 * Al tocco ([PauseWidgetTapAction]): nessuna pausa → la avvia (con la durata
 * toccata, o con l'ultima scelta) e apre la schermata della pausa, ma solo
 * con Accessibilità e Non disturbare concessi (altrimenti apre l'app sulla
 * spiegazione); pausa in corso → la schermata della pausa.
 */
class PauseGlanceWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Exact

    override val previewSizeMode: PreviewSizeMode = SizeMode.Responsive(
        setOf(DpSize(57.dp, 57.dp), DpSize(130.dp, 57.dp), DpSize(270.dp, 57.dp), DpSize(270.dp, 130.dp))
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val sessionManager = SessionManager.getInstance(context)
        provideContent {
            WidgetContent(
                context = context,
                active = sessionManager.isSessionActive(),
                lastMinutes = LastDuration.get(context),
                colors = WidgetColors(context, ThemeManager.getTheme(context)),
            )
        }
    }

    /** L'anteprima nella scelta dei widget (Android 15+): lo stesso widget, a riposo. */
    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        provideContent {
            WidgetContent(
                context = context,
                active = false,
                lastMinutes = LastDuration.get(context),
                colors = WidgetColors(context, ThemeManager.getTheme(context)),
            )
        }
    }
}

@Composable
internal fun WidgetContent(context: Context, active: Boolean, lastMinutes: Int, colors: WidgetColors) {
    val spec = widgetSpecFor(LocalSize.current)
    // Sfondo trasparente: sul launcher restano solo lo stagno e i sassi.
    Box(modifier = GlanceModifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val pond = @Composable { Pond(context, active, lastMinutes, spec.pond, colors) }
        val side = @Composable {
            if (active) {
                if (spec.pebbles > 0) OnPauseLabel(context, spec, colors)
            } else {
                Pebbles(context, lastMinutes, spec, colors)
            }
        }
        if (spec.vertical) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalAlignment = Alignment.CenterVertically) {
                pond()
                if (spec.pebbles > 0) {
                    Spacer(GlanceModifier.height(8.dp))
                    side()
                }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalAlignment = Alignment.CenterHorizontally) {
                pond()
                if (spec.pebbles > 0) {
                    Spacer(GlanceModifier.width(8.dp))
                    side()
                }
            }
        }
    }
}

/** Un disco della palette, pieno, su cui si appoggia [content]. */
@Composable
private fun Disc(
    size: Float,
    color: GlanceColor,
    alpha: Float = 1f,
    modifier: GlanceModifier = GlanceModifier,
    content: @Composable () -> Unit = {},
) {
    Box(
        modifier = modifier
            .size(size.dp)
            .background(ImageProvider(R.drawable.widget_circle), alpha = alpha, colorFilter = ColorFilter.tint(color)),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/**
 * Lo stagno della Home in piccolo: quattro dischi concentrici (velo, pallido,
 * chiaro, pallido, nelle proporzioni di PondStill) e la lontra al centro.
 * È il pulsante principale: avvia una pausa con l'ultima durata, o apre
 * quella in corso. In pausa il bordo prende il colore primario.
 */
@Composable
private fun Pond(context: Context, active: Boolean, lastMinutes: Int, d: Float, colors: WidgetColors) {
    val cd = if (active) context.getString(R.string.widget_open_pause)
        else context.getString(R.string.widget_start_duration, durationWords(context, lastMinutes))
    Box(
        modifier = GlanceModifier
            .size(d.dp)
            .clickable(actionRunCallback<PauseWidgetTapAction>())
            .semantics { contentDescription = cd },
        contentAlignment = Alignment.Center,
    ) {
        Disc(d, if (active) colors.primary else colors.veil, alpha = if (active) 0.55f else 0.45f) {
            Disc(d * 0.80f, colors.veil, alpha = 0.85f) {
                Disc(d * 0.60f, colors.bright) {
                    Disc(d * 0.36f, colors.veil)
                }
            }
        }
        Image(
            provider = ImageProvider(R.drawable.ic_otter_widget_mark),
            contentDescription = null,
            colorFilter = ColorFilter.tint(colors.accent),
            modifier = GlanceModifier.size((d * 0.56f).dp),
        )
    }
}

/**
 * Le durate come sassi rotondi accanto allo stagno: tre se ci stanno,
 * altrimenti solo l'ultima scelta. Quella scelta l'ultima volta è piena, le
 * altre chiare con un bordo velato, che le stacca da qualunque sfondo.
 */
@Composable
private fun Pebbles(context: Context, lastMinutes: Int, spec: WidgetSpec, colors: WidgetColors) {
    val durations = if (spec.pebbles >= 3) WIDGET_DURATIONS else listOf(lastMinutes)
    Row(verticalAlignment = Alignment.CenterVertically) {
        durations.forEachIndexed { i, minutes ->
            if (i > 0) Spacer(GlanceModifier.width(PEBBLE_GAP.dp))
            Pebble(context, minutes, selected = minutes == lastMinutes, size = spec.pebble, colors = colors)
        }
    }
}

@Composable
private fun Pebble(context: Context, minutes: Int, selected: Boolean, size: Float, colors: WidgetColors) {
    val cd = context.getString(R.string.widget_start_duration, durationWords(context, minutes))
    val number = if (minutes < 60) "$minutes" else "${minutes / 60}"
    val unit = if (minutes < 60) "min" else "h"
    val ink = if (selected) colors.onPrimary else colors.primary
    Disc(
        size,
        if (selected) colors.primary else colors.veil,
        modifier = GlanceModifier
            .clickable(actionRunCallback<PauseWidgetTapAction>(actionParametersOf(MinutesKey to minutes)))
            .semantics { contentDescription = cd },
    ) {
        Disc(size - 4f, if (selected) colors.primary else colors.bright) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(number, maxLines = 1, style = TextStyle(fontSize = (size * 0.34f).sp, fontWeight = FontWeight.Bold, color = ink))
                Text(unit, maxLines = 1, style = TextStyle(fontSize = (size * 0.2f).coerceAtLeast(9f).sp, color = ink))
            }
        }
    }
}

/** In pausa, al posto dei sassi: "In pausa" su una pillola chiara. */
@Composable
private fun OnPauseLabel(context: Context, spec: WidgetSpec, colors: WidgetColors) {
    Box(
        modifier = GlanceModifier
            .background(ImageProvider(R.drawable.widget_pill), colorFilter = ColorFilter.tint(colors.bright))
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(
            context.getString(R.string.widget_label_active),
            maxLines = 1,
            style = TextStyle(fontSize = (spec.pebble * 0.3f).coerceIn(12f, 15f).sp, fontWeight = FontWeight.Bold, color = colors.primary),
        )
    }
}

/** Il tocco sul widget: avvia una pausa (con la durata toccata, se è una delle tre), o apre quella in corso. */
class PauseWidgetTapAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val sessionManager = SessionManager.getInstance(context)
        val minutes = parameters[MinutesKey] ?: LastDuration.get(context)
        val permissionsOk = BuildConfig.DEBUG ||
            (isAccessibilityServiceEnabled(context) && isDndAccessGranted(context))

        when {
            sessionManager.isSessionActive() -> context.startActivity(
                Intent(context, BlockOverlayActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
            )
            // Nei minuti liberi fra due onde: la schermata "a riva", non una pausa nuova.
            WaveManager.getInstance(context).isAshore() -> context.startActivity(
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            !permissionsOk -> context.startActivity(
                Intent(context, MainActivity::class.java)
                    .putExtra(MainActivity.EXTRA_SHOW_PERMISSIONS, true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            // startSession() salva già la durata e aggiorna il widget. Poi la
            // schermata della pausa, come il riquadro rapido: senza, il tocco
            // lasciava il launcher com'era e non si capiva se fosse partita
            // (segnalato).
            else -> {
                sessionManager.startSession(minutes)
                context.startActivity(
                    Intent(context, BlockOverlayActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    }
                )
            }
        }
    }
}

class PauseWidgetProvider : GlanceAppWidgetReceiver() {

    override val glanceAppWidget: GlanceAppWidget = PauseGlanceWidget()

    companion object {
        /**
         * Aggiorna tutti i widget istanziati sulla home screen.
         * Chiamato da SessionManager dopo startSession/endSession e da
         * LastDuration.save (la durata mostrata sul widget).
         *
         * Nota su una latenza osservata (non risolvibile da qui): su
         * device/emulatore, il ridisegno effettivo del widget piazzato può
         * restare visibilmente indietro fino a un minuto o più dopo questa
         * chiamata, pur risultando nei log che Glance ha già ricomposto e
         * chiuso la sessione molto prima — il collo di bottiglia è nel
         * ridisegno lato sistema/launcher dell'AppWidgetHostView, non nella
         * generazione delle RemoteViews da parte di questo codice (un
         * secondo `updateAll()` a distanza di pochi secondi, provato
         * durante lo sviluppo, non ha misurabilmente accelerato nulla — la
         * ricomposizione Glance risultava già conclusa dai log ben prima
         * che il disegno a schermo si aggiornasse). Per una sessione attiva
         * questo si autocorregge da solo entro il tick successivo (60s);
         * per la fine sessione, l'aggiornamento periodico di sistema ogni
         * 30 minuti (updatePeriodMillis in widget_pause_info.xml) resta la
         * rete di sicurezza ultima, la stessa già accettata dal widget
         * originale prima di questa revisione.
         */
        private const val PREVIEW_PREFS = "calm_otter_widget"
        private const val KEY_PREVIEW_VERSION = "preview_version"

        /**
         * Pubblica l'anteprima vera nella scelta dei widget (Android 15+),
         * una volta per versione dell'app: il sistema limita quante volte la
         * si può impostare. Prima di Android 15 resta `previewLayout`.
         */
        fun publishPreviewsOnce(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return
            val prefs = context.getSharedPreferences(PREVIEW_PREFS, Context.MODE_PRIVATE)
            if (prefs.getInt(KEY_PREVIEW_VERSION, 0) == BuildConfig.VERSION_CODE) return
            CoroutineScope(Dispatchers.Default).launch {
                val ok = runCatching {
                    GlanceAppWidgetManager(context).setWidgetPreviews(PauseWidgetProvider::class)
                }.getOrNull() == GlanceAppWidgetManager.SET_WIDGET_PREVIEWS_RESULT_SUCCESS
                if (ok) prefs.edit { putInt(KEY_PREVIEW_VERSION, BuildConfig.VERSION_CODE) }
            }
        }

        fun updateAllWidgets(context: Context) {
            CoroutineScope(Dispatchers.Default).launch {
                PauseGlanceWidget().updateAll(context)
            }
        }
    }
}
