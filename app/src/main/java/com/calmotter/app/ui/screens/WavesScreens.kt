package com.calmotter.app.ui.screens

import android.app.Activity
import android.nfc.NfcAdapter
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.annotation.VisibleForTesting
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.calmotter.app.EndReason
import com.calmotter.app.NfcKeyManager
import com.calmotter.app.PasswordManager
import com.calmotter.app.R
import com.calmotter.app.WAVE_BREAK_OPTIONS
import com.calmotter.app.WAVE_COUNT_OPTIONS
import com.calmotter.app.WAVE_MINUTE_OPTIONS
import com.calmotter.app.WaveManager
import com.calmotter.app.WavePlan
import com.calmotter.app.clockTime
import com.calmotter.app.durationWords
import com.calmotter.app.minutesLeft
import com.calmotter.app.nfc.NfcTagReader
import com.calmotter.app.ui.mascot.OtterZenMark
import com.calmotter.app.ui.theme.muted
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Le onde del giro come puntini: pieni quelle fatte, allungato quello in
 * corso ([current], 0 = nessuno), tenui le altre (specs/waves/).
 */
@Composable
internal fun WaveDots(done: Int, current: Int, count: Int, modifier: Modifier = Modifier) {
    val description = stringResource(R.string.waves_dots_description, done, count)
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.clearAndSetSemantics { contentDescription = description },
    ) {
        for (wave in 1..count) {
            val full = wave <= done || wave == current
            Box(
                Modifier
                    .size(width = if (wave == current) 24.dp else 8.dp, height = 8.dp)
                    .clip(CircleShape)
                    .background(
                        if (full) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                    ),
            )
        }
    }
}

/** Il foglio che regola e avvia le onde, dal bottone "Onde" in Home. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WavePlanSheet(
    plan: WavePlan,
    onPlanChange: (WavePlan) -> Unit,
    exactAlarmsAllowed: Boolean,
    onAllowExactAlarms: () -> Unit,
    onStart: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
    val scope = rememberCoroutineScope()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        // Come WeekShareSheet: i colori di serie del foglio non seguono la palette.
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        dragHandle = { BottomSheetDefaults.DragHandle(color = MaterialTheme.colorScheme.muted(0.5f)) },
    ) {
        WavePlanChooser(
            plan = plan,
            onPlanChange = onPlanChange,
            exactAlarmsAllowed = exactAlarmsAllowed,
            onAllowExactAlarms = onAllowExactAlarms,
            // Prima si chiude il foglio, poi parte la pausa: insieme, la
            // schermata cambierebbe sotto un foglio ancora aperto.
            onStart = {
                scope.launch {
                    sheetState.hide()
                    onStart()
                }
            },
            modifier = Modifier.navigationBarsPadding(),
        )
    }
}

/** Il contenuto del foglio, a parte per poterlo provare negli screenshot test. */
@Composable
fun WavePlanChooser(
    plan: WavePlan,
    onPlanChange: (WavePlan) -> Unit,
    exactAlarmsAllowed: Boolean,
    onAllowExactAlarms: () -> Unit,
    onStart: () -> Unit,
    modifier: Modifier = Modifier,
    now: Long = System.currentTimeMillis(),
) {
    val context = LocalContext.current
    Column(modifier = modifier.fillMaxWidth().padding(horizontal = PageMargin).padding(bottom = 16.dp)) {
        // Le scelte scorrono (testo grande, finestra bassa), "Inizia" resta in fondo.
        Column(modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            Text(
                stringResource(R.string.waves_name),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                stringResource(R.string.waves_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.muted(0.7f),
                modifier = Modifier.padding(top = 4.dp),
            )
            WaveChoice(R.string.waves_each, WAVE_MINUTE_OPTIONS, plan.waveMinutes, { "$it min" }) {
                onPlanChange(plan.copy(waveMinutes = it))
            }
            WaveChoice(R.string.waves_break, WAVE_BREAK_OPTIONS, plan.breakMinutes, { "$it min" }) {
                onPlanChange(plan.copy(breakMinutes = it))
            }
            WaveChoice(R.string.waves_how_many, WAVE_COUNT_OPTIONS, plan.count, { "$it" }) {
                onPlanChange(plan.copy(count = it))
            }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.06f),
                modifier = Modifier.fillMaxWidth().padding(top = 20.dp),
            ) {
                Text(
                    text = stringResource(
                        R.string.waves_summary,
                        durationWords(context, plan.calmMinutes),
                        clockTime(now + plan.totalMinutes * 60_000L),
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                )
            }
            if (!exactAlarmsAllowed) {
                ExactAlarmsNotice(
                    onAllow = onAllowExactAlarms,
                    text = R.string.waves_exact_notice,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
        }
        Button(
            onClick = onStart,
            contentPadding = CtaPadding,
            modifier = Modifier.fillMaxWidth().padding(top = 20.dp).heightIn(min = 48.dp),
        ) { Text(stringResource(R.string.waves_start)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WaveChoice(title: Int, options: List<Int>, selected: Int, label: (Int) -> String, onSelect: (Int) -> Unit) {
    Text(
        stringResource(title),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.muted(0.7f),
        modifier = Modifier.padding(top = 16.dp),
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { CalmPill(label = label(it), selected = it == selected, onClick = { onSelect(it) }) }
    }
}

/** L'orologio di [AshoreScreen], fissabile negli screenshot test. */
internal object AshoreClock {
    @VisibleForTesting var now: () -> Long = System::currentTimeMillis
}

/**
 * "A riva": i minuti liberi fra due onde. Il telefono è libero, questa
 * schermata dice solo quanto resta e permette di ripartire prima o di
 * fermarsi. Fermarsi segue la regola di ogni uscita: con una password serve
 * la password (o il sassolino), altrimenti basterebbe aspettare i minuti
 * liberi per sciogliere il patto. Senza password, un tocco.
 *
 * Stesso contenitore di Home e blocco, così l'otter resta dov'è.
 */
@Composable
fun AshoreScreen(
    waves: WaveManager,
    passwordManager: PasswordManager,
    /** I minuti sono finiti, o il giro è cambiato altrove (notifica, allarme). */
    onOver: () -> Unit,
    onStartNow: () -> Unit,
    onStop: (reason: String) -> Unit,
    drawOtter: Boolean = true,
    otterFloatOffset: State<Float>? = null,
    otterScrollState: ScrollState = rememberScrollState(),
) {
    val context = LocalContext.current
    val breakEnd = remember { waves.breakEndMillis() }
    val done = remember { waves.currentWave() }
    val count = remember { waves.waveCount() }
    var minutes by remember { mutableIntStateOf(minutesLeft(breakEnd, AshoreClock.now())) }
    var stopping by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (waves.breakEndMillis() == breakEnd && AshoreClock.now() < breakEnd) {
            minutes = minutesLeft(breakEnd, AshoreClock.now())
            delay((breakEnd - AshoreClock.now()).coerceIn(1L, 1_000L))
        }
        onOver()
    }

    OtterAnchoredScreen(
        horizontalPadding = PageMargin,
        scrollState = otterScrollState,
        // Due bottoni: 12 + 48 + 48 + 16.
        footerHeight = 124.dp,
        background = { centerY, scale -> PondStill(centerY = centerY, scale = scale, modifier = Modifier.fillMaxSize()) },
        otter = {
            if (drawOtter) {
                val float = otterFloatOffset ?: rememberOtterFloatOffset(periodMillis = 5200)
                Box(Modifier.graphicsLayer { translationY = float.value * density }) { OtterZenMark(markSize = OtterMarkSize) }
            }
        },
        footer = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 16.dp),
            ) {
                Button(
                    onClick = onStartNow,
                    contentPadding = CtaPadding,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.waves_start_now)) }
                TextButton(
                    onClick = { if (passwordManager.isPasswordSet()) stopping = true else onStop(EndReason.STOPPED) },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.waves_stop)) }
            }
        },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painter = painterResource(R.drawable.ic_waves),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.waves_ashore).uppercase(),
                style = MaterialTheme.typography.labelSmall,
                letterSpacing = 0.12.em,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Text(
            text = pluralStringResource(R.plurals.waves_free_left, minutes, minutes),
            color = MaterialTheme.colorScheme.primary,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 12.dp),
        )
        WaveDots(done = done, current = 0, count = count)
        Text(
            text = stringResource(R.string.waves_phone_free) + " " +
                stringResource(R.string.waves_next_at, clockTime(breakEnd), done + 1, count),
            color = MaterialTheme.colorScheme.muted(0.75f),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = CenteredTextInset, vertical = 16.dp),
        )
    }

    if (stopping) {
        // Il sassolino vale qui come per uscire da una pausa.
        val activity = context as? Activity
        val nfcKey = remember { NfcKeyManager.getInstance(context) }
        val pebble = activity != null && nfcKey.hasKey() && NfcAdapter.getDefaultAdapter(context) != null
        if (pebble) {
            val notTheKey = stringResource(R.string.nfc_key_not_this)
            DisposableEffect(Unit) {
                val main = Handler(Looper.getMainLooper())
                val reader = NfcTagReader(activity)
                reader.start { tag ->
                    val id = tag.id ?: ByteArray(0)
                    main.post {
                        if (nfcKey.matches(id)) {
                            stopping = false
                            onStop(EndReason.NFC_KEY)
                        } else {
                            Toast.makeText(context, notTheKey, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                onDispose { reader.stop() }
            }
        }
        PasswordVerifyDialog(
            passwordManager = passwordManager,
            title = stringResource(R.string.waves_stop),
            confirmLabel = stringResource(R.string.waves_stop),
            message = stringResource(if (pebble) R.string.waves_stop_prompt_pebble else R.string.waves_stop_prompt),
            onDismiss = { stopping = false },
            onVerified = { onStop(EndReason.PASSWORD) },
        )
    }
}
