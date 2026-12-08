package com.calmotter.app

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import androidx.annotation.ColorRes
import androidx.compose.ui.graphics.Color
import android.os.Build
import androidx.core.content.edit
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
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
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontStyle
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.color.ColorProvider
import com.calmotter.app.ui.theme.paletteFor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Le tre durate che il widget offre quando è largo: la pausa respiro, mezz'ora, un'ora. */
internal val WIDGET_DURATIONS = listOf(10, 30, 60)

/**
 * Come si dispone il widget, scelto dalla misura vera (SizeMode.Exact): non
 * ci sono taglie fisse, ogni larghezza e altezza cade in una di queste.
 */
internal enum class WidgetLayout {
    /** Stretto: lontra e durata una sopra l'altra. */
    COMPACT,
    /** Basso: una pillola con lontra, "Pausa" e la durata. */
    PILL,
    /** Basso e largo: lontra e le tre durate da toccare. */
    DURATIONS,
    /** Alto e stretto: lontra grande, "Inizia una pausa", la durata. */
    TALL,
    /** Alto e largo: lontra e frase del giorno, sotto le tre durate. */
    FULL,
}

internal fun widgetLayoutFor(size: DpSize): WidgetLayout {
    val w = size.width.value
    val h = size.height.value
    return when {
        w < 100f -> WidgetLayout.COMPACT
        h < 100f -> if (w < 200f) WidgetLayout.PILL else WidgetLayout.DURATIONS
        w < 180f -> WidgetLayout.TALL
        else -> WidgetLayout.FULL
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
 * scorciatoia per iniziare una pausa**. Si adatta a qualunque misura
 * ([widgetLayoutFor]): da 1×1 (lontra e durata) fino ai formati larghi, dove
 * offre tre durate da toccare ([WIDGET_DURATIONS]) e, se è anche alto, la
 * frase del giorno. Colori dalla palette dell'app, chiaro e scuro.
 *
 * Durante una pausa il launcher è coperto dalla schermata della pausa, quindi
 * il widget mostra solo "In pausa", senza conto alla rovescia: si aggiorna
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
    val size = LocalSize.current
    val layout = widgetLayoutFor(size)
    val mainCd = if (active) context.getString(R.string.widget_open_pause)
        else context.getString(R.string.widget_start_duration, durationWords(context, lastMinutes))
    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(colors.background)
            .cornerRadius(20.dp)
            .clickable(actionRunCallback<PauseWidgetTapAction>())
            .semantics { contentDescription = mainCd },
        contentAlignment = Alignment.Center,
    ) {
        if (active) {
            ActiveContent(context, layout, size, colors)
        } else when (layout) {
            WidgetLayout.COMPACT -> CompactContent(lastMinutes, size, colors)
            WidgetLayout.PILL -> PillContent(context, lastMinutes, size, colors)
            WidgetLayout.DURATIONS -> DurationsContent(context, lastMinutes, size, colors)
            WidgetLayout.TALL -> TallContent(context, lastMinutes, size, colors)
            WidgetLayout.FULL -> FullContent(context, lastMinutes, size, colors)
        }
    }
}

private fun Float.clamp(min: Float, max: Float) = coerceIn(min, max)

@Composable
private fun Otter(size: Dp, colors: WidgetColors) {
    Image(
        provider = ImageProvider(R.drawable.ic_otter_widget_mark),
        contentDescription = null,
        colorFilter = ColorFilter.tint(colors.accent),
        modifier = GlanceModifier.size(size),
    )
}

@Composable
private fun CompactContent(lastMinutes: Int, size: DpSize, colors: WidgetColors) {
    val side = minOf(size.width.value, size.height.value)
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalAlignment = Alignment.CenterVertically) {
        Otter((side * 0.55f).clamp(26f, 64f).dp, colors)
        Text(
            durationPillLabel(lastMinutes),
            maxLines = 1,
            style = TextStyle(
                fontSize = (side * 0.16f).clamp(10f, 15f).sp,
                fontWeight = FontWeight.Bold,
                color = colors.onBackground,
            ),
        )
    }
}

@Composable
private fun PillContent(context: Context, lastMinutes: Int, size: DpSize, colors: WidgetColors) {
    val h = size.height.value
    Row(
        modifier = GlanceModifier.padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Otter((h * 0.6f).clamp(30f, 52f).dp, colors)
        Spacer(GlanceModifier.width(10.dp))
        Column {
            Text(
                context.getString(R.string.widget_label_idle),
                maxLines = 1,
                style = TextStyle(fontSize = (h * 0.2f).clamp(13f, 17f).sp, fontWeight = FontWeight.Bold, color = colors.onBackground),
            )
            Text(
                durationPillLabel(lastMinutes),
                maxLines = 1,
                style = TextStyle(fontSize = (h * 0.17f).clamp(11f, 14f).sp, color = colors.onBackground),
            )
        }
    }
}

@Composable
private fun DurationsContent(context: Context, lastMinutes: Int, size: DpSize, colors: WidgetColors) {
    val h = size.height.value
    Row(
        modifier = GlanceModifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Otter((h * 0.75f).clamp(32f, 56f).dp, colors)
        Spacer(GlanceModifier.width(10.dp))
        DurationPills(context, lastMinutes, height = (h - 16f).clamp(36f, 56f).dp, colors = colors)
    }
}

@Composable
private fun TallContent(context: Context, lastMinutes: Int, size: DpSize, colors: WidgetColors) {
    val side = minOf(size.width.value, size.height.value)
    Column(
        modifier = GlanceModifier.padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Otter((side * 0.45f).clamp(40f, 96f).dp, colors)
        Spacer(GlanceModifier.height(6.dp))
        Text(
            context.getString(R.string.widget_start_pause),
            maxLines = 2,
            style = TextStyle(
                fontSize = (side * 0.12f).clamp(13f, 18f).sp,
                fontWeight = FontWeight.Bold,
                color = colors.onBackground,
                textAlign = TextAlign.Center,
            ),
        )
        Text(
            durationPillLabel(lastMinutes),
            maxLines = 1,
            style = TextStyle(fontSize = (side * 0.1f).clamp(11f, 15f).sp, color = colors.onBackground),
        )
    }
}

@Composable
private fun FullContent(context: Context, lastMinutes: Int, size: DpSize, colors: WidgetColors) {
    val h = size.height.value
    val phrases = context.resources.getStringArray(R.array.pause_phrases)
    // La frase del giorno, la stessa del Riepilogo (HistoryScreen, ClosingPhraseCard).
    val phrase = phrases[Math.floorMod(System.currentTimeMillis() / 86_400_000L, phrases.size.toLong()).toInt()]
    val pillHeight = (h * 0.32f).clamp(40f, 56f)
    Column(modifier = GlanceModifier.fillMaxSize().padding(14.dp)) {
        Row(
            modifier = GlanceModifier.fillMaxWidth().defaultWeight(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Otter((h - pillHeight - 40f).clamp(36f, 88f).dp, colors)
            Spacer(GlanceModifier.width(12.dp))
            Text(
                phrase,
                maxLines = if (h < 150f) 2 else 4,
                style = TextStyle(
                    fontSize = (h * 0.1f).clamp(13f, 17f).sp,
                    fontStyle = FontStyle.Italic,
                    color = colors.onBackground,
                ),
                modifier = GlanceModifier.defaultWeight(),
            )
        }
        Spacer(GlanceModifier.height(8.dp))
        DurationPills(context, lastMinutes, height = pillHeight.dp, colors = colors)
    }
}

/**
 * Le tre durate, a larghezza uguale. Quella scelta l'ultima volta è piena,
 * le altre velate. Ognuna è un pulsante a sé per TalkBack.
 */
@Composable
private fun DurationPills(context: Context, lastMinutes: Int, height: Dp, colors: WidgetColors) {
    Row(modifier = GlanceModifier.fillMaxWidth().height(height)) {
        WIDGET_DURATIONS.forEachIndexed { i, minutes ->
            if (i > 0) Spacer(GlanceModifier.width(6.dp))
            val selected = minutes == lastMinutes
            val cd = context.getString(R.string.widget_start_duration, durationWords(context, minutes))
            Box(
                modifier = GlanceModifier
                    .defaultWeight()
                    .fillMaxHeight()
                    .background(if (selected) colors.primary else colors.veil)
                    .cornerRadius(height / 2)
                    .clickable(actionRunCallback<PauseWidgetTapAction>(actionParametersOf(MinutesKey to minutes)))
                    .semantics { contentDescription = cd },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    durationPillLabel(minutes),
                    maxLines = 1,
                    style = TextStyle(
                        fontSize = (height.value * 0.3f).clamp(12f, 15f).sp,
                        fontWeight = FontWeight.Bold,
                        color = if (selected) colors.onPrimary else colors.onBackground,
                    ),
                )
            }
        }
    }
}

@Composable
private fun ActiveContent(context: Context, layout: WidgetLayout, size: DpSize, colors: WidgetColors) {
    val h = size.height.value
    val side = minOf(size.width.value, h)
    val label = context.getString(R.string.widget_label_active)
    when (layout) {
        WidgetLayout.COMPACT -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Otter((side * 0.55f).clamp(26f, 64f).dp, colors)
            Text(label, maxLines = 1, style = TextStyle(fontSize = (side * 0.15f).clamp(10f, 14f).sp, fontWeight = FontWeight.Bold, color = colors.onBackground))
        }
        WidgetLayout.PILL, WidgetLayout.DURATIONS -> Row(verticalAlignment = Alignment.CenterVertically) {
            Otter((h * 0.6f).clamp(30f, 52f).dp, colors)
            Spacer(GlanceModifier.width(10.dp))
            Column {
                Text(label, maxLines = 1, style = TextStyle(fontSize = (h * 0.2f).clamp(13f, 17f).sp, fontWeight = FontWeight.Bold, color = colors.onBackground))
                if (layout == WidgetLayout.DURATIONS) {
                    Text(context.getString(R.string.widget_active_hint), maxLines = 1, style = TextStyle(fontSize = 12.sp, color = colors.onBackground))
                }
            }
        }
        WidgetLayout.TALL, WidgetLayout.FULL -> Column(
            modifier = GlanceModifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Otter((side * 0.45f).clamp(40f, 96f).dp, colors)
            Spacer(GlanceModifier.height(6.dp))
            Text(label, maxLines = 1, style = TextStyle(fontSize = (side * 0.12f).clamp(14f, 20f).sp, fontWeight = FontWeight.Bold, color = colors.onBackground))
            // Il suggerimento solo se c'è spazio: troncato a metà non aiuta.
            if (h >= 160f) Text(
                context.getString(R.string.widget_active_hint),
                maxLines = 2,
                style = TextStyle(fontSize = 12.sp, color = colors.onBackground, textAlign = TextAlign.Center),
            )
        }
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
