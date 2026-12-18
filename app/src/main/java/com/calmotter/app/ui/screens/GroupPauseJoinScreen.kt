package com.calmotter.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.VisibleForTesting
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.calmotter.app.GroupPauseRecipe
import com.calmotter.app.R
import com.calmotter.app.RecipeDecodeResult
import com.calmotter.app.decodeGroupPauseRecipeResult
import com.calmotter.app.ui.mascot.OtterZenMark
import com.google.zxing.BinaryBitmap
import com.google.zxing.MultiFormatReader
import com.google.zxing.NotFoundException
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer

private enum class JoinMode { SCAN, MANUAL }

private sealed class JoinFlowStep {
    data object Live : JoinFlowStep()
    data object QrOrCode : JoinFlowStep()
    // Il nome dell'host arriva dal LOBBY: della lobby dal vivo; dal percorso
    // QR/codice non c'è (null), ed è il motivo per cui lì resta generico.
    data class Countdown(val recipe: GroupPauseRecipe, val hostName: String? = null) : JoinFlowStep()
}

private val JoinFlowStepSaver = listSaver<JoinFlowStep, Any?>(
    save = { step ->
        when (step) {
            JoinFlowStep.Live -> listOf("live")
            JoinFlowStep.QrOrCode -> listOf("qr")
            is JoinFlowStep.Countdown -> with(step.recipe) {
                listOf("countdown", durationMinutes, startAtEpochMillis, groupTag, activityId, step.hostName)
            }
        }
    },
    restore = { saved ->
        when (saved[0]) {
            "qr" -> JoinFlowStep.QrOrCode
            "countdown" -> JoinFlowStep.Countdown(
                GroupPauseRecipe(
                    durationMinutes = saved[1] as Int,
                    startAtEpochMillis = saved[2] as Long,
                    groupTag = saved[3] as Int,
                    activityId = saved[4] as Int,
                ),
                hostName = saved[5] as String?,
            )
            else -> JoinFlowStep.Live
        }
    },
)

/**
 * Unisciti al Tempo Insieme: la lobby dal vivo (Bluetooth+NFC — vedi
 * GroupPauseBluetoothLobbyJoinScreen) è il punto di ingresso predefinito;
 * chi preferisce un codice/QR può passare a [GroupPauseCodeEntryScreen]
 * tramite il link "Scansiona o inserisci un codice" dentro alla lobby
 * stessa (prima "Ho un codice o un QR" — poco intuitivo come link, non
 * descriveva un'azione). Stesso conto alla rovescia condiviso alla fine di
 * entrambi i percorsi.
 *
 * [JoinFlowStep.QrOrCode] è un ripiego raggiunto dalla lobby, non un passo
 * alla pari: il suo `onCancel` torna a [JoinFlowStep.Live] invece di uscire
 * dal flusso — segnalato ("il cancel di scan qr deve tornare alla pagina
 * di look"), perché usciva fino in fondo, allo stesso posto di "Annulla"
 * dalla lobby stessa, cancellando la distinzione fra le due uscite.
 */
@Composable
fun GroupPauseJoinScreen(
    onJoined: (durationMinutes: Int, companions: List<String>, groupTag: Int, activityId: Int) -> Unit,
    onCancel: () -> Unit,
) {
    // Salvabile: ruotando, piegando o ridimensionando la finestra l'Activity
    // viene ricreata, e con `remember` lo scanner QR (o il conto alla
    // rovescia) tornava alla lobby.
    var step by rememberSaveable(stateSaver = JoinFlowStepSaver) {
        mutableStateOf<JoinFlowStep>(JoinFlowStep.Live)
    }

    when (val current = step) {
        JoinFlowStep.Live -> GroupPauseBluetoothLobbyJoinScreen(
            onRecipeReady = { recipe, hostName -> step = JoinFlowStep.Countdown(recipe, hostName) },
            onWantCodeInstead = { step = JoinFlowStep.QrOrCode },
            onCancel = onCancel,
        )
        JoinFlowStep.QrOrCode -> GroupPauseCodeEntryScreen(
            onRecipeReady = { recipe -> step = JoinFlowStep.Countdown(recipe) },
            // Torna alla lobby dal vivo ("Cerca un amico…"), non fuori dal
            // flusso — segnalato: "Annulla" dallo scanner QR portava fino in
            // fondo, allo stesso posto di "Annulla" dalla lobby stessa.
            // Questo è un ripiego raggiunto da un link dentro la lobby, non
            // un passo suo pari: uscirne riporta a dov'era chi ci è entrato,
            // non un passo più indietro di quello.
            onCancel = { step = JoinFlowStep.Live },
        )
        is JoinFlowStep.Countdown -> GroupPauseCountdownScreen(
            durationMinutes = current.recipe.durationMinutes,
            startAtEpochMillis = current.recipe.startAtEpochMillis,
            onReady = {
                onJoined(
                    current.recipe.durationMinutes,
                    listOfNotNull(current.hostName),
                    current.recipe.groupTag,
                    current.recipe.activityId,
                )
            },
            onCancel = onCancel,
            header = { _, _ -> TogetherActivityCard(activityId = current.recipe.activityId) },
        )
    }
}

/**
 * Ripiego QR/codice manuale, raggiunto dal link "Scansiona o inserisci un
 * codice" dentro alla lobby dal vivo. La modalità Scansiona è ora **a
 * schermo intero** (richiesto esplicitamente): la fotocamera è l'unico
 * contenuto reale di quella schermata, quindi non ha senso comprimerla in
 * un riquadro dentro una colonna con padding come il resto dell'app — vedi
 * [ScanFullScreen]. La modalità manuale, che non ha nulla da mostrare a
 * piena pagina (solo un campo di testo), resta sul layout standard
 * [CalmScreenColumn].
 */
@Composable
// `internal`, non `private`: CtaButtonInvariantsTest la compone direttamente
// per proteggere la gerarchia della modalità manuale (un solo bottone,
// "Unisciti", in fondo) da una regressione silenziosa.
@VisibleForTesting
internal fun GroupPauseCodeEntryScreen(onRecipeReady: (GroupPauseRecipe) -> Unit, onCancel: () -> Unit) {
    var mode by rememberSaveable { mutableStateOf(JoinMode.SCAN) }
    // Indietro, da entrambe le modalità, fa quello che fa la freccia / "Annulla".
    BackHandler(onBack = onCancel)

    when (mode) {
        JoinMode.SCAN -> ScanFullScreen(
            onRecipeReady = onRecipeReady,
            onSwitchToManual = { mode = JoinMode.MANUAL },
            onCancel = onCancel,
        )
        JoinMode.MANUAL -> ManualCodeScreen(
            onRecipeReady = onRecipeReady,
            onScanInstead = { mode = JoinMode.SCAN },
            onCancel = onCancel,
        )
    }
}

/**
 * Il codice da incollare o digitare. **Un solo bottone**, "Unisciti", fisso
 * in fondo (regola della CTA in CLAUDE.md) e attivo appena c'è un codice:
 * prima i bottoni erano tre — "Unisciti" tonale sotto il campo, "Annulla"
 * e "Scansiona" pieno in fondo, cioè la CTA più evidente era l'alternativa,
 * non l'azione di questa pagina (segnalato: "troppi bottoni"). Ora
 * "Scansiona un QR" è un link sotto il campo e si esce con la freccia in
 * alto, come nelle altre pagine di Tempo insieme.
 */
@Composable
private fun ManualCodeScreen(
    onRecipeReady: (GroupPauseRecipe) -> Unit,
    onScanInstead: () -> Unit,
    onCancel: () -> Unit,
) {
    var code by rememberSaveable { mutableStateOf("") }
    var errorText by remember { mutableStateOf("") }
    val invalidCodeText = stringResource(R.string.group_pause_invalid_code)
    val otherVersionText = stringResource(R.string.group_pause_other_version)

    CalmScreenColumn(contentPadding = PaddingValues(horizontal = PageMargin, vertical = 16.dp), verticalArrangement = Arrangement.Top) {
        Row(modifier = Modifier.fillMaxWidth()) {
            IconButton(onClick = onCancel) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.action_back),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
        CenteredInRemainingSpace {
            OtterRingIllustration(dashed = false) { OtterZenMark(markSize = 88.dp) }
            Text(
                text = stringResource(R.string.group_pause_join_title),
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 14.dp, bottom = 20.dp)
            )
            CalmTextField(
                value = code,
                onValueChange = { code = it; errorText = "" },
                label = stringResource(R.string.group_pause_manual_code_hint),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None),
                modifier = Modifier.fillMaxWidth(),
            )
            if (errorText.isNotBlank()) {
                Text(
                    text = errorText,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                )
            }
            CalmLinkRow(
                text = stringResource(R.string.group_pause_scan_instead),
                onClick = onScanInstead,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
        Button(
            contentPadding = CtaPadding,
            onClick = {
                errorText = when (val result = decodeGroupPauseRecipeResult(code)) {
                    is RecipeDecodeResult.Ok -> { onRecipeReady(result.recipe); "" }
                    RecipeDecodeResult.OtherVersion -> otherVersionText
                    RecipeDecodeResult.Invalid -> invalidCodeText
                }
            },
            enabled = code.isNotBlank(),
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp, start = 8.dp, end = 8.dp).heightIn(min = 52.dp),
        ) {
            Text(stringResource(R.string.group_pause_manual_code_join_button))
        }
    }
}

/**
 * Fotocamera a piena pagina per la scansione del QR — prima confinata in un
 * riquadro di 260dp dentro alla stessa colonna con padding di tutte le altre
 * schermate (Fase 1, mai messo in discussione finché non segnalato).
 * [QrScannerView] riempie l'intero schermo, dietro a tutto il resto;
 * controlli e istruzioni stanno sopra come overlay, con un velo scuro
 * sfumato dietro al testo — l'anteprima della fotocamera può essere di
 * qualunque colore/luminosità reale, un testo colorato dal tema non
 * garantirebbe leggibilità sopra di essa.
 *
 * Prima del permesso fotocamera non c'è ancora nulla da mostrare a piena
 * pagina: quello stato usa lo sfondo/i colori standard dell'app
 * ([calmBackground]), non l'overlay scuro pensato per stare sopra
 * l'anteprima live.
 */
@Composable
private fun ScanFullScreen(
    onRecipeReady: (GroupPauseRecipe) -> Unit,
    onSwitchToManual: () -> Unit,
    onCancel: () -> Unit,
) {
    val context = LocalContext.current
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasPermission = granted }

    // Il popup di sistema parte subito, non solo dopo un tap su "Concedi"
    // nella schermata sotto — segnalato: si toccava "Scansiona o inserisci
    // un codice" e ci si ritrovava davanti a un'altra schermata da leggere
    // e un altro bottone da toccare prima di vedere il popup vero, con la
    // fotocamera già annunciata come lo scopo di questo passo. `Unit` come
    // chiave: riparte ogni volta che si rientra in questa schermata (non a
    // ogni ricomposizione), così un rifiuto non intrappola in un loop di
    // popup ma un nuovo ingresso — dalla lobby dal vivo, di nuovo — la
    // rischiede. La schermata di motivazione sotto resta: è il ripiego per
    // chi nega, con il link al codice manuale.
    LaunchedEffect(Unit) {
        if (!hasPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (hasPermission) {
            var errorText by remember { mutableStateOf<String?>(null) }
            val invalidCodeText = stringResource(R.string.group_pause_invalid_code)
            val otherVersionText = stringResource(R.string.group_pause_other_version)

            QrScannerView(
                onDecoded = { raw ->
                    when (val result = decodeGroupPauseRecipeResult(raw)) {
                        is RecipeDecodeResult.Ok -> onRecipeReady(result.recipe)
                        RecipeDecodeResult.OtherVersion -> errorText = otherVersionText
                        RecipeDecodeResult.Invalid -> errorText = invalidCodeText
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            // Riquadro guida puramente decorativo (zxing analizza l'intero
            // fotogramma, non solo quest'area) — indica dove inquadrare senza
            // costringere a una geometria di scansione che il decoder non ha.
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(240.dp)
                    .border(3.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(24.dp))
            )

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.6f))
                        )
                    )
                    .safeDrawingPadding()
                    .padding(horizontal = PageMargin, vertical = 24.dp)
            ) {
                Text(
                    text = stringResource(R.string.group_pause_scan_instruction),
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(bottom = errorText?.let { 8.dp } ?: 0.dp)
                )
                errorText?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
                }
                // Bianco come "Annulla" in alto: in verde scuro sopra
                // l'anteprima della fotocamera quasi non si leggeva.
                TextButton(onClick = onSwitchToManual, modifier = Modifier.padding(top = 8.dp)) {
                    Text(stringResource(R.string.group_pause_manual_entry_link), color = Color.White)
                }
            }
        } else {
            // "Concedi" ancorato al fondo pagina, a tutta larghezza, 48.dp —
            // stesso standard del resto dell'app in questa serie di
            // modifiche: il testo di motivazione vive in una Column interna
            // con weight(1f) e la stessa Arrangement.Center di prima, il
            // bottone (e il link "inserisci codice" sotto di lui) restano
            // gli ultimi fratelli non pesati.
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .calmBackground()
                    .safeDrawingPadding()
                    .pageWidth()
                    .padding(32.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    // Prima era l'unica schermata dell'intero flusso "Tempo
                    // insieme" senza alcuna mascotte — segnalato insieme al
                    // vuoto verticale delle altre schermate "in attesa" di
                    // questo file. Tratteggiato perché il permesso manca
                    // davvero: stessa logica di OtterRingIllustration nelle
                    // altre schermate del flusso Join.
                    OtterRingIllustration(dashed = true) { OtterZenMark(markSize = 88.dp) }
                    Text(
                        text = stringResource(R.string.group_pause_camera_permission_rationale),
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 14.dp, bottom = 12.dp)
                    )
                }
                Button(
                    contentPadding = CtaPadding,
                    onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.permission_action_grant))
                }
                // Senza questo, negare la fotocamera era un vicolo cieco:
                // restavano solo "Concedi" e "Annulla", mentre il codice si
                // può benissimo digitare. Resta un link di testo e non un
                // [CalmSecondaryButton] perché qui l'azione principale
                // ("Concedi") è già un Button pieno.
                TextButton(
                    onClick = onSwitchToManual,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                ) {
                    Text(stringResource(R.string.group_pause_manual_entry_link))
                }
            }
        }

        // Barra superiore: sempre visibile, indipendentemente dal permesso —
        // uscire non deve dipendere dall'aver concesso la fotocamera.
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent)
                    )
                )
                .safeDrawingPadding()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.Start,
        ) {
            TextButton(onClick = onCancel) {
                Text(stringResource(android.R.string.cancel), color = Color.White)
            }
        }
    }
}

/**
 * Anteprima fotocamera (CameraX) + decodifica QR (zxing) frame per frame.
 * `ImageAnalysis` gira sull'executor principale ([ContextCompat.getMainExecutor]):
 * [onDecoded] è quindi già sicuro da chiamare direttamente su stato Compose,
 * senza bisogno di un dispatch esplicito.
 */
@Composable
private fun QrScannerView(onDecoded: (String) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember { PreviewView(context) }

    DisposableEffect(Unit) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        cameraProviderFuture.addListener({
            val cameraProvider = cameraProviderFuture.get()
            val preview = Preview.Builder().build().apply {
                surfaceProvider = previewView.surfaceProvider
            }
            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
                .apply { setAnalyzer(ContextCompat.getMainExecutor(context), QrCodeAnalyzer(onDecoded)) }
            cameraProvider.unbindAll()
            cameraProvider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
        }, ContextCompat.getMainExecutor(context))

        onDispose {
            cameraProviderFuture.get().unbindAll()
        }
    }

    AndroidView(modifier = modifier, factory = { previewView })
}

/**
 * Un solo formato atteso (QR_CODE): `MultiFormatReader.decode()` fallisce
 * con `NotFoundException` per la stragrande maggioranza dei fotogrammi
 * (nessun codice a barre nell'inquadratura in quel momento) — normale,
 * non un errore da segnalare, si ignora e si riprova al fotogramma
 * successivo.
 */
private class QrCodeAnalyzer(private val onDecoded: (String) -> Unit) : ImageAnalysis.Analyzer {
    private val reader = MultiFormatReader()

    override fun analyze(image: ImageProxy) {
        try {
            val plane = image.planes[0]
            val buffer = plane.buffer
            val bytes = ByteArray(buffer.remaining()).also { buffer.get(it) }
            val source = PlanarYUVLuminanceSource(
                bytes, plane.rowStride, image.height,
                0, 0, image.width, image.height,
                false,
            )
            val bitmap = BinaryBitmap(HybridBinarizer(source))
            val result = reader.decode(bitmap)
            onDecoded(result.text)
        } catch (e: NotFoundException) {
            // Nessun QR in questo fotogramma — atteso, si riprova al prossimo.
        } catch (e: Exception) {
            // Fotogramma non decodificabile per un altro motivo — si ignora.
        } finally {
            image.close()
        }
    }
}
