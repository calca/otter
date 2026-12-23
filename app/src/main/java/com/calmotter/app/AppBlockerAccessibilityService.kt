package com.calmotter.app

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.telecom.TelecomManager
import android.util.Log
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.InputMethodManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.calmotter.app.ui.mascot.OtterZenMark
import com.calmotter.app.ui.screens.OtterAnchoredScreen
import com.calmotter.app.ui.screens.BreathingRing
import com.calmotter.app.ui.screens.OtterMarkSize
import com.calmotter.app.ui.screens.ProgressRing
import com.calmotter.app.ui.theme.CalmOtterTheme

/**
 * Servizio di accessibilità che osserva quale app va in primo piano.
 *
 * Se è attiva una sessione di pausa e l'app aperta non è il dialer di
 * default (o questa stessa app, o la systemUI), riporta immediatamente
 * l'utente sulla schermata di blocco.
 *
 * LIMITE NOTO (da comunicare chiaramente all'utente): questo è un blocco
 * "soft". L'utente può sempre disattivare il servizio da Impostazioni >
 * Accessibilità, o avviare il telefono in Safe Mode, bypassando il blocco.
 * Un blocco realmente a prova di utente richiederebbe il provisioning
 * dell'app come Device Owner, fuori dallo scope di questo MVP.
 */
class AppBlockerAccessibilityService : AccessibilityService() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var bridgeOverlay: View? = null
    private var bridgeOwner: OverlayLifecycleOwner? = null
    private val dismissBridgeOverlayRunnable = Runnable { dismissBridgeOverlay() }
    /** Pausa dopo un uso lungo (specs/usage-pause/): vive finché vive il servizio. */
    private var usageWatcher: UsageWatcher? = null

    /** Bolla sopra le altre app (specs/floating-bubble/). */
    private var bubble: FloatingBubbleWindow? = null
    private val bubbleTick = Runnable { refreshBubble() }
    /** Quando parte la prossima pausa annunciata dall'avviso; 0 = nessuna. Solo in memoria. */
    private var upcomingStartsAt = 0L

    /** Un respiro prima, margine a minuti: il tempo nell'app scelta in primo piano. */
    private val breathClock = BreathUsageClock()
    /** L'ultima app a schermo intero (Calm Otter compresa), per riprendere il conto a schermo riacceso. */
    private var breathClockPackage: String? = null
    private val breathScreenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> moveBreathClock(null)
                Intent.ACTION_USER_PRESENT -> moveBreathClock(breathClockPackage)
                // Senza blocco schermo USER_PRESENT può non arrivare.
                Intent.ACTION_SCREEN_ON -> if (!isKeyguardLocked()) moveBreathClock(breathClockPackage)
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this

        // **Il config XML da solo non basta.** `res/xml/
        // accessibility_service_config.xml` dichiara già
        // `typeWindowStateChanged`, e l'APK lo contiene correttamente
        // (verificato con `aapt2 dump xmltree`: accessibilityEventTypes=0x20),
        // ma il servizio veniva comunque collegato con `eventTypes = 0` —
        // cioè iscritto a *nessun* evento. Il sistema non gli consegnava mai
        // un TYPE_WINDOW_STATE_CHANGED e il blocco delle app non scattava
        // mai, pur con tutti i permessi concessi: il bug principale
        // dell'app, riprodotto e diagnosticato su emulatore API 37
        // (`dumpsys accessibility` mostrava `eventTypes=` vuoto per questo
        // servizio, e `getServiceInfo().eventTypes` valeva 0 già dentro
        // questa callback).
        //
        // Riaffermare qui l'info a runtime è la forma robusta: vale su
        // qualunque versione, non dipende da come il sistema ha (o non ha)
        // applicato il meta-data, e non toglie nulla — il config XML resta
        // comunque necessario perché il servizio compaia in Impostazioni
        // con etichetta e descrizione prima ancora di essere attivato.
        serviceInfo = (serviceInfo ?: AccessibilityServiceInfo()).apply {
            eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or INTERACTION_EVENT_TYPES
            feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
            notificationTimeout = EVENT_NOTIFICATION_TIMEOUT_MS
        }
        usageWatcher = UsageWatcher(applicationContext, mainHandler).also { it.start() }
        val screenFilter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        ContextCompat.registerReceiver(this, breathScreenReceiver, screenFilter, ContextCompat.RECEIVER_NOT_EXPORTED)
        refreshBubble()
    }

    /**
     * Sposta il conto del margine a minuti su [pkg] (o lo ferma, con `null`)
     * e somma il tratto appena chiuso. Conta solo un'app scelta, con il
     * margine a minuti acceso e fuori da una pausa: altrimenti nessun tempo
     * viene registrato, nemmeno in locale.
     */
    private fun moveBreathClock(pkg: String?) {
        val manager = BreathBeforeManager.getInstance(applicationContext)
        val rule = manager.rule()
        val counted = pkg?.takeIf {
            rule.enabled && rule.allowance == BreathAllowance.MINUTES && it in rule.packages &&
                !SessionManager.getInstance(applicationContext).isSessionActive()
        }
        breathClock.switchTo(counted, System.currentTimeMillis())?.let { (app, millis) -> manager.addUsage(app, millis) }
    }

    private fun isKeyguardLocked(): Boolean =
        getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true

    /**
     * Mostra, aggiorna o toglie la bolla secondo [bubbleState]. Si richiama a
     * ogni cambio che la riguarda e ogni 30 secondi finché è visibile (il
     * testo è in minuti: non serve un tick al secondo).
     */
    private fun refreshBubble() {
        mainHandler.removeCallbacks(bubbleTick)
        val now = System.currentTimeMillis()
        val sessionManager = SessionManager.getInstance(applicationContext)
        val state = bubbleState(
            enabled = BubbleSettings.isEnabled(this),
            ownAppInForeground = lastFullScreenPackage == packageName,
            sessionActive = sessionManager.isSessionActive(),
            sessionEndsAt = sessionManager.endTimeMillis(),
            upcomingStartsAt = upcomingStartsAt,
            now = now,
        )
        val window = bubble ?: FloatingBubbleWindow(this).also { bubble = it }
        when (state) {
            BubbleState.Hidden -> window.hide()
            is BubbleState.Active -> {
                val time = durationPillLabel(bubbleMinutes(state.endsAt, now))
                val description = getString(R.string.bubble_description_active, time)
                if (window.isShown) window.update(time, description) else window.show(time, description)
            }
            is BubbleState.Upcoming -> {
                val time = durationPillLabel(bubbleMinutes(state.startsAt, now))
                val label = getString(R.string.bubble_upcoming, time)
                val description = getString(R.string.bubble_description_upcoming, time)
                if (window.isShown) window.update(label, description) else window.show(label, description)
            }
        }
        if (state != BubbleState.Hidden) mainHandler.postDelayed(bubbleTick, BUBBLE_TICK_MS)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Solo l'istante del tocco, per riconoscere il telefono appoggiato su
        // un caricatore wireless (UsageWatcher): nessun contenuto, nessun dato.
        if (event != null && event.eventType and INTERACTION_EVENT_TYPES != 0) {
            usageWatcher?.onTouch()
            return
        }
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return

        val packageName = event.packageName?.toString() ?: return
        // Anche fuori sessione: serve a [onSessionStarted]. Solo in memoria,
        // mai salvato.
        if (event.isFullScreen) {
            val changed = lastFullScreenPackage != packageName
            lastFullScreenPackage = packageName
            if (changed) refreshBubble()
        }
        // Tastiere e barre di sistema si aprono *sopra* l'app: non la cambiano.
        var otherAppOpened = false
        if (event.isFullScreen && packageName !in keyboardPackages() &&
            packageName != BlockPolicy.SYSTEM_UI_PACKAGE && packageName != BlockPolicy.ANDROID_PACKAGE
        ) {
            usageWatcher?.onForegroundApp(packageName)
            breathClockPackage = packageName
            moveBreathClock(packageName)
            // Un respiro prima: conta solo il passaggio a un'app *diversa*.
            // Le finestre di Calm Otter non contano, così app → respiro → la
            // stessa app (dopo "Apri") non è una nuova apertura.
            if (packageName != this.packageName) {
                otherAppOpened = packageName != lastExternalPackage
                lastExternalPackage = packageName
            }
        }
        val sessionManager = SessionManager.getInstance(applicationContext)
        // Il resto della decisione sta in [BlockPolicy.shouldBlock], valutata
        // più sotto; qui si esce subito perché fuori sessione (il caso
        // comune) non serve raccogliere nient'altro.
        val sessionActive = sessionManager.isSessionActive()
        if (!sessionActive) {
            if (otherAppOpened) maybeShowBreathBefore(packageName)
            return
        }

        // **Solo finestre a schermo intero.** Una finestra che si apre
        // *sopra* la schermata corrente non significa che l'utente sia
        // passato a un'altra app: la schermata sotto è già stata giudicata.
        // Senza questo filtro bastava toccare il campo password durante una
        // pausa perché il servizio di suggerimenti del sistema
        // (`com.google.android.ext.services`, misurato su Galaxy S22 / One
        // UI) aprisse il suo popup e facesse comparire il blocco sopra al
        // dialog di sblocco — il bug segnalato due volte. Lo stesso vale per
        // i popup che compaiono dentro un'app *consentita* durante la pausa,
        // che venivano bloccati a torto.
        //
        // Misurato su S22 e su emulatore API 37: un'app aperta davvero
        // (launcher, Impostazioni, Orologio) arriva sempre con
        // `isFullScreen = true`, mentre popup, barre di sistema e le finestre
        // di questa stessa app arrivano con `false`. Il prezzo, coerente col
        // blocco dichiaratamente "morbido" (README, "Known Limits"):
        // un'Activity a tema dialog non verrebbe bloccata. In cambio sparisce
        // una classe intera di blocchi a sproposito, che è il modo peggiore
        // in cui questa funzione possa sbagliare: coprire lo schermo mentre
        // stai usando qualcosa che ti è permesso.
        // Uscita anticipata, prima di interrogare tastiere e dialer: i popup
        // sono frequenti. È la stessa regola di [BlockPolicy.shouldBlock],
        // che la ripete per restare provabile da sola.
        if (!event.isFullScreen) return
        // La tastiera resta necessaria a parte: la sua finestra si dichiara
        // `isFullScreen = true` (verificato su S22), quindi il filtro qui
        // sopra da solo non la coprirebbe.
        val profile = sessionProfile()
        if (!BlockPolicy.shouldBlock(sessionActive, event.isFullScreen, packageName, exemptPackages(), profile.mode, profile.packages)) return
        showBlockScreen()
    }

    /**
     * Una pausa appena partita mentre un'app è già aperta (tipicamente una
     * pausa programmata): nessuna finestra cambia, quindi nessun evento, e
     * il blocco compariva solo alla prossima azione fuori da quell'app
     * (segnalato, issue #1). Si giudica subito l'ultima app a schermo intero
     * vista: il servizio non legge il contenuto delle finestre
     * (`canRetrieveWindowContent="false"`), quindi non può chiedere al
     * sistema quale sia quella in primo piano.
     */
    private fun checkCurrentApp() {
        val packageName = lastFullScreenPackage ?: return
        val sessionActive = SessionManager.getInstance(applicationContext).isSessionActive()
        val profile = sessionProfile()
        if (!BlockPolicy.shouldBlock(sessionActive, true, packageName, exemptPackages(), profile.mode, profile.packages)) return
        showBlockScreen()
    }

    /**
     * Un respiro prima (specs/breath-before/): fuori da una pausa, un'app
     * scelta appena aperta. Prima la finestra-ponte con l'anello del respiro
     * (copre subito l'app, come per il blocco), poi la schermata vera.
     */
    private fun maybeShowBreathBefore(pkg: String) {
        val manager = BreathBeforeManager.getInstance(applicationContext)
        if (pkg in exemptPackages()) return
        val count = manager.onAppOpened(pkg) ?: return
        showBridgeOverlay(breath = true)
        startActivity(BreathBeforeActivity.intent(this, pkg, count))
    }

    private fun showBlockScreen() {
        // Copre subito lo schermo dell'app non consentita, PRIMA di provare ad
        // avviare BlockOverlayActivity: su alcuni dispositivi (osservato su
        // Samsung/One UI) l'avvio di un'Activity da un servizio in background
        // può essere ritardato o soppresso dal sistema (restrizioni "background
        // activity start" introdotte da Android 10), lasciando l'app bloccata
        // visibile e utilizzabile per tutto quel tempo. Questa finestra-ponte
        // usa TYPE_ACCESSIBILITY_OVERLAY, l'unico tipo di finestra che un
        // servizio di accessibilità può disegnare senza permessi aggiuntivi
        // (niente SYSTEM_ALERT_WINDOW da chiedere all'utente), e viene rimossa
        // da BlockOverlayActivity stessa non appena è visibile
        // (vedi [notifyBlockScreenVisible]), o comunque entro
        // [BRIDGE_TIMEOUT_MS] come rete di sicurezza se l'Activity non si
        // presenta mai — non deve restare a coprire lo schermo per sempre.
        showBridgeOverlay()

        val intent = Intent(this, BlockOverlayActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        startActivity(intent)
    }

    private fun showBridgeOverlay(breath: Boolean = false) {
        if (bridgeOverlay != null) return
        try {
            val windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val owner = OverlayLifecycleOwner()
            val appTheme = ThemeManager.getTheme(this)
            val fraction = sessionProgressFraction()
            val realSystemBarsBottomPx = realSystemBarsBottomPx(windowManager)

            val view = ComposeView(this).apply {
                // Sfondo a livello View, dipinto subito dal sistema: copre
                // l'app bloccata già al primo frame, senza aspettare che
                // Compose abbia composto. Compose ci disegna sopra lo sfondo
                // vero della palette un frame dopo.
                setBackgroundColor(Color.BLACK)
                setViewTreeLifecycleOwner(owner)
                setViewTreeViewModelStoreOwner(owner)
                setViewTreeSavedStateRegistryOwner(owner)
                setContent {
                    CalmOtterTheme(appTheme = appTheme) {
                        // **Compensazione degli inset mancanti.** Questa
                        // finestra non riceve gli stessi inset di sistema di
                        // un'Activity: misurato sull'emulatore, vede la barra
                        // di stato ma *non* quella di navigazione (bottom=0
                        // invece di 72px), quindi `safeDrawingPadding()`
                        // dentro [OtterAnchoredScreen] calcolava un'area alta
                        // 72px in più e centrava l'otter 36px più in basso
                        // della schermata vera — un salto visibile al cambio.
                        //
                        // Si toglie la differenza come padding, invece di
                        // ricalcolare qui la posizione dell'otter: la formula
                        // resta una sola, quella di [OtterAnchoredScreen]
                        // (vedi "due numeri che devono coincidere non sono
                        // un'invariante" in specs/app-blocking-and-home-lock).
                        // Se un giorno la finestra ricevesse gli inset giusti,
                        // la differenza diventa zero e non cambia nulla.
                        val density = LocalDensity.current
                        val missingBottom = with(density) {
                            (realSystemBarsBottomPx - WindowInsets.safeDrawing.getBottom(density))
                                .coerceAtLeast(0)
                                .toDp()
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(bottom = missingBottom)
                                // Opaco: a differenza di un'Activity, questa
                                // finestra non ha dietro di sé lo sfondo del
                                // tema XML su cui calmBackground() (un velo
                                // traslucido) conta — senza questa base si
                                // vedrebbe l'app bloccata attraverso il velo.
                                .background(MaterialTheme.colorScheme.background)
                        ) {
                            // **Lo stesso contenitore della schermata vera.**
                            // La posizione dell'otter non è ricalcolata qui:
                            // è OtterAnchoredScreen a deciderla, esattamente
                            // come per BlockScreen (stesso horizontalPadding,
                            // stesso markSize, nessun header). È l'unico modo
                            // per garantire che l'otter non si sposti di un
                            // pixel quando la schermata vera prende il posto
                            // di questa — vedi la storia dell'"otter che
                            // scivola" in specs/app-blocking-and-home-lock.
                            OtterAnchoredScreen(
                                horizontalPadding = 40.dp,
                                otter = {
                                    // Il respiro parte espirato: lo stesso anello con cui
                                    // si apre [BreathBeforeScreen].
                                    if (breath) {
                                        BreathingRing(fullness = { 0f }, modifier = Modifier.size(182.dp))
                                    } else {
                                        ProgressRing(fraction = fraction, modifier = Modifier.size(182.dp))
                                    }
                                    OtterZenMark(markSize = OtterMarkSize)
                                },
                                below = {},
                            )
                        }
                    }
                }
            }

            owner.start()
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                // La finestra deve occupare *tutto* il display e ricevere gli
                // inset delle barre di sistema come li riceve un'Activity
                // edge-to-edge, non venire adattata dal window manager: senza
                // questi flag il `safeDrawingPadding()` dentro
                // [OtterAnchoredScreen] calcolava un'area sicura diversa da
                // quella della schermata vera e l'otter del ponte finiva 42px
                // più in basso (misurato: maschera a 1284-1409 invece di
                // 1242-1367), cioè un salto visibile al cambio.
                // INSET_DECOR è deprecato da Android 11, ma serve ancora sotto
                // (minSdk 26): da lì in su decide `fitInsetsTypes`, qui sotto.
                @Suppress("DEPRECATION")
                (WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_INSET_DECOR),
                PixelFormat.OPAQUE
            ).apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    // Stessa ragione: nessun tipo di inset "consumato" dal
                    // window manager, li gestisce il contenuto come nell'app.
                    fitInsetsTypes = 0
                }
            }
            windowManager.addView(view, params)
            bridgeOverlay = view
            bridgeOwner = owner
            mainHandler.postDelayed(dismissBridgeOverlayRunnable, BRIDGE_TIMEOUT_MS)
        } catch (e: Exception) {
            Log.w(TAG, "Impossibile mostrare la finestra-ponte di blocco", e)
        }
    }

    /**
     * Inset inferiore *reale* delle barre di sistema, letto dal window
     * manager e non dalla finestra-ponte — è il valore che l'Activity di
     * blocco riceve, e serve come riferimento per la compensazione descritta
     * in [showBridgeOverlay]. Sotto API 30 non c'è un modo diretto: si
     * ritorna 0, cioè "nessuna compensazione", che è anche il comportamento
     * che si aveva prima.
     */
    private fun realSystemBarsBottomPx(windowManager: WindowManager): Int {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return 0
        return windowManager.currentWindowMetrics.windowInsets
            .getInsets(android.view.WindowInsets.Type.systemBars())
            .bottom
    }

    /**
     * Stessa frazione che [BlockScreen] passa al proprio [ProgressRing]:
     * l'anello della finestra-ponte parte già al punto giusto invece di
     * saltare da vuoto al valore reale quando arriva la schermata vera.
     */
    private fun sessionProgressFraction(): Float {
        val sessionManager = SessionManager.getInstance(applicationContext)
        val total = sessionManager.totalMillis()
        if (total <= 0L) return 0f
        return (1f - sessionManager.remainingMillis().toFloat() / total.toFloat())
            .coerceIn(0f, 1f)
    }

    private fun dismissBridgeOverlay() {
        val view = bridgeOverlay ?: return
        bridgeOverlay = null
        mainHandler.removeCallbacks(dismissBridgeOverlayRunnable)
        try {
            (getSystemService(Context.WINDOW_SERVICE) as WindowManager).removeView(view)
        } catch (e: Exception) {
            Log.w(TAG, "Impossibile rimuovere la finestra-ponte di blocco", e)
        }
        bridgeOwner?.destroy()
        bridgeOwner = null
    }

    private fun exemptPackages(): Set<String> {
        val telecomManager = getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
        return BlockPolicy.exemptPackages(
            defaultDialer = telecomManager?.defaultDialerPackage, // app Telefono di default del dispositivo
            ownPackage = packageName,                            // questa stessa app, per mostrare il blocco
            keyboards = keyboardPackages(),
            alarmApps = alarmAppPackages(this),
        )
    }

    /** Il profilo (app + modalità allowlist/blocklist) scelto per la sessione in corso. */
    private fun sessionProfile(): AllowedAppsProfile =
        AllowedAppsManager.getInstance(applicationContext)
            .profile(SessionManager.getInstance(applicationContext).sessionProfileId())

    /**
     * Le tastiere installate sul dispositivo.
     *
     * Aprire la tastiera genera un TYPE_WINDOW_STATE_CHANGED con il package
     * dell'IME, che senza questo finiva dritto nel ramo "app non consentita":
     * bug reale segnalato — durante una sessione, aprendo il dialog di
     * sblocco, la schermata di blocco compariva sopra proprio mentre si
     * digitava la password (a volte solo per un istante, a volte chiudendo il
     * dialog e rendendo impossibile terminare la pausa). Una tastiera non è
     * un'app in primo piano: è una finestra che si apre *sopra* quella che
     * c'è già, e quella l'abbiamo già decisa.
     *
     * Tutte le tastiere abilitate, non solo quella predefinita
     * (`DEFAULT_INPUT_METHOD`): cambiare tastiera mentre si scrive è normale,
     * e la nuova deve poter comparire senza far scattare il blocco. Non è un
     * buco: il blocco è dichiaratamente "morbido" (vedi README, "Known
     * Limits"), e comunque queste sono le tastiere che l'utente ha già
     * abilitato nelle impostazioni di sistema.
     */
    private fun keyboardPackages(): Set<String> {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager ?: return emptySet()
        return imm.enabledInputMethodList.mapNotNull { it.packageName }.toSet()
    }

    override fun onInterrupt() {
        dismissBridgeOverlay()
        bubble?.hide()
    }

    override fun onDestroy() {
        usageWatcher?.stop()
        usageWatcher = null
        moveBreathClock(null)
        ignoringErrors { unregisterReceiver(breathScreenReceiver) }
        mainHandler.removeCallbacks(bubbleTick)
        bubble?.hide()
        bubble = null
        dismissBridgeOverlay()
        if (instance === this) instance = null
        super.onDestroy()
    }

    companion object {
        private const val TAG = "AppBlockerA11yService"
        /** Click e scorrimenti: arrivano anche senza leggere il contenuto, e non servono che come "qualcuno tocca". */
        private const val INTERACTION_EVENT_TYPES =
            AccessibilityEvent.TYPE_VIEW_CLICKED or AccessibilityEvent.TYPE_VIEW_LONG_CLICKED or
                AccessibilityEvent.TYPE_VIEW_SCROLLED or AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED
        private const val BRIDGE_TIMEOUT_MS = 1500L
        private const val BRIDGE_HANDOFF_MS = 450L
        private const val BUBBLE_TICK_MS = 30_000L

        /** Zero, non i 100ms del config XML: `notificationTimeout` è il
         * ritardo minimo con cui il sistema consegna un evento dello stesso
         * tipo, quindi ogni millisecondo qui è tempo in cui l'app bloccata
         * resta scoperta. Non c'è motivo di frenare: il gestore esce subito
         * quando non c'è una sessione attiva, che è il caso comune. */
        private const val EVENT_NOTIFICATION_TIMEOUT_MS = 0L

        // Un servizio è un Context, ma il riferimento viene azzerato in
        // onDestroy(): non può sopravvivergli.
        @SuppressLint("StaticFieldLeak")
        @Volatile private var instance: AppBlockerAccessibilityService? = null

        /** L'ultima app vista a schermo intero, per [checkCurrentApp]. */
        @Volatile private var lastFullScreenPackage: String? = null

        /** L'ultima app a schermo intero che non è Calm Otter, per [maybeShowBreathBefore]. Solo in memoria. */
        @Volatile private var lastExternalPackage: String? = null

        /** Chiamato da [SessionManager.startSession]: vedi [checkCurrentApp]. */
        fun onSessionStarted() {
            val service = instance ?: return
            // Una pausa partita: decide lei, il respiro si chiude.
            BreathBeforeActivity.closeIfOpen()
            service.mainHandler.post {
                service.upcomingStartsAt = 0L
                service.checkCurrentApp()
                service.usageWatcher?.onSessionChanged()
                service.refreshBubble()
            }
        }

        /** Chiamato da [SessionManager.endSession]: il conto dell'uso riparte da zero. */
        fun onSessionEnded() {
            val service = instance ?: return
            service.mainHandler.post {
                service.usageWatcher?.onSessionChanged()
                service.refreshBubble()
            }
        }

        /** L'avviso di una pausa programmata (0 = annullato): la bolla fa il conto alla rovescia. */
        fun onPauseUpcoming(startsAt: Long) {
            val service = instance ?: return
            service.mainHandler.post {
                service.upcomingStartsAt = startsAt
                service.refreshBubble()
            }
        }

        /** L'interruttore in Impostazioni è cambiato. */
        fun onBubbleSettingChanged() {
            val service = instance ?: return
            service.mainHandler.post { service.refreshBubble() }
        }

        /** "Non ora" dalla notifica: vedi [UsageWatcher.onNotNow]. */
        fun onUsageNotNow() {
            val service = instance ?: return
            service.mainHandler.post { service.usageWatcher?.onNotNow() }
        }

        /** La regola è cambiata in Impostazioni. */
        fun onUsageRuleChanged() {
            val service = instance ?: return
            service.mainHandler.post { service.usageWatcher?.onRuleChanged() }
        }

        /** Chiamato da [BlockOverlayActivity.onResume]: la vera schermata di
         * blocco sta entrando. Il ponte resta ancora [BRIDGE_HANDOFF_MS], il
         * tempo dell'animazione di apertura di sistema: `onResume` arriva
         * all'inizio, e togliendolo subito si vedeva la schermata scorrere
         * di lato sopra l'app bloccata (visto su emulatore API 37). */
        fun notifyBlockScreenVisible() {
            val service = instance ?: return
            service.mainHandler.removeCallbacks(service.dismissBridgeOverlayRunnable)
            service.mainHandler.postDelayed(service.dismissBridgeOverlayRunnable, BRIDGE_HANDOFF_MS)
        }
    }
}
