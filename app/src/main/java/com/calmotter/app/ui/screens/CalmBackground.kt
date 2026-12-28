package com.calmotter.app.ui.screens

import androidx.compose.ui.res.painterResource
import androidx.annotation.DrawableRes
import com.calmotter.app.ui.theme.muted
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.layout.size
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.pow
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Velo tenue di "primary" sullo sfondo (più percepibile in alto, sfuma verso
 * il neutro scendendo). Dà un accenno di identità di marca (segue la
 * palette Sage/Lavender/Terracotta scelta) senza introdurre un blocco di
 * colore saturo: coerente con la scelta di tenere il resto della UI su
 * tinte tenui (vedi specs/home-and-settings "Living Pond redesign").
 *
 * Usato da Home, Onboarding, BlockScreen, e le schermate di Pausa di gruppo
 * (GroupPauseHostScreen/GroupPauseJoinScreen/GroupPauseCountdownScreen e,
 * dalla Fase 2, GroupPauseBluetoothLobbyHostScreen/
 * GroupPauseBluetoothLobbyJoinScreen — vedi specs/group-pause/) — stessa
 * categoria "di rito"/apertura di una pausa, non amministrazione.
 * Deliberatamente NON usato su Settings/Cronologia:
 * quelle restano schermate di navigazione/amministrazione, non "schermate
 * di apertura" o di sessione attiva.
 */
@Composable
fun Modifier.calmBackground(): Modifier {
    val primary = MaterialTheme.colorScheme.primary
    return this.background(
        brush = Brush.verticalGradient(
            colors = listOf(primary.copy(alpha = 0.09f), primary.copy(alpha = 0.02f))
        )
    )
}

/**
 * Contenitore standard per una schermata a pagina intera dell'app.
 *
 * Esiste perché le schermate erano `Column(fillMaxSize)` senza scorrimento:
 * quando il contenuto non ci stava — dimensione carattere di sistema
 * ingrandita, schermo corto — veniva semplicemente tagliato via, **in
 * silenzio**. Sulla Home a `font_scale 1.5` sparivano il bottone "Tempo
 * insieme" e la scorciatoia "Di nuovo con…", senza comparire nemmeno
 * nell'albero delle semantiche: nessun segno che mancasse qualcosa.
 *
 * `heightIn(min = maxHeight)` insieme allo scorrimento è ciò che permette di
 * non cambiare l'aspetto nel caso normale: finché il contenuto ci sta, la
 * colonna è alta quanto il viewport e [verticalArrangement] lo dispone come
 * prima (di solito centrato); quando non ci sta, cresce e scorre.
 *
 * **`maxHeight` va misurato dentro l'area sicura, non fuori.** Il
 * [BoxWithConstraints] sta perciò *dentro* `safeDrawingPadding()` e non
 * attorno: misurandolo fuori, `maxHeight` includeva barra di stato e barra
 * di navigazione, cioè spazio che la colonna non ha, e
 * `heightIn(min = maxHeight)` la rendeva più alta del suo viewport esattamente
 * di quegli inset. Conseguenze osservate (bug reale, targetSdk 37 impone
 * l'edge-to-edge quindi gli inset non sono mai zero): ogni schermata restava
 * scorrevole di quei ~70-100dp anche con contenuto che ci stava
 * comodamente, e [verticalArrangement] aveva quello spazio in più da
 * distribuire — sulla Home finiva tutto nell'unico spazio fra "Tempo insieme"
 * e la card della cronologia, e lo scorrimento residuo spostava l'otter dal
 * suo ancoraggio fisso, rimettendo in moto la transizione condivisa verso
 * BlockScreen (vedi [OtterAnchoredScreen]).
 *
 * `calmBackground()` resta invece sul Box esterno a schermo pieno: il velo
 * di colore deve continuare a passare sotto le barre di sistema.
 *
 * Nota per chi la usa: dentro uno scorrimento verticale **non si può usare
 * `Modifier.weight`** — l'altezza disponibile è infinita. Per distribuire
 * spazio, [verticalArrangement] (`Center`, `SpaceBetween`) fa quel lavoro.
 */
@Composable
fun CalmScreenColumn(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    horizontalAlignment: Alignment.Horizontal = Alignment.CenterHorizontally,
    verticalArrangement: Arrangement.Vertical = Arrangement.Center,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(modifier = modifier.fillMaxSize().calmBackground()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = maxHeight)
                    .pageWidth()
                    .padding(contentPadding),
                horizontalAlignment = horizontalAlignment,
                verticalArrangement = verticalArrangement,
                content = content,
            )
        }
    }
}

/**
 * Il contenuto di una pagina centrato nello spazio sopra i bottoni in fondo,
 * dentro [CalmScreenColumn]. Due spazi elastici sopra e sotto invece di una
 * `Column` con `weight(1f)`: quella riceveva un'altezza fissa (lo spazio che
 * restava), e se il contenuto non ci stava veniva **tagliato** invece di far
 * scorrere la pagina — segnalato sulla pagina del QR, dove su uno schermo
 * più piccolo sparivano le pillole "Inizia tra", l'attività e il conto alla
 * rovescia. Con gli spazi elastici, se il contenuto sta resta centrato e i
 * bottoni in fondo; se non sta, gli spazi vanno a zero e la pagina scorre.
 */
@Composable
fun ColumnScope.CenteredInRemainingSpace(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Spacer(modifier = Modifier.weight(1f))
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content,
    )
    Spacer(modifier = Modifier.weight(1f))
}

/**
 * Card tinta arrotondata per raggruppare il contenuto di una schermata —
 * stesso linguaggio visivo di `WeekOverviewCard` in HistoryScreen.kt
 * (`Surface` con `RoundedCornerShape(20.dp)` e `primary` al 6% di opacità).
 *
 * Nata condivisa per le schermate di Tempo Insieme (lobby host/join,
 * pagina QR, conto alla rovescia): quelle l'hanno persa in una passata
 * successiva — sfondo piatto come il resto del flusso, segnalato — ma
 * resta l'unica chiamante rimasta, la frase di chiusura della cronologia
 * vuota (`HistoryScreen.kt`), dove il riquadro tinto continua a separare
 * la frase citata dal resto della pagina. Non orfana quindi, solo con un
 * chiamante solo invece di cinque.
 */
@Composable
fun CalmCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.06f),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            content = content,
        )
    }
}

/**
 * La tinta tenue sotto un testo `primary`: bottoni secondari e modo scelto in
 * Home. Più tenue al buio: a 0.14 il testo `primary` di Still Water scuro
 * scendeva a ~4.4:1 sulla tinta (misurato 2026-12-20, ora che anche "Sblocca"
 * in pausa è tonale).
 */
@Composable
internal fun calmTonalColor(): Color = MaterialTheme.colorScheme.primary.copy(
    alpha = if (MaterialTheme.colorScheme.background.luminance() < 0.5f) 0.09f else 0.14f,
)

/**
 * Azione secondaria "invitante": un `FilledTonalButton` tinta di palette,
 * per le scorciatoie che prima erano `TextButton` nudi e si leggevano come
 * testo invece che come qualcosa da toccare (segnalato: "le CTA secondarie
 * sembrano poco invitanti").
 *
 * Stessa ricetta del bottone dell'obiettivo settimanale in
 * `HistoryScreen.kt`, qui condivisa invece che ricopiata: i colori sono
 * **espliciti** perché `ButtonDefaults.filledTonalButtonColors()` userebbe
 * `secondaryContainer`/`onSecondaryContainer`, ruoli che
 * `CalmOtterTheme.kt` non personalizza per palette e che cadrebbero sul
 * viola di base di Material3 qualunque tema sia scelto (stessa trappola di
 * `surfaceVariant` documentata in CLAUDE.md). Con cinque punti d'uso, quel
 * dettaglio è meglio che viva in un posto solo.
 *
 * Resta comunque *sotto* all'azione primaria della schermata, che è un
 * `Button` pieno: il contenitore qui è al 14% di `primary`, non pieno.
 */
@Composable
fun CalmSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: @Composable (() -> Unit)? = null,
    // Più stretto per due bottoni affiancati (Home): il padding di default
    // di M3 (24dp per lato) lasciava poco posto all'etichetta.
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
) {
    FilledTonalButton(
        onClick = onClick,
        modifier = modifier,
        contentPadding = contentPadding,
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = calmTonalColor(),
            contentColor = MaterialTheme.colorScheme.primary,
        ),
    ) {
        if (leadingIcon != null) {
            leadingIcon()
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(text = text, textAlign = TextAlign.Center)
    }
}

/**
 * CTA secondaria "a link nudo": testo colorato `primary` + "›", nessun
 * contenitore — stessa forma di [SessionsSummaryLink] in HomeSummary.kt,
 * estratta qui perché ora ha due chiamanti (prima solo
 * [GroupPauseBluetoothLobbyHostScreen], inline) e un terzo in arrivo
 * ([GroupPauseBluetoothLobbyJoinScreen]). Rispetto a [CalmSecondaryButton]
 * — pastiglia tinta — questo trattamento è quello giusto quando anche un
 * contenitore pieno "pesa" troppo sulla schermata: vedi la nota
 * sull'inversione di trattamento in specs/group-pause/design.md, la stessa
 * CTA ("Preferisci un codice o un QR?") è passata da un verso all'altro a
 * seconda di quanto altro c'era intorno.
 */
@Composable
fun CalmLinkRow(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val linkColor = MaterialTheme.colorScheme.primary
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = linkColor,
        )
        Text(
            text = "›",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = linkColor,
            modifier = Modifier.padding(start = 6.dp).clearAndSetSemantics {},
        )
    }
}

/**
 * Specchio d'acqua + anello dietro l'otter, condiviso da tutte le
 * schermate "in attesa" di Tempo Insieme — prima ognuna era per conto
 * suo: solo [GroupPauseBluetoothLobbyHostScreen]'s `ParticipantRing` (non
 * riusabile qui, disegna anche i satelliti dei partecipanti) e
 * `GroupPauseChooserScreen`'s `TandemPawsMedallion` (non riusabile
 * direttamente, disegnava a mano lo stesso identico specchio d'acqua)
 * avevano un trattamento del genere, le altre (lobby join in tutti i suoi
 * stati, l'inserimento manuale del codice, il ripiego senza permesso
 * fotocamera) avevano solo l'otter da solo, o niente affatto — l'ultima,
 * unica schermata dell'intero flusso senza mascotte. Segnalato ("si legge
 * come a metà, troppo vuoto"): un'icona piccola dentro a un
 * [CalmScreenColumn] a piena altezza si perde nello spazio, mentre lo
 * stesso spazio pieno dall'anello dell'host si legge come intenzionale.
 *
 * **Cinque livelli, gli stessi di `TandemPawsMedallion`** (segnalato:
 * "unificare la grafica" fra la lobby join e il resto del flusso, invece
 * di due disegni simili ma diversi mantenuti a mano in due file) —
 * proporzioni ricavate dallo stesso riferimento a 224dp che
 * `TandemPawsMedallion` usava per i propri raggi, quindi identiche a
 * qualunque [size] venga passata:
 *
 * 1. anello di contorno, sempre pieno e tenue — il bordo dello stagno;
 * 2. anello **tratteggiato** appena dentro, la cui opacità segue [dashed]
 *    (più tenue quando questa schermata non sta ancora facendo nulla di
 *    concreto — permesso mancante, ricerca non partita — più marcato
 *    quando lo sta facendo: connessione in corso, in attesa dell'host,
 *    codice pronto da digitare);
 * 3-5. i tre dischi dello stagno (velato, pallido, chiaro al centro).
 *
 * `pulsing` aggiunge le stesse increspature della Home (`AmbientRipples`
 * in HomePond.kt: stesso colore `tertiary`, stessa idea di anelli che
 * rallentano e svaniscono), ma **in loop continuo invece che a scatto
 * unico**: la Home rappresenta un sasso caduto nell'acqua (le onde
 * finiscono), qui rappresentano una ricerca Bluetooth che può durare
 * minuti — fermarle dopo pochi secondi, come fa la Home, avrebbe detto
 * "ho smesso di cercare" mentre la ricerca è ancora attiva. Non è
 * [AmbientRipples] stessa (pensata per una tela grande quanto lo
 * schermo, ancorata a un centro calcolato altrove): la stessa idea
 * visiva, scalata al riquadro di questo specchio d'acqua.
 *
 * Il contenuto dell'otter resta un parametro: schermate diverse ci
 * mettono mascotte diverse (`OtterZenMark`, `OtterTapMark`,
 * `TogetherMark`).
 */
@Composable
fun OtterRingIllustration(
    dashed: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 160.dp,
    pulsing: Boolean = false,
    otter: @Composable () -> Unit,
) {
    val ringColor = MaterialTheme.colorScheme.primary
    val pondColor = MaterialTheme.colorScheme.tertiary
    val pondBright = MaterialTheme.colorScheme.surfaceBright
    // Increspature a scatti (10 al secondo), non a ogni fotogramma — stessa
    // misura già fatta per il puntino della pagina QR e per questa stessa
    // ricerca prima che si spostasse qui, vedi
    // specs/group-pause/design.md "The pulse was implemented wrong the
    // first time". `remember(pulsing)` invece di un `if` attorno alla
    // chiamata: l'effetto deve ripartire da zero ogni volta che la ricerca
    // si riattiva, non continuare da dove aveva lasciato l'ultima volta.
    val pulse = if (pulsing) rememberRipplePulse() else null

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val outer = this.size.minDimension / 2f
            fun r(diameterDp: Float) = outer * (diameterDp / 224f)

            drawCircle(
                color = ringColor,
                radius = outer - 0.5.dp.toPx(),
                alpha = 0.18f,
                style = Stroke(width = 1.dp.toPx()),
            )
            // `dashed` sceglie fra due trattamenti davvero diversi, non
            // solo due tratteggi — bug trovato sull'emulatore prima di
            // committare: la prima stesura usava un `pathEffect`
            // tratteggiato in *entrambi* i rami (solo il passo cambiava),
            // quindi l'anello non diventava mai pieno per gli stati
            // "pronto" (ricerca attiva, connessione in corso...) di
            // lobby join/host — lo stesso identico anello tratteggiato di
            // `TandemPawsMedallion`, sempre, qualunque fosse `dashed`.
            // `dashed = true` riusa esattamente i valori di
            // `TandemPawsMedallion` (dash 4/6, alfa .25): quel medaglione
            // non ha un concetto di "pronto", il suo anello è sempre
            // tratteggiato per scelta decorativa, quindi vi passa
            // `dashed = true` fisso — non una terza variante da mantenere
            // a parte.
            drawCircle(
                color = ringColor,
                radius = r(190f),
                alpha = if (dashed) 0.25f else 0.22f,
                style = Stroke(
                    width = 1.dp.toPx(),
                    cap = StrokeCap.Round,
                    pathEffect = if (dashed) {
                        PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 6.dp.toPx()))
                    } else {
                        null
                    },
                ),
            )
            drawCircle(color = pondColor, radius = r(168f), alpha = 0.28f)
            drawCircle(color = pondColor, radius = r(136f), alpha = 0.75f)
            drawCircle(color = pondBright, radius = r(96f))

            if (pulse != null) {
                val t = pulse.value
                val baseRadius = r(96f)
                val maxExtra = outer - baseRadius
                listOf(0f, 0.33f, 0.66f).forEach { phase ->
                    val localT = (t + phase) % 1f
                    val eased = localT.pow(0.8f)
                    drawCircle(
                        color = pondColor,
                        radius = baseRadius + eased * maxExtra,
                        alpha = (1f - localT) * 0.85f,
                        style = Stroke(width = (2.5f - 1.7f * eased).dp.toPx()),
                    )
                }
            }
        }
        otter()
    }
}

@Composable
private fun rememberRipplePulse(periodMillis: Int = 2200, stepsPerSecond: Int = 10): State<Float> {
    val fractionState = remember { mutableFloatStateOf(0f) }
    var fraction by fractionState
    LaunchedEffect(periodMillis, stepsPerSecond) {
        val steps = (periodMillis / 1000f * stepsPerSecond).toInt().coerceAtLeast(1)
        val stepMillis = (1000f / stepsPerSecond).toLong()
        while (true) {
            withInfiniteAnimationFrameMillis { now ->
                val step = ((now % periodMillis) / periodMillis.toFloat() * steps).toInt()
                val next = step / steps.toFloat()
                if (next != fraction) fraction = next
            }
            delay(stepMillis)
        }
    }
    return fractionState
}

/**
 * Il campo di testo dell'app, uno solo per tutti i punti in cui si scrive:
 * password, nome della persona di fiducia, codice invito, ricerca fra le
 * app consentite.
 *
 * Prima ogni punto usava `OutlinedTextField` con i valori di serie di
 * Material 3 — contorno sottile, angoli appena smussati, etichetta che
 * galleggia dentro la tacca del bordo. Il design del redesign li vuole
 * diversi, ed è stato segnalato: **contenitore pieno, angoli da 16, e un
 * segnaposto al posto dell'etichetta flottante** (nel mockup la `<label>` è
 * marcata `sr-only`, cioè esiste solo per i lettori di schermo).
 *
 * Le tinte non sono gli hex del mockup ma ruoli di tema, come per ogni
 * altro pezzo condiviso: `#f3f4f0` e `#dce3dc` resterebbero grigio-verdi in
 * tutte e otto le combinazioni di palette e tema. Il contenitore è
 * `primary` al 6% — appena più tenue del 8% delle pastiglie non
 * selezionate, perché un campo vuoto non deve competere con un bottone — e
 * il bordo passa da `primary` al 18% a `primary` pieno quando il campo ha
 * il fuoco, che è il modo del mockup di dire "stai scrivendo qui".
 *
 * **L'etichetta resta, ma per chi non vede.** Un segnaposto sparisce appena
 * si digita: chi usa TalkBack si ritroverebbe un campo muto a metà
 * compilazione. Qui [label] fa da segnaposto *e* da `contentDescription`
 * del campo, quindi il lettore di schermo continua ad annunciarlo anche a
 * campo pieno.
 */
// `VisualTransformation` è deprecata in favore di `SecureTextField`, che però
// vuole un `TextFieldState`: `rememberTextFieldState` lo salva nel Bundle, dove
// una password in chiaro non deve finire (vedi CLAUDE.md, StateRestorationTest).
@Suppress("DEPRECATION")
@Composable
fun CalmTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    singleLine: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
) {
    val primary = MaterialTheme.colorScheme.primary
    val onSurface = MaterialTheme.colorScheme.onSurface
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        enabled = enabled,
        singleLine = singleLine,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        visualTransformation = visualTransformation,
        // Niente `label`: al suo posto il segnaposto, come nel mockup.
        placeholder = { Text(label) },
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        shape = RoundedCornerShape(16.dp),
        // Colori passati a uno a uno: i valori di serie pescano da
        // `surfaceVariant`/`onSurfaceVariant`, ruoli che CalmOtterTheme non
        // personalizza e che comparirebbero quindi nel viola di serie di
        // Material 3, indipendentemente dalla palette scelta (la stessa
        // trappola documentata in CLAUDE.md).
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = primary.copy(alpha = 0.06f),
            unfocusedContainerColor = primary.copy(alpha = 0.06f),
            disabledContainerColor = primary.copy(alpha = 0.04f),
            focusedBorderColor = primary,
            unfocusedBorderColor = primary.copy(alpha = 0.18f),
            disabledBorderColor = primary.copy(alpha = 0.10f),
            focusedTextColor = onSurface,
            unfocusedTextColor = onSurface,
            focusedPlaceholderColor = MaterialTheme.colorScheme.muted(0.45f),
            unfocusedPlaceholderColor = MaterialTheme.colorScheme.muted(0.45f),
            focusedLeadingIconColor = primary,
            unfocusedLeadingIconColor = onSurface.copy(alpha = 0.55f),
            focusedTrailingIconColor = primary,
            unfocusedTrailingIconColor = onSurface.copy(alpha = 0.55f),
            cursorColor = primary,
        ),
        modifier = modifier.semantics { contentDescription = label },
    )
}

/** Le due misure di [CalmPill]: normale (durate, scelte principali) e piccola (filtri, scelte dentro un dialogo). */
enum class CalmPillSize(val horizontal: Dp, val vertical: Dp, val fontSize: TextUnit) {
    Regular(16.dp, 8.dp, TextUnit.Unspecified),
    Small(12.dp, 6.dp, 13.sp),
}

/**
 * Padding dei bottoni principali alti 48dp: niente padding verticale, il
 * testo è centrato dall'altezza minima. Prima l'altezza era fissa (48dp) e
 * il padding di default (che li porterebbe a 52dp) veniva schiacciato; col
 * testo grande di sistema la scritta usciva tagliata ("Sblocca" al 200%).
 * Con `heightIn(min = 48.dp)` e questo padding restano 48dp a testo
 * normale e crescono quando serve.
 */
internal val CtaPadding = PaddingValues(horizontal = 24.dp)

/**
 * Margine laterale di ogni pagina, uno solo per tutta l'app. Prima ce
 * n'erano quattro (16, 24, 32, 40dp) a seconda della schermata, e le CTA a
 * fondo pagina cambiavano larghezza passando da una all'altra ("Sblocca"
 * più stretto di "Tempo insieme" nello stesso punto dello schermo). Le CTA
 * ancorate in fondo stanno a tutta larghezza dentro questo margine.
 */
val PageMargin = 24.dp

/**
 * Larghezza massima del contenuto di una pagina. Su tablet e pieghevoli
 * aperti le righe, i campi e le CTA a tutta larghezza diventavano lunghi
 * 1280dp (e i cerchi dei giorni nell'editor delle pause enormi): oltre
 * questa misura la colonna resta di [MaxPageWidth], centrata, e lo sfondo
 * continua a riempire lo schermo. Su un telefono non cambia nulla.
 */
val MaxPageWidth = 600.dp

/**
 * Limita la larghezza a [MaxPageWidth] e centra. Va messo **dopo** il
 * `verticalScroll` quando c'è, così si scorre anche toccando i margini
 * vuoti ai lati; dopo `safeDrawingPadding()` negli altri casi.
 */
fun Modifier.pageWidth(): Modifier =
    this.wrapContentWidth(Alignment.CenterHorizontally)
        .widthIn(max = MaxPageWidth)
        .fillMaxWidth()

/**
 * Rientro in più per il solo testo centrato di più righe (frasi, spiegazioni)
 * sulle pagine "a otter" (blocco, lobby, chiusura): è ciò che prima davano
 * i margini da 32-40dp, cioè righe più corte, senza stringere anche bottoni
 * e card.
 */
val CenteredTextInset = 16.dp

/**
 * La pillola di scelta dell'app, una sola per tutte le schermate: prima ne
 * esistevano sette copie quasi uguali (durate in Home e in lobby, minuti
 * della pagina QR, obiettivo, profili, risposte del momento di chiusura,
 * scelte delle pause programmate, filtri della Cronologia), con colori già
 * leggermente diversi fra loro. Lo stile è quello della Home, il riferimento
 * documentato: piena (`primary`) quando scelta, `tertiary` al 55% quando no.
 * Disegnata a mano e non FilterChip di M3: i colori di stato di FilterChip
 * derivano da ruoli non personalizzati per palette (vedi la nota su
 * surfaceVariant in CLAUDE.md).
 */
@Composable
fun CalmPill(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    size: CalmPillSize = CalmPillSize.Regular,
    // Decorativa: l'etichetta dice già tutto ("Onde").
    @DrawableRes leadingIcon: Int? = null,
    trailingIcon: ImageVector? = null,
    trailingIconDescription: String? = null,
    isChoice: Boolean = true,
    onClick: () -> Unit,
) {
    val contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.muted(0.65f)
    // Una pillola è quasi sempre una scelta fra alternative (durata, umore,
    // periodo): TalkBack deve dire quale è selezionata, non solo il nome.
    // isChoice = false per le poche che sono un'azione ("Nuovo profilo").
    val semantics = if (isChoice) {
        Modifier.semantics { role = Role.RadioButton; this.selected = selected }
    } else {
        Modifier.semantics { role = Role.Button }
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f),
        modifier = modifier.then(semantics),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = size.horizontal, vertical = size.vertical),
        ) {
            if (leadingIcon != null) {
                Icon(painterResource(leadingIcon), contentDescription = null, tint = contentColor, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = label,
                maxLines = 1,
                fontSize = size.fontSize,
                color = contentColor,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            )
            // Un'azione sulla scelta stessa (es. la matita del profilo):
            // dentro la pillola, così è chiaro a cosa si riferisce.
            if (trailingIcon != null) {
                Spacer(Modifier.width(6.dp))
                Icon(
                    imageVector = trailingIcon,
                    contentDescription = trailingIconDescription,
                    tint = contentColor,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}
