package com.calmotter.app.ui.screens

import com.calmotter.app.durationWords
import com.calmotter.app.ui.theme.muted
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import com.calmotter.app.OtterHint
import com.calmotter.app.ScheduleManager
import com.calmotter.app.ui.mascot.OtterTapMark
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.ScrollState
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calmotter.app.AllowedAppsManager
import com.calmotter.app.BuildConfig
import com.calmotter.app.ClosingMomentActivity
import com.calmotter.app.R
import com.calmotter.app.SESSION_DURATION_OPTIONS
import com.calmotter.app.SessionHistoryManager
import com.calmotter.app.SessionManager
import com.calmotter.app.SessionStreak
import com.calmotter.app.durationPillLabel
import com.calmotter.app.ScheduleAlarms
import com.calmotter.app.WavePlan
import com.calmotter.app.wavePlanWords
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import com.calmotter.app.ui.mascot.TogetherMark

// Indice 1 = 30 min, indice 2 = 60 min, ... fino a 4 ore, a passi di 30 minuti
// (stessa tabella usata da MainActivity prima della migrazione a Compose;
// ora mostrata come riga di chip invece che come NumberPicker a rotellina,
// vedi DurationChipRow).
/**
 * Altezza della striscia che contiene l'intestazione della Home: padding
 * superiore (24dp) + intestazione (48dp, che è l'altezza dell'IconButton
 * delle impostazioni, non quella del testo) + padding sotto (24dp).
 *
 * È **fissa** di proposito. Passata a [OtterAnchoredScreen] come
 * `headerHeight`, viene sottratta dallo spazio sopra l'otter, così
 * l'intestazione — che [BlockScreen] non ha — non sposta di un pixel ciò che
 * viene dopo. Se potesse crescere (carattere di sistema ingrandito)
 * spingerebbe giù l'otter nella sola Home, cioè il bug che quel contenitore
 * esiste per rendere impossibile.
 *
 * Prima questo stesso valore era l'offset *dall'alto* a cui entrambe le
 * schermate mettevano l'otter, con [BlockScreen] che riservava lo stesso
 * spazio tramite uno `Spacer` messo lì a mano. Ora la posizione la decide il
 * contenitore condiviso e le due schermate non hanno più modo di divergere:
 * vedi [OtterAnchoredScreen].
 */
internal val HomeHeaderHeight = 96.dp

/**
 * Altezza fissa dello slot che contiene otter e anello, identica nelle due
 * schermate perché [OtterAnchoredScreen] lo disegna per entrambe.
 *
 * Fissa e non `weight(1f)`: la Home centrava l'otter nello spazio che
 * avanzava, e quello spazio si restringeva al crescere del contenuto sotto.
 * Misurato su un 1080×2220, centro dell'otter in Home: y=812 a cronologia
 * vuota, y=760 con qualche sessione — 52px di differenza fra due stati della
 * *stessa* schermata, mentre [BlockScreen] lo disegnava in un punto suo.
 * Nessuna posizione statica poteva coincidere con entrambe, e all'avvio della
 * pausa l'elemento condiviso animava la differenza: l'otter scivolava. Non
 * era colpa della transizione, ma del fatto che le due schermate lo mettevano
 * in punti diversi.
 *
 * Con uno slot di altezza fissa, centrato nel viewport dal contenitore
 * condiviso, non c'è più nulla da interpolare. Effetto collaterale voluto:
 * anche la Home da sola smette di riassestarsi quando registri la prima
 * sessione.
 *
 * Da 272dp a 330dp con l'arrivo dello stagno a tre dischi: il disco esterno
 * ha un raggio di 153dp e senza margine toccherebbe il testo sotto, quindi in 272dp non ci stava e finiva sotto il testo
 * "Tocca l'otter per iniziare" e sulle pillole. Resta comunque un valore
 * fisso e condiviso: è l'altezza *riservata*, non una misura del contenuto.
 */
internal val OtterSlotHeight = 400.dp

/**
 * Schermata home ("Living Pond" — vedi specs/home-and-settings): lo stagno
 * con l'otter è l'unico pulsante di avvio (si tocca l'otter stesso), un
 * anello colorato attorno a lei mostra l'avanzamento mentre una sessione è
 * attiva. La Cronologia si apre dall'icona in alto; sotto le durate
 * [SessionsSummaryLink] compare solo per dire che una pausa è finita a
 * telefono chiuso. Tema, cambio password, gestione app consentite, frasi
 * riflessive e lo stato di accessibilità/DND/Home sono su SettingsScreen
 * (icona ingranaggio): sono azioni/controlli occasionali, non quelli
 * compiuti ogni volta che si apre l'app (vedi
 * specs/home-and-settings/requirements.md).
 *
 * L'otter è sempre toccabile quando non c'è una sessione attiva: se
 * accessibilità e Non disturbare sono già concessi avvia la pausa, altrimenti
 * apre [PermissionExplainerDialog] — il controllo dei permessi avviene solo
 * nel momento in cui servono davvero, non come un banner permanente.
 *
 * Diversi valori (stato accessibilità/DND, sessione attiva, streak)
 * dipendono da stato esterno che Compose non osserva automaticamente:
 * vanno ricalcolati manualmente a ogni onResume() dell'Activity tramite
 * [resumeSignal] (vedi MainActivity).
 *
 * TODO.md "7": questo file conteneva anche "lo stagno" (otter+anello+
 * increspature, ora in HomePond.kt) e il riepilogo settimanale (ora in
 * HomeSummary.kt) — 1171 righe, la più grande del progetto, senza un
 * difetto specifico legato alla dimensione ma segnalata comunque. Stesso
 * package, nessun comportamento cambiato: solo dove il codice vive.
 */
@Composable
fun MainScreen(
    resumeSignal: Int,
    sessionManager: SessionManager,
    sessionHistoryManager: SessionHistoryManager,
    isAccessibilityServiceEnabled: () -> Boolean,
    isDndAccessGranted: () -> Boolean,
    onGrantAccessibility: () -> Unit,
    onGrantDnd: () -> Unit,
    onHistory: () -> Unit,
    // "Pausa finita alle…": la Cronologia aperta sulle Sessioni, dove c'è
    // quella pausa. Di default come [onHistory].
    onHistorySessions: () -> Unit = onHistory,
    onSettings: () -> Unit,
    // Dal fumetto del giorno che ricorda le pause programmate (OtterHint).
    onScheduledPauses: () -> Unit = {},
    // Riceve la durata scelta qui in Home (vedi selectedDurationMinutes sotto),
    // in minuti: il flow di creazione la usa come valore iniziale del proprio
    // selettore, invece di ripartire sempre da un default indipendente — vedi
    // GroupPauseBluetoothLobbyHostScreen.
    onGroupPause: (durationMinutes: Int) -> Unit = {},
    // "Avvicina i telefoni" (specs/nfc-quick-together/); null = il telefono
    // non ha l'NFC, e il bottone non compare.
    onQuickTogether: ((durationMinutes: Int) -> Unit)? = null,
    // **false quando l'otter lo disegna il chiamante**, sopra la dissolvenza
    // fra questa schermata e quella di blocco (vedi [PersistentOtter]): qui
    // lo slot resta riservato ma vuoto, così il contenuto attorno si dispone
    // come sempre. true solo per usi isolati di questa schermata.
    drawOtter: Boolean = true,
    // Vedi [rememberOtterFloatOffset]: passato dall'esterno quando la stessa
    // oscillazione deve proseguire anche in [BlockScreen], null quando questa
    // schermata è sola e può gestirsela da sé.
    otterFloatOffset: State<Float>? = null,
    // Lo scorrimento della pagina, issato in MainActivity perché l'otter
    // persistente lo deve seguire quando la finestra è bassa e la Home
    // scorre (vedi [OtterAnchoredScreen]).
    otterScrollState: ScrollState = rememberScrollState(),
    // Issati in [MainActivity][com.calmotter.app.MainActivity] perché servono
    // anche all'otter persistente, che vive fuori di qui: la durata scelta è
    // ciò che il tocco avvia, il dialogo dei permessi è ciò che il tocco
    // mostra quando non può avviare nulla.
    selectedDurationMinutes: Int,
    onSelectDuration: (minutes: Int) -> Unit,
    // "Onde" (specs/waves/): la prima pillola, al posto di una durata.
    wavePlan: WavePlan = WavePlan(),
    wavesSelected: Boolean = false,
    onSelectWaves: () -> Unit = {},
    onWavePlanChange: (WavePlan) -> Unit = {},
    onAllowExactAlarms: () -> Unit = {},
    // Cosa fa il tocco sull'otter. Sta qui come parametro e non come corpo
    // perché l'otter ora vive fuori da questa schermata: quando è usata da
    // sola (`drawOtter = true`) il marchio dentro lo slot chiama comunque
    // questo.
    onOtterTap: () -> Unit = {},
    showPermissionDialog: Boolean,
    onDismissPermissionDialog: () -> Unit,
) {
    var accessibilityOk by remember { mutableStateOf(false) }
    var dndOk by remember { mutableStateOf(false) }
    var sessionActive by remember { mutableStateOf(false) }
    var remainingMillis by remember { mutableLongStateOf(0L) }
    var totalMillis by remember { mutableLongStateOf(0L) }
    var streakDays by remember { mutableIntStateOf(0) }
    var weekSummary by remember { mutableStateOf(WeekSummary(0, 0)) }
    // Non azzerato a ogni refresh (a differenza degli altri campi qui
    // sopra): consumePendingBackgroundSummary() è distruttivo, la seconda
    // chiamata torna sempre null — se lo riassegnassimo sempre, un secondo
    // resumeSignal nella stessa apertura (es. tornando dalle Impostazioni)
    // farebbe sparire il riepilogo appena mostrato. `?: pendingSummary`
    // mantiene l'ultimo valore letto finché non riparte una nuova pausa.
    var pendingSummary by remember { mutableStateOf<SessionManager.PendingBackgroundSummary?>(null) }
    // Profili di app consentite (specs/allowed-app-profiles/): riletti a ogni
    // ritorno in Home, perché si modificano in un'altra schermata.
    val context = LocalContext.current
    val allowedAppsManager = remember { AllowedAppsManager.getInstance(context) }
    var profiles by remember { mutableStateOf(allowedAppsManager.profiles()) }
    var selectedProfileId by remember { mutableIntStateOf(allowedAppsManager.selectedProfileId()) }
    // Il fumetto sopra l'otter (vedi OtterHint): scelto una volta per
    // apertura della Home, non a ogni ritorno — quello del giorno si conta
    // come mostrato appena scelto.
    var otterHint by remember { mutableStateOf<OtterHint.Hint?>(null) }
    var otterHintPicked by remember { mutableStateOf(false) }
    var choosingWaves by rememberSaveable { mutableStateOf(false) }

    fun refreshDerivedState() {
        accessibilityOk = isAccessibilityServiceEnabled()
        dndOk = isDndAccessGranted()
        sessionActive = sessionManager.isSessionActive()
        remainingMillis = sessionManager.remainingMillis()
        totalMillis = sessionManager.totalMillis()
        val history = sessionHistoryManager.getAll()
        streakDays = SessionStreak.currentStreakDays(history)
        weekSummary = weekSummaryOf(history)
        if (sessionActive) {
            otterHint = null
        } else if (!otterHintPicked) {
            otterHintPicked = true
            otterHint = OtterHint.pick(
                context,
                history,
                hasSchedules = ScheduleManager.getInstance(context).all().isNotEmpty(),
            )
        }
        pendingSummary = sessionManager.consumePendingBackgroundSummary() ?: pendingSummary
        profiles = allowedAppsManager.profiles()
        selectedProfileId = allowedAppsManager.selectedProfileId()
    }

    // Rieseguito a ogni onResume() dell'Activity (resumeSignal incrementato
    // lì): equivalente del vecchio refreshUi()/bindMainScreen() chiamato da
    // onResume(), dato che setContent {} viene invocato una sola volta.
    LaunchedEffect(resumeSignal) {
        refreshDerivedState()
    }

    OtterAnchoredScreen(
        horizontalPadding = PageMargin,
        headerHeight = HomeHeaderHeight,
        scrollState = otterScrollState,
        // Stessa riserva di BlockScreen: il bottone in fondo cade nello
        // stesso punto di "Sblocca", e alla partenza della pausa l'uno
        // sfuma nell'altro senza spostarsi. Solo fuori pausa: durante una
        // pausa la Home non ha azioni da offrire lì.
        footerHeight = if (sessionActive) 0.dp else 84.dp,
        footer = {
            // Un solo bottone per stare insieme, ancorato al fondo come le
            // altre CTA dell'app: sotto il riepilogo cambiava posto con la
            // lunghezza del contenuto. Con due affiancati ("Con un tocco" e
            // "Tempo insieme") il fondo della Home era troppo affollato. Con
            // l'NFC apre il tocco fra i telefoni, il modo più rapido; QR,
            // codice e Bluetooth si raggiungono da lì
            // (QuickTogetherReaderScreen). Senza NFC apre direttamente la
            // scelta di Tempo insieme. Tinto e non pieno: non compete
            // con il tocco sull'otter, che resta l'azione primaria. Stesso
            // controllo dei permessi.
            val quickTogether = onQuickTogether
            CalmSecondaryButton(
                // "Tempo insieme" con o senza NFC: dice cosa si ottiene, non il
                // gesto ("Con un tocco" da solo non voleva dire niente,
                // segnalato). Cambiano solo l'icona e la pagina d'arrivo.
                text = stringResource(R.string.group_pause_entry_button),
                onClick = {
                    when {
                        !BuildConfig.DEBUG && !(accessibilityOk && dndOk) -> onOtterTap()
                        quickTogether != null -> quickTogether(selectedDurationMinutes)
                        else -> onGroupPause(selectedDurationMinutes)
                    }
                },
                // Non sotto i 20dp: le due impronte hanno otto polpastrelli
                // fra loro, e più piccole si impastano in una macchia sola.
                leadingIcon = {
                    if (quickTogether != null) OtterTapMark(markSize = 20.dp, backAlpha = 0.75f) else TogetherMark(markSize = 20.dp)
                },
                contentPadding = CtaPadding,
                // Stessa larghezza di "Sblocca": entrambe le schermate hanno
                // [PageMargin].
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 24.dp)
                    .heightIn(min = 48.dp),
            )
        },
        background = { otterCenterY, otterScale ->
            // Solo qui, non nella schermata di blocco (che non passa questo
            // slot): le increspature sono l'attesa di avviare una pausa, non
            // qualcosa da mostrare mentre è in corso — vedi anche
            // [AmbientRipples].
            if (!sessionActive) {
                PondStill(centerY = otterCenterY, scale = otterScale, modifier = Modifier.fillMaxSize())
                AmbientRipples(
                    centerY = otterCenterY,
                    restartKey = resumeSignal,
                    scale = otterScale,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        },
        header = {
            // Altezza fissa (vedi [HomeHeaderHeight]): questa intestazione non
            // deve poter spingere giù l'otter, che nella schermata di blocco
            // non ce l'ha. Centrata nella striscia, che è quanto basta a
            // ritrovare i 24dp sopra e sotto di prima.
            Row(
                modifier = Modifier.fillMaxWidth().align(Alignment.Center),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Solo il nome, senza il marchio accanto: ripeteva l'otter
                // grande al centro, due lontre nella stessa schermata.
                // 22sp SemiBold e non 24 Bold: così competeva con l'otter;
                // resta `primary`, il colore della tavolozza.
                Text(
                    text = stringResource(R.string.app_name),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                // La Cronologia in alto, accanto alle impostazioni: sotto le
                // durate la sua riga ("Nessuna pausa questa settimana ›")
                // affollava la Home (segnalato). Lì resta solo quando c'è da
                // dire che una pausa è finita a telefono chiuso.
                // In un cerchio bordato (vedi [HeaderIconButton]): icone nude
                // non si leggevano come bottoni, piene pesavano troppo.
                HeaderIconButton(
                    icon = HistoryIcon,
                    label = stringResource(R.string.history_title),
                    onClick = onHistory,
                )
                Spacer(modifier = Modifier.width(8.dp))
                HeaderIconButton(
                    icon = Icons.Default.Settings,
                    label = stringResource(R.string.settings_title),
                    onClick = onSettings,
                )
            }
        },
        otter = {
            // Quando l'otter lo disegna il chiamante sopra la dissolvenza
            // (vedi [PersistentOtter]), qui resta soltanto l'anello di
            // avanzamento: fa parte di *questa* schermata, compare con lei e
            // sfuma con lei. Il marchio no — quello è uno solo e non si
            // scambia.
            val hint = otterHint
            OtterHintBubble(
                text = hint?.text,
                onTap = {
                    if (hint?.daily == false) OtterHint.markDone(context)
                    otterHint = null
                    if (hint?.opensSchedules == true) onScheduledPauses()
                },
                onHidden = { otterHint = null },
                autoHideMillis = if (hint?.daily == true) DailyHintMillis else null,
                floatOffset = otterFloatOffset,
                modifier = Modifier.align(Alignment.TopCenter),
            )
            PondOtter(
                restartKey = resumeSignal,
                sessionActive = sessionActive,
                remainingMillis = remainingMillis,
                totalMillis = totalMillis,
                drawMark = drawOtter,
                onStart = onOtterTap,
                otterFloatOffset = otterFloatOffset,
            )
        },
    ) {
        Spacer(modifier = Modifier.height(16.dp))

        if (sessionActive) {
            val remainingMin = (remainingMillis / 60_000L).toInt() + 1
            Text(
                text = stringResource(R.string.home_active_label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.muted(0.6f),
            )
            Text(
                text = stringResource(R.string.home_time_remaining, durationWords(LocalContext.current, remainingMin)),
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = 2.dp),
            )
        } else {
            // `bodyMedium` invece di `labelSmall`: è l'unica istruzione della
            // schermata, e a 11sp al 45% si leggeva come una didascalia di
            // servizio. Resta comunque più tenue del resto — non compete con
            // l'otter, la indica.
            Text(
                // Il nome della mascotte in grassetto: è un nome proprio, non
                // "l'otter" generico — stesso parser <b> dell'onboarding.
                // Con la durata scelta: lega la pill al gesto e dice cosa
                // succede toccando (critica di design, 2026-12-20).
                text = boldAnnotatedString(
                    stringResource(
                        R.string.home_start_hint_for,
                        if (wavesSelected) wavePlanWords(context, wavePlan) else durationWords(context, selectedDurationMinutes),
                    )
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.muted(0.55f),
                // La stessa frase è già il nome dell'otter per TalkBack (vedi
                // HomePond.kt): letta anche qui arrivava due volte di fila.
                modifier = Modifier.clearAndSetSemantics {},
            )
            Spacer(modifier = Modifier.height(10.dp))
            DurationChipRow(
                selectedMinutes = selectedDurationMinutes.takeUnless { wavesSelected },
                onSelect = onSelectDuration,
                onSelectWaves = onSelectWaves,
            )
            if (wavesSelected) {
                TextButton(onClick = { choosingWaves = true }) {
                    val line = pluralStringResource(R.plurals.waves_home_line, wavePlan.breakMinutes, wavePlan.breakMinutes)
                    Text(
                        text = "$line ›",
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.clearAndSetSemantics { contentDescription = line },
                    )
                }
            }
            // Solo con più di un profilo: con il solo Standard la Home resta
            // com'era. Scegliere non chiede la password, perché ogni profilo
            // è già stato approvato da chi la tiene.
            if (profiles.size > 1) {
                AllowedProfileLine(
                    // Un filo più su (segnalato): l'area di tocco del
                    // TextButton lo staccava dalle pillole più del resto.
                    modifier = Modifier.offset(y = (-6).dp),
                    profiles = profiles,
                    selectedProfileId = selectedProfileId,
                    onSelect = {
                        allowedAppsManager.selectProfile(it)
                        selectedProfileId = it
                    },
                )
            }

            // Solo per "Pausa finita alle…": streak e settimana stanno in
            // Cronologia, raggiungibile dall'icona in alto.
            pendingSummary?.let { pending ->
                SessionsSummaryLink(
                    streakDays = streakDays,
                    weekSummary = weekSummary,
                    pendingBackgroundSummary = pending,
                    // "Pausa finita alle…" apre il momento di chiusura se quella
                    // pausa non ha ancora una risposta (specs/closing-moment/);
                    // altrimenti, come sempre, la Cronologia.
                    onHistory = {
                        if (!ClosingMomentActivity.startIfPending(context)) onHistorySessions()
                    },
                )
            }
        }
    }
    if (choosingWaves) {
        WavePlanSheet(
            plan = wavePlan,
            onPlanChange = onWavePlanChange,
            // Riletto al ritorno dalle impostazioni di sistema.
            exactAlarmsAllowed = remember(resumeSignal) { ScheduleAlarms.canBeExact(context) },
            onAllowExactAlarms = onAllowExactAlarms,
            onDismiss = { choosingWaves = false },
        )
    }
    // Il dialogo dei permessi mancanti, aperto dal tocco sull'otter, da "Con
    // un tocco", da "Tempo insieme" o dal widget. Era sparito per errore il
    // 2026-10-02 (spostando la scelta del profilo in AllowedProfileLine) e
    // da allora, senza permessi, quei tocchi non facevano nulla — segnalato
    // su un'installazione pulita. Ora lo protegge MainScreenPermissionDialogTest.
    // Prima delle impostazioni di sistema, l'informativa sull'accessibilità.
    val grantAccessibility = rememberAccessibilityDisclosure(onGrantAccessibility)
    if (showPermissionDialog) {
        PermissionExplainerDialog(
            accessibilityOk = accessibilityOk,
            dndOk = dndOk,
            onGrantAccessibility = {
                onDismissPermissionDialog()
                grantAccessibility()
            },
            onGrantDnd = {
                onDismissPermissionDialog()
                onGrantDnd()
            },
            onDismiss = onDismissPermissionDialog,
        )
    }
}

/**
 * L'icona della Cronologia: l'orologio con la freccia all'indietro di
 * Material ("history"), il simbolo che Android usa per la cronologia. Il
 * calendario (DateRange) di prima diceva "date", non "pause passate", ed era
 * bruttino (segnalato). Non c'è in material-icons-core e l'extended è
 * enorme: il solo percorso, come [EyeGlyph] per l'occhio della password.
 */
private val HistoryIcon: ImageVector by lazy {
    ImageVector.Builder(name = "History", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .addPath(
            pathData = addPathNodes(
                "M13 3c-4.97 0-9 4.03-9 9H1l3.89 3.89.07.14L9 12H6c0-3.87 3.13-7 7-7s7 3.13 7 7-3.13 7-7 7" +
                    "c-1.93 0-3.68-.79-4.94-2.06l-1.42 1.42C8.27 19.99 10.51 21 13 21c4.97 0 9-4.03 9-9s-4.03-9-9-9z" +
                    "m-1 5v5l4.28 2.54.72-1.21-3.5-2.08V8H12z"
            ),
            fill = SolidColor(Color.Black),
        )
        .build()
}

/**
 * Un'icona dell'intestazione della Home, in un cerchio solo bordato: si legge
 * come bottone senza pesare quanto le durate e "Tempo insieme", che sono
 * pieni. Il bordo è `tertiary`, lo stesso colore delle onde dello stagno
 * (vedi [AmbientRipples]): con `primary` al 30% era un verde diverso e più
 * forte, e stonava con le onde (segnalato). Non `outline`, che non è tra i
 * ruoli personalizzati per tavolozza (vedi specs/multi-theme-system/design.md).
 */
@Composable
private fun HeaderIconButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    OutlinedIconButton(
        onClick = onClick,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary),
        colors = IconButtonDefaults.outlinedIconButtonColors(
            contentColor = MaterialTheme.colorScheme.primary,
        ),
    ) {
        Icon(imageVector = icon, contentDescription = label, modifier = Modifier.size(20.dp))
    }
}

/**
 * Spiega perché servono i permessi ancora mancanti e offre un'azione per
 * concederli — mostrato solo al tap sull'otter quando qualcosa manca
 * ancora, non come banner permanente su Home (vedi
 * specs/home-and-settings/requirements.md). Elenca solo le righe
 * effettivamente mancanti: se uno dei due è già stato concesso da quando il
 * dialog era stato chiuso l'ultima volta, non ricompare qui.
 */
@Composable
private fun PermissionExplainerDialog(
    accessibilityOk: Boolean,
    dndOk: Boolean,
    onGrantAccessibility: () -> Unit,
    onGrantDnd: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.close))
            }
        },
        title = { Text(stringResource(R.string.home_permission_dialog_title)) },
        text = {
            Column {
                if (!accessibilityOk) {
                    PermissionReasonRow(
                        reason = stringResource(R.string.permission_reason_accessibility),
                        actionLabel = stringResource(R.string.permission_action_grant),
                        onGrant = onGrantAccessibility,
                    )
                }
                if (!dndOk) {
                    PermissionReasonRow(
                        reason = stringResource(R.string.permission_reason_dnd),
                        actionLabel = stringResource(R.string.permission_action_grant),
                        onGrant = onGrantDnd,
                    )
                }
            }
        },
    )
}

@Composable
private fun PermissionReasonRow(reason: String, actionLabel: String, onGrant: () -> Unit) {
    Column(modifier = Modifier.padding(bottom = 12.dp)) {
        Text(
            text = reason,
            color = MaterialTheme.colorScheme.onSurface,
        )
        TextButton(onClick = onGrant, contentPadding = PaddingValues(vertical = 4.dp)) {
            Text(actionLabel)
        }
    }
}

/**
 * Riga di chip per scegliere la durata della pausa, scorrevole in
 * orizzontale ([SESSION_DURATION_OPTIONS], troppe per stare tutte a schermo su telefoni
 * stretti). Sfondo disegnato a mano con "primary" a bassa opacità invece del
 * FilterChip di M3: i colori di stato di FilterChip derivano da ruoli non
 * personalizzati per palette (secondaryContainer ecc., vedi la nota su
 * surfaceVariant in CLAUDE.md) e renderebbero comunque colori fissi non
 * coerenti col tema. Il testo resta "onSurface" (leggibilità), solo lo
 * sfondo segue la palette scelta.
 */
@Composable
private fun DurationChipRow(
    // null = è scelto "Onde".
    selectedMinutes: Int?,
    onSelect: (Int) -> Unit,
    onSelectWaves: () -> Unit,
) {
    val scrollState = rememberScrollState()
    // La durata scelta va in vista da sola: la riga riparte sempre
    // dall'inizio quando la Home ricompare, e una durata ricordata in fondo
    // (2 h 30, 3 h…) restava fuori schermo, come se nessuna fosse scelta —
    // segnalato. Stessa correzione già fatta per la riga della lobby
    // (ScrollableMinutePillRow). Anche a ogni cambio: una pillola toccata a
    // metà sul bordo entra intera.
    val bringSelectedIntoView = remember { BringIntoViewRequester() }
    // Con un margine largo quanto la sfumatura: portata solo fino al bordo,
    // la pillola scelta ci finiva sotto ("1 h", da quando c'è "Onde").
    val edge = with(LocalDensity.current) { DurationFadeWidth.toPx() }
    var selectedSize by remember { mutableStateOf(IntSize.Zero) }
    LaunchedEffect(selectedMinutes, selectedSize) {
        if (selectedSize == IntSize.Zero) return@LaunchedEffect
        bringSelectedIntoView.bringIntoView(
            Rect(-edge, 0f, selectedSize.width + edge, selectedSize.height.toFloat()),
        )
    }
    val selectedModifier = Modifier.bringIntoViewRequester(bringSelectedIntoView).onSizeChanged { selectedSize = it }
    Row(
        // La sfumatura PRIMA dello scorrimento: dopo, si applicava al
        // contenuto intero (largo quanto tutte le pillole) invece che alla
        // parte visibile, e sfumava l'ultima pillola anche a fine corsa.
        modifier = Modifier
            // Più dei 24dp di default: con 24 l'ultima pillola visibile
            // restava mozzata quasi di netto ("2" tagliato) e sembrava un
            // errore più che un invito a scorrere. 48 era troppo da quando
            // c'è "Onde": per tenere "1 h" fuori dalla sfumatura la riga
            // avrebbe nascosto proprio "Onde".
            .scrollFadeEdges(scrollState, width = DurationFadeWidth)
            .horizontalScroll(scrollState)
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Per prima: in fondo alla riga, dopo le 4 ore, non la troverebbe nessuno.
        CalmPill(
            label = stringResource(R.string.waves_name),
            selected = selectedMinutes == null,
            // L'icona solo da scelta: a riposo la pillola resta corta e la riga ci sta.
            leadingIcon = R.drawable.ic_waves.takeIf { selectedMinutes == null },
            onClick = onSelectWaves,
            modifier = if (selectedMinutes == null) selectedModifier else Modifier,
        )
        SESSION_DURATION_OPTIONS.forEach { minutes ->
            // La durata scelta è l'unico elemento pieno della schermata
            // (redesign): non compete con l'otter, che è l'azione — questa è
            // una scelta già fatta.
            val selected = minutes == selectedMinutes
            CalmPill(
                label = durationPillLabel(minutes),
                selected = selected,
                onClick = { onSelect(minutes) },
                modifier = if (selected) selectedModifier else Modifier,
            )
        }
    }
}

/**
 * [horizontalFadeEdge] guidata da uno [ScrollState], sui due bordi. Da
 * mettere PRIMA di `horizontalScroll`, così sfuma la parte visibile e non il
 * contenuto intero. Un bordo sfuma solo se da quel lato resta più di qualche
 * dp da scorrere: con `canScrollForward` bastava il margine dopo l'ultima
 * pillola per sfumarla anche a fine corsa.
 */
@Composable
internal fun Modifier.scrollFadeEdges(scrollState: ScrollState, width: Dp = 24.dp): Modifier {
    val threshold = with(LocalDensity.current) { 12.dp.toPx() }
    // In derivedStateOf: la posizione di scorrimento cambia a ogni frame, e
    // letta qui direttamente faceva ricomporre la riga a ogni frame; così
    // ricompone solo quando un bordo comincia o smette di sfumare.
    val fadeEnd by remember(scrollState, threshold) {
        derivedStateOf { scrollState.maxValue - scrollState.value > threshold }
    }
    val fadeStart by remember(scrollState, threshold) {
        derivedStateOf { scrollState.value > threshold }
    }
    return horizontalFadeEdge(
        width = width,
        visible = fadeEnd,
        fadeStart = fadeStart,
    )
}

/**
 * Dissolve il bordo destro del contenuto in trasparenza invece che tagliarlo
 * di netto — segnalato: l'ultima pillola della fila ("2h30") finiva
 * tagliata a filo bordo senza alcun indizio che la riga scorresse, quindi
 * si leggeva come "le opzioni finiscono qui" invece che "scorri per
 * vederne altre".
 *
 * Sfuma l'*alfa* del contenuto già disegnato (`BlendMode.DstIn`), non lo
 * ricopre con una toppa a tinta unita: funziona sopra qualunque sfondo, sia
 * lui statico (colore pieno) sia un gradiente come [calmBackground] più in
 * alto in questa stessa schermata, senza dover indovinare un colore di
 * sfondo da abbinare. `graphicsLayer { compositingStrategy =
 * CompositingStrategy.Offscreen }` forza la composizione off-screen
 * richiesta da `DstIn` per applicarsi solo al contenuto di questo
 * Composable — senza, `DstIn` agisce sull'intera superficie già
 * disegnata sotto, e il risultato era una barra nera piena al posto
 * della dissolvenza (verificato sull'emulatore, corretto prima di
 * committare). Il vecchio trucco `alpha = 0.999f` per ottenere lo stesso
 * effetto non basta più su questa versione di Compose.
 *
 * `visible` (guidato da `ScrollState.canScrollForward` nel chiamante):
 * niente sfumatura quando non c'è altro da scorrere, altrimenti l'ultima
 * pillola resterebbe permanentemente più tenue delle altre anche a fine
 * corsa — che si legge come un difetto grafico, non come un indizio.
 */
internal fun Modifier.horizontalFadeEdge(
    visible: Boolean,
    width: Dp = 24.dp,
    // La stessa sfumatura sul bordo sinistro, quando c'è altro da scorrere
    // anche da quel lato (`canScrollBackward`): senza, con una durata in
    // fondo alla riga scelta, a sinistra restava mezza pillola tagliata di
    // netto mentre a destra sfumava (review UI).
    fadeStart: Boolean = false,
): Modifier = if (!visible && !fadeStart) {
    this
} else {
    this
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            // L'ordine dei colori conta più del solito: fuori da
            // [startX, endX] il gradiente si blocca (ClampMode di
            // default) sul colore più vicino, quindi Black va PRIMA
            // (alfa 1 = "lascia intatto" per tutta la riga a sinistra
            // della zona di sfumatura) e Transparent DOPO (alfa 0 solo
            // al bordo destro). Invertiti per errore nella prima stesura:
            // l'intera riga spariva (alfa 0 su tutta l'area a sinistra
            // di startX, non solo l'ultimo tratto) — trovato
            // sull'emulatore, corretto prima di committare.
            if (visible) {
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(Color.Black, Color.Transparent),
                        startX = size.width - width.toPx(),
                        endX = size.width,
                    ),
                    blendMode = BlendMode.DstIn,
                )
            }
            // A specchio: trasparente al bordo, pieno dopo `width`.
            if (fadeStart) {
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(Color.Transparent, Color.Black),
                        startX = 0f,
                        endX = width.toPx(),
                    ),
                    blendMode = BlendMode.DstIn,
                )
            }
        }
}

/** La sfumatura ai bordi della riga delle durate. */
private val DurationFadeWidth = 32.dp

/** Quanto resta il fumetto del giorno prima di sparire da solo. */
private const val DailyHintMillis = 8_000L
