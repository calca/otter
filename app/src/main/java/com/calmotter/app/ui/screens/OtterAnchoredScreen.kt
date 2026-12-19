package com.calmotter.app.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import kotlin.math.roundToInt
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Contenitore delle due schermate che disegnano l'otter — la Home
 * ([MainScreen]) e la schermata di blocco ([BlockScreen]) — con l'unico
 * scopo di **mettere l'otter esattamente nello stesso punto in entrambe**,
 * così che la transizione a elemento condiviso fra le due non abbia nulla da
 * animare e l'otter resti immobile mentre il resto sfuma (vedi MainActivity).
 *
 * ## Perché un contenitore condiviso e non due layout che "coincidono"
 *
 * Prima ogni schermata calcolava quella posizione per conto suo: la Home come
 * padding + intestazione, la schermata di blocco come uno `Spacer` di pari
 * altezza messo lì a mano. Due formule diverse che dovevano dare lo stesso
 * numero — e che infatti hanno smesso di darlo due volte, sempre per una
 * modifica fatta altrove e in perfetta buona fede (un refactor dello scroll,
 * un `Arrangement` cambiato). Ogni volta il sintomo era lo stesso: l'otter
 * che scivola all'avvio della pausa.
 *
 * Qui la posizione è calcolata **una volta sola**, da questo file, per
 * entrambe le schermate: non è più un'invariante da ricordarsi di mantenere,
 * è una cosa che le due schermate non hanno proprio modo di far divergere.
 *
 * ## Dove finisce l'otter
 *
 * Non esattamente al centro geometrico del viewport — un po' più in alto,
 * di [OtterBelowReserveHeight] / 2 — perché "centrare lo slot" e "far
 * *sembrare* centrata la composizione" non sono la stessa cosa: sopra
 * l'otter c'è solo [headerHeight] (spesso 0) più spazio vuoto, sotto c'è
 * sempre del contenuto vero (chip e riepilogo in Home, frase e avatar in
 * blocco). Con lo slot esattamente a metà, quel contenuto reale sotto
 * l'otter e il vuoto sopra non si bilanciano: il centro *percepito* — dove
 * l'occhio vede effettivamente qualcosa, non dove il layout mette il
 * centro dello slot — cade più in basso del centro dello schermo, segnalato
 * come "il contenuto è troppo in basso". [OtterBelowReserveHeight] è una
 * stima fissa, uguale per entrambe le schermate nonostante i loro
 * contenuti sotto l'otter abbiano altezze reali diverse, di quanto sotto
 * l'otter pesa in media — non è misurata dal `below` reale (che differisce
 * fra le due schermate e *quindi* non può entrare in questo calcolo, vedi
 * sotto), quindi resta identica sulle due schermate e non introduce alcuna
 * divergenza fra loro.
 *
 * `gapAboveOtter` è quindi quello che serve perché lo slot alto
 * [OtterSlotHeight] cada a metà **meno la metà di [OtterBelowReserveHeight]**,
 * e [headerHeight] viene sottratto proprio perché l'intestazione della Home
 * (che la schermata di blocco non ha) non sposti di un pixel ciò che viene
 * dopo. La posizione dipende quindi **solo dall'altezza dello schermo**, che
 * è identica nelle due schermate per definizione — non dal contenuto sopra
 * né da quello sotto, che sono diversi (Home: riga sessioni e "Tempo
 * insieme"; blocco: conto alla rovescia, frase, azioni) e la cui altezza
 * reale non compare in nessun calcolo qui, per lo stesso motivo per cui non
 * ci compare quella dell'intestazione: farla entrare (invece di una
 * costante fissa uguale per entrambe) è esattamente il tipo di modifica che
 * ha già fatto scivolare l'otter due volte, vedi sotto.
 *
 * [headerHeight] è un'altezza *fissa*: l'intestazione ci sta dentro, non se
 * la contratta. È deliberato — se potesse crescere (carattere di sistema
 * ingrandito) tornerebbe a spingere giù l'otter nella sola Home, cioè
 * esattamente il bug che questo contenitore esiste per rendere impossibile.
 * [OtterBelowReserveHeight] è fissa per lo stesso motivo.
 *
 * ## I due casi limite, dichiarati
 *
 * - **Contenuto più alto del viewport** (carattere grande, schermo corto):
 *   la colonna cresce e scorre invece di tagliare via il contenuto in
 *   silenzio. Appena si scorre, però, l'otter si stacca dal centro: ancorare
 *   e scorrere non possono valere insieme, e fra un otter fermo e del
 *   contenuto irraggiungibile vince il contenuto.
 * - **Viewport basso** (finestra divisa a metà, pieghevole o tablet in
 *   orizzontale, telefoni piccoli): tutto ciò che sta attorno all'otter
 *   — slot, otter, anello, stagno — si rimpicciolisce dello stesso fattore,
 *   [otterScale], fino a metà. Lo spazio sopra lo slot non scende mai sotto
 *   [HomeHeaderHeight], **in entrambe le schermate**: prima andava a zero e
 *   la Home, l'unica con l'intestazione, si ritrovava l'otter 96dp più in
 *   basso del blocco, e lo stagno (disegnato al centro calcolato) staccato
 *   dallo slot. Quello che non ci sta comunque scorre: lo sfondo e l'otter
 *   persistente di MainActivity seguono lo scorrimento (`scrollState`),
 *   invece di restare fermi sopra il contenuto.
 */
/** Identifica lo slot dell'otter nei test di composizione. */
const val OtterSlotTestTag = "otterSlot"

@Composable
fun OtterAnchoredScreen(
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 0.dp,
    headerHeight: Dp = 0.dp,
    // Fissa come [headerHeight] e per lo stesso motivo — vedi il commento di
    // classe. `footer` (sotto) è un overlay ancorato al vero fondo del
    // viewport, non un ultimo elemento della colonna scorrevole: questa
    // altezza è lo spazio che la colonna lascia libero in fondo perché
    // quell'overlay non copra mai il contenuto vero — vedi [BlockScreen],
    // il primo chiamante ad averne bisogno ("il bottone Unlock deve stare a
    // fondo pagina come le altre CTA, non semplicemente sotto la row di
    // badge").
    footerHeight: Dp = 0.dp,
    // Livello decorativo a piena pagina, disegnato per primo (quindi sotto
    // tutto il resto) e ricevuto già insieme al centro Y dell'otter — vedi
    // [AmbientRipples] in MainScreen.kt, l'unico chiamante: le onde partono
    // dallo stesso punto fisso in cui questo contenitore mette l'otter,
    // invece che dal centro del proprio, piccolo riquadro. Non è
    // sessionActive-gated qui: quella decisione resta a chi lo passa
    // (BlockScreen non passa nulla, quindi resta vuoto di default).
    background: @Composable BoxScope.(otterCenterY: Dp, otterScale: Float) -> Unit = { _, _ -> },
    header: @Composable BoxScope.() -> Unit = {},
    otter: @Composable BoxScope.() -> Unit,
    // CTA ancorata al fondo vero del viewport (stesso trattamento delle CTA
    // a fondo pagina del resto dell'app), non al fondo del contenuto
    // scorrevole: un `Box` allineato in basso, fuori dalla `Column` che
    // scorre/centra l'otter, così resta ferma anche quando quel contenuto
    // scorre. Vuota di default — nessun chiamante esistente (solo Home la
    // usava finora) ne aveva bisogno. Prima di `below`, non dopo: la
    // lambda finale di una chiamata resta quella di `below`, come già per
    // tutti i chiamanti esistenti — un `footer` per ultimo l'avrebbe
    // rotta silenziosamente (well, in realtà no: `below` non ha default,
    // quindi sarebbe stato un errore di compilazione subito visibile, ma
    // comunque da evitare).
    footer: @Composable BoxScope.() -> Unit = {},
    // Passato da fuori solo da chi disegna qualcosa che deve scorrere
    // insieme allo slot senza starci dentro: l'otter persistente di
    // MainActivity.
    scrollState: ScrollState = rememberScrollState(),
    below: @Composable ColumnScope.() -> Unit,
) {
    // calmBackground sul Box esterno a schermo pieno, non sulla colonna: il
    // velo di colore deve passare sotto le barre di sistema (edge-to-edge
    // imposto da targetSdk 37).
    Box(modifier = modifier.fillMaxSize().calmBackground()) {
        // BoxWithConstraints *dentro* safeDrawingPadding: misurato fuori,
        // maxHeight conterebbe anche le barre di sistema, e sia il centro
        // calcolato qui sotto sia heightIn(min) risulterebbero sbagliati
        // esattamente di quegli inset — vedi [CalmScreenColumn]. Vale anche
        // per [footer]: stando dentro questo stesso `BoxWithConstraints`,
        // l'inset della barra di navigazione lo consuma già
        // `safeDrawingPadding()` qui, non serve applicarlo una seconda volta.
        BoxWithConstraints(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
            val scale = otterScale(maxHeight)
            val slotHeight = OtterSlotHeight * scale
            val otterCenterY = otterCenterY(maxHeight)
            val gapAboveOtter = (otterCenterY - slotHeight / 2 - headerHeight)
                .coerceAtLeast(0.dp)
            // Finestra bassa davvero (orizzontale, finestra divisa): la CTA
            // in fondo smette di essere fissa e diventa l'ultimo elemento
            // della colonna. Fissa, in 400dp ne occupava fino a metà e il
            // contenuto che scorreva le passava sotto. Non appena la scala
            // scende sotto 1, però: un telefono in verticale con il testo
            // un po' più grande (un Galaxy S25 a 450 dpi, ~780dp utili) ci
            // finiva per pochi dp, e la pausa scorreva (2026-12-19). Finché
            // l'otter può rimpicciolirsi, tutto sta sopra la CTA fissa.
            val footerInline = !otterFitsAbove(maxHeight)

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { translationY = -scrollState.value.toFloat() },
            ) { background(otterCenterY, scale) }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .heightIn(min = maxHeight)
                    .pageWidth()
                    // Solo orizzontale: un padding verticale qui falserebbe il
                    // centro calcolato sopra. Lo spazio in alto lo dà
                    // [headerHeight], quello in basso se lo gestisce [below]
                    // più [footerHeight] (riservato per l'overlay, vedi sopra).
                    .padding(horizontal = horizontalPadding)
                    .padding(bottom = if (footerInline) 0.dp else footerHeight),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth().height(headerHeight),
                    content = header,
                )
                Spacer(modifier = Modifier.height(gapAboveOtter))
                Box(
                    // Il tag esiste per il test che sorveglia l'invariante di
                    // questo file — vedi OtterAnchoredScreenTest. Ha una
                    // storia: la posizione dell'otter è già divergita fra le
                    // due schermate due volte, sempre per una modifica fatta
                    // altrove e in buona fede, e finora se ne accorgeva solo
                    // qualcuno guardando lo schermo.
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(slotHeight)
                        .testTag(OtterSlotTestTag),
                ) {
                    // Il contenuto si dispone nello slot pieno (400dp) e poi
                    // si rimpicciolisce: così chi lo disegna (fumetto in alto,
                    // anello e otter al centro) non deve sapere nulla della
                    // scala. A scala 1 è esattamente come prima.
                    Box(
                        modifier = Modifier.fillMaxSize().scaledOtterSlot(scale),
                        contentAlignment = Alignment.Center,
                        content = otter,
                    )
                }
                below()
                if (footerInline && footerHeight > 0.dp) {
                    Box(modifier = Modifier.fillMaxWidth(), content = footer)
                }
            }

            if (!footerInline && footerHeight > 0.dp) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .pageWidth()
                        .padding(horizontal = horizontalPadding),
                    content = footer,
                )
            }
        }
    }
}

/**
 * Dove cade il centro dell'otter, dato un viewport alto [viewportHeight].
 *
 * **Esiste come funzione, e non come due righe dentro
 * [OtterAnchoredScreen], perché ha due chiamanti**: questo contenitore, che
 * ci allinea lo slot dentro la colonna, e [MainActivity][com.calmotter.app.MainActivity],
 * che ci disegna l'otter persistente sopra la dissolvenza fra Home e
 * blocco. Due formule che devono dare lo stesso numero sono esattamente
 * ciò che ha fatto scivolare l'otter in passato (vedi il commento di
 * [OtterAnchoredScreen]); questa è una formula sola, con due chiamanti.
 *
 * Non dipende dall'intestazione: nel calcolo [headerHeight] si somma e si
 * sottrae, quindi il centro è funzione della sola altezza dello schermo —
 * che è ciò che rende identica la posizione in una schermata che
 * l'intestazione ce l'ha (Home) e in una che non ce l'ha (blocco).
 */
internal fun otterCenterY(viewportHeight: Dp): Dp {
    val scale = otterScale(viewportHeight)
    val slot = OtterSlotHeight * scale
    val top = ((viewportHeight - slot - OtterBelowReserveHeight * scale) / 2)
        .coerceAtLeast(HomeHeaderHeight)
    return top + slot / 2
}

/**
 * Di quanto rimpicciolire slot, otter e stagno in un viewport alto
 * [viewportHeight]: 1 finché sopra c'è posto per l'intestazione della Home
 * e sotto per [OtterFitReserveHeight] (i telefoni in verticale), poi
 * scende con l'altezza fino a [MinOtterScale]. Come [otterCenterY], una
 * formula sola per tutti i chiamanti: MainActivity la usa per l'otter
 * persistente, MainScreen per lo stagno.
 */
internal fun otterScale(viewportHeight: Dp): Float =
    ((viewportHeight - HomeHeaderHeight - OtterFitReserveHeight) / OtterSlotHeight)
        .coerceIn(MinOtterScale, 1f)

/**
 * Quanto serve davvero sotto lo slot perché niente scorra: il `below` più
 * alto (la pausa: stato, tempo, frase su due righe, app consentite, suono)
 * più la CTA fissa. Solo per [otterScale]: il centro resta bilanciato da
 * [OtterBelowReserveHeight], tarato a occhio. Con 295 anche qui, un Galaxy
 * S25 a 450 dpi (~775dp utili) teneva l'otter quasi intero e la pausa
 * scorreva di ~20dp, "Telefono" sotto "Sblocca" (2026-12-19).
 */
private val OtterFitReserveHeight = 340.dp

/**
 * Intestazione, slot rimpicciolito e [OtterFitReserveHeight] stanno nel
 * viewport: la CTA resta fissa in fondo e niente scorre. Falso solo quando
 * l'otter è già a [MinOtterScale] e non basta (orizzontale, finestra
 * divisa): allora la CTA entra nella colonna, che scorre.
 */
internal fun otterFitsAbove(viewportHeight: Dp): Boolean =
    viewportHeight - HomeHeaderHeight - OtterFitReserveHeight >= OtterSlotHeight * MinOtterScale

/** Sotto metà l'otter smette di essere riconoscibile; il resto scorre. */
private const val MinOtterScale = 0.5f

/**
 * Misura il contenuto dello slot come se fosse alto [OtterSlotHeight] (e
 * largo in proporzione), poi lo riduce di [scale] attorno al centro.
 */
private fun Modifier.scaledOtterSlot(scale: Float): Modifier =
    if (scale >= 1f) this else layout { measurable, constraints ->
        val width = (constraints.maxWidth / scale).roundToInt()
        val height = OtterSlotHeight.roundToPx()
        val placeable = measurable.measure(Constraints.fixed(width, height))
        layout(constraints.maxWidth, constraints.maxHeight) {
            placeable.placeWithLayer(
                (constraints.maxWidth - width) / 2,
                (constraints.maxHeight - height) / 2,
            ) {
                scaleX = scale
                scaleY = scale
            }
        }
    }

/**
 * Stima fissa e condivisa di quanto pesa, visivamente, il contenuto sotto
 * l'otter — vedi il commento di classe di [OtterAnchoredScreen], sezione
 * "Dove finisce l'otter". Le due schermate vorrebbero valori diversi (Home,
 * che ha un'intestazione a mangiarsi parte del vuoto sopra, tornerebbe
 * bilanciata già a ~35dp; il blocco, senza intestazione, vorrebbe qualcosa
 * fra ~70dp e ~110dp a seconda che la frase pescata vada su una riga o due)
 * — misurato sul dispositivo scattando screenshot e confrontando quanto
 * spazio vuoto resta sopra l'otter contro quanto ne resta sotto l'ultimo
 * elemento del `below` di ciascuna schermata. Questo valore è una via di
 * mezzo pesata verso Home (schermata vista per prima, ad ogni apertura
 * dell'app) piuttosto che il punto di minimo sbilanciamento assoluto:
 * quest'ultimo (~65dp) lascia Home leggermente spinta in alto, un errore
 * nella direzione opposta a quella segnalata — meglio restare un po' corti
 * sul blocco (che comunque migliora, e non di poco, rispetto a 0) che
 * introdurre un nuovo "troppo in alto" proprio dove l'errore originale era
 * stato notato.
 */
private val OtterBelowReserveHeight = 295.dp
