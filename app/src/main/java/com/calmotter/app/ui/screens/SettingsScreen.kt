package com.calmotter.app.ui.screens

import android.provider.Settings
import android.content.Intent
import com.calmotter.app.durationWords
import com.calmotter.app.Share
import com.calmotter.app.ui.theme.muted
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.unit.em
import com.calmotter.app.ScheduleManager
import com.calmotter.app.SlowExitManager
import com.calmotter.app.NfcKeyManager
import com.calmotter.app.nfc.NfcTagReader
import com.calmotter.app.OtterHint
import com.calmotter.app.WeeklySummary
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.Icon
import com.calmotter.app.BuildConfig
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.calmotter.app.AllowedAppsManager
import com.calmotter.app.AppTheme
import com.calmotter.app.PasswordManager
import com.calmotter.app.PauseKind
import com.calmotter.app.PhraseManager
import com.calmotter.app.R
import com.calmotter.app.BubbleSettings
import com.calmotter.app.UsagePauseManager
import com.calmotter.app.BreathBeforeManager
import com.calmotter.app.sound.RelaxSound

/**
 * Configurazione, in quest'ordine — Tema, Password, Pausa, Permessi,
 * Info (riordinato, vedi il commento sopra alle chiamate delle sezioni per
 * il perché): personalizzazione (palette, griglia 2×2); lo stato della
 * password (chi l'ha impostata, cambio password, elenco app consentite);
 * le preferenze non critiche
 * (frasi riflessive, un toggle); stato di accessibilità/DND (spostati qui
 * dalla Home, vedi MainScreen.kt e home-and-settings/requirements.md — non
 * bloccano l'avvio di una pausa in sé, quindi controllarli a ogni apertura
 * dell'app era percepito come fastidioso); e una sezione "Info" con link
 * esterni (repo GitHub, licenza, sviluppatore). Ogni sezione è una card a
 * bassa opacità con righe divise da [HorizontalDivider] — stesso linguaggio
 * visivo in tutta la schermata, niente più pulsanti pieni o un Checkbox
 * isolato.
 *
 * Diversi valori (stato accessibilità/DND) dipendono da stato esterno
 * che Compose non osserva automaticamente: vanno ricalcolati manualmente a
 * ogni onResume() dell'Activity tramite [resumeSignal] (vedi
 * SettingsActivity) — stesso pattern di MainScreen/OnboardingScreen.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    currentTheme: AppTheme,
    partnerName: String?,
    passwordManager: PasswordManager,
    phraseManager: PhraseManager,
    resumeSignal: Int,
    isAccessibilityServiceEnabled: () -> Boolean,
    isDndAccessGranted: () -> Boolean,
    onGrantAccessibility: () -> Unit,
    onGrantDnd: () -> Unit,
    onPickTheme: (AppTheme) -> Unit,
    onManageAppsVerified: () -> Unit,
    onScheduledPauses: () -> Unit = {},
    onSleepPauses: () -> Unit = {},
    onUsagePause: () -> Unit = {},
    onBreathBefore: () -> Unit = {},
    onChangePassword: () -> Unit,
    onInfo: () -> Unit = {},
) {
    var accessibilityOk by remember { mutableStateOf(isAccessibilityServiceEnabled()) }
    var dndOk by remember { mutableStateOf(isDndAccessGranted()) }

    // Senza password (onboarding "Da solo"): la riga diventa "Aggiungi una
    // password" e l'uscita lenta non si spegne. Riletta al ritorno dalla
    // pagina della password.
    var hasPassword by remember { mutableStateOf(passwordManager.isPasswordSet()) }

    LaunchedEffect(resumeSignal) {
        accessibilityOk = isAccessibilityServiceEnabled()
        dndOk = isDndAccessGranted()
        hasPassword = passwordManager.isPasswordSet()
    }

    var phrasesEnabled by remember { mutableStateOf(phraseManager.isEnabled()) }
    // Gestito qui (non più in SettingsActivity via un AlertDialog.Builder di
    // sistema con un EditText — non Material, stonava nel resto di un'app
    // 100% Compose) tramite lo stesso PasswordVerifyDialog usato da
    // BlockScreen per sbloccare una sessione — vedi la sua stessa doc.
    var showManageAppsDialog by rememberSaveable { mutableStateOf(false) }

    // Uscita lenta: prima la password, poi la scelta (Spenta / 5 / 10 / 15).
    val context = LocalContext.current
    // Suono generale (specs/relax-sound/): nessuna password, non allenta il blocco.
    val allowedAppsManager = remember { AllowedAppsManager.getInstance(context) }
    var generalSound by remember { mutableStateOf(allowedAppsManager.generalSound()) }
    var showSoundDialog by rememberSaveable { mutableStateOf(false) }
    val slowExitManager = remember { SlowExitManager.getInstance(context) }
    var slowExitEnabled by remember { mutableStateOf(slowExitManager.isEnabled()) }
    var slowExitWait by remember { mutableIntStateOf(slowExitManager.waitMinutes()) }
    LaunchedEffect(resumeSignal) { slowExitEnabled = slowExitManager.isEnabled() }
    var showSlowExitPassword by rememberSaveable { mutableStateOf(false) }
    var showSlowExitChoice by rememberSaveable { mutableStateOf(false) }
    // Chiave NFC (specs/nfc-key/): la riga c'è solo se il telefono ha l'NFC.
    val nfcKeyManager = remember { NfcKeyManager.getInstance(context) }
    val nfcSupported = remember { NfcTagReader.isSupported(context as? android.app.Activity) }
    var hasNfcKey by remember { mutableStateOf(nfcKeyManager.hasKey()) }
    var showNfcKeyPassword by rememberSaveable { mutableStateOf(false) }
    var showNfcKeyDialog by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .pageWidth()
            .padding(horizontal = PageMargin, vertical = 24.dp)
    ) {
        // Ordine: Tema, Password, Home, Pausa, Permessi, Info — segnalato
        // ("riordina le sezioni"). Tema e Password in cima perché sono le
        // due scelte che qualcuno arriva qui a *fare*; Permessi scende
        // verso il fondo perché è uno stato da consultare, non un'azione,
        // e non richiede più attenzione delle altre sezioni solo perché è
        // di sistema — se manca qualcosa di bloccante, l'app lo dice già
        // al tap sull'otter (vedi PermissionExplainerDialog in
        // MainScreen.kt), non serve ripeterlo qui in prima posizione.
        // Permessi solo se ne manca uno, e allora in cima: quando è tutto a
        // posto la sezione era una card di sola lettura ("Fatto", "Fatto")
        // in mezzo alla pagina (rivista il 2026-12-10).
        val permissionsMissing = !accessibilityOk || !dndOk
        if (permissionsMissing) {
            SectionLabel(stringResource(R.string.settings_permissions_label), topPadding = 0.dp)
            // Prima delle impostazioni di sistema, l'informativa sull'accessibilità.
            val grantAccessibility = rememberAccessibilityDisclosure(onGrantAccessibility)
            PermissionStatusCard(
                accessibilityOk = accessibilityOk,
                dndOk = dndOk,
                onGrantAccessibility = grantAccessibility,
                onGrantDnd = onGrantDnd,
            )
        }
        SectionLabel(stringResource(R.string.settings_theme_label), topPadding = if (permissionsMissing) 32.dp else 0.dp)
        ThemeListCard(currentTheme = currentTheme, onPickTheme = onPickTheme)

        // Le opzioni della pausa divise per significato (review: erano sette
        // righe in una card sola). "Durante la pausa": com'è una pausa.
        // "In automatico": quello che Calm Otter fa da sola, senza toccare
        // l'otter. Prima ancora "Gestisci app consentite" e "Uscita senza
        // password" stavano sotto Password, e Pause programmate era una
        // sezione da una riga che ripeteva il titolo.
        SectionLabel(stringResource(R.string.settings_pause_label))
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.06f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                SettingsActionRow(
                    label = stringResource(R.string.manage_allowed_apps),
                    onClick = { showManageAppsDialog = true },
                    icon = { RowIcon(Icons.AutoMirrored.Filled.List) },
                )
                RowDivider()
                // Uscita lenta (specs/slow-exit/): si cambia solo dopo la
                // password. Valore corto ("10 min", non "Dopo 10 min"): con
                // l'etichetta lunga andava su due righe.
                SettingsActionRow(
                    label = stringResource(if (hasPassword) R.string.settings_slow_exit_label else R.string.settings_slow_exit_label_solo),
                    value = if (slowExitEnabled) {
                        stringResource(R.string.settings_slow_exit_pill, slowExitWait)
                    } else {
                        stringResource(R.string.settings_slow_exit_off)
                    },
                    onClick = { showSlowExitPassword = true },
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.ic_hourglass),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                )
                if (nfcSupported) {
                    RowDivider()
                    // Chiave NFC (specs/nfc-key/): dietro la password, come l'uscita lenta.
                    SettingsActionRow(
                        label = stringResource(R.string.settings_nfc_key_label),
                        value = stringResource(if (hasNfcKey) R.string.settings_nfc_key_set else R.string.settings_nfc_key_none),
                        onClick = { showNfcKeyPassword = true },
                        icon = {
                            Icon(
                                painter = painterResource(R.drawable.ic_nfc_key),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                    )
                }
                RowDivider()
                SettingsActionRow(
                    label = stringResource(R.string.relax_sound_label),
                    value = stringResource(generalSound.labelRes),
                    onClick = { showSoundDialog = true },
                    icon = { RowIcon(Icons.Default.PlayArrow) },
                )
                RowDivider()
                var bubbleOn by remember { mutableStateOf(BubbleSettings.isEnabled(context)) }
                SettingsSwitchRow(
                    icon = { RowIcon(R.drawable.ic_bubble_layers) },
                    label = stringResource(R.string.bubble_toggle_label),
                    subtitle = stringResource(R.string.bubble_toggle_hint),
                    checked = bubbleOn,
                    onCheckedChange = {
                        bubbleOn = it
                        BubbleSettings.setEnabled(context, it)
                    },
                )
                RowDivider()
                SettingsSwitchRow(
                    icon = { RowIcon(R.drawable.ic_quote) },
                    label = stringResource(R.string.phrases_toggle_label),
                    checked = phrasesEnabled,
                    onCheckedChange = { checked ->
                        phrasesEnabled = checked
                        phraseManager.setEnabled(checked)
                    },
                )
            }
        }

        SectionLabel(stringResource(R.string.settings_auto_label))
        val enabledSchedules = remember(resumeSignal) {
            ScheduleManager.getInstance(context).all().filter { it.enabled }
        }
        val activeSchedules = enabledSchedules.count { it.kind == PauseKind.CUSTOM }
        val activeSleep = enabledSchedules.size - activeSchedules
        // La nota della domenica sera (specs/weekly-summary/): niente
        // password, è solo una notifica. Se le notifiche dell'app sono
        // spente lo dice, senza chiedere il permesso solo per questo.
        var weeklyNote by remember { mutableStateOf(WeeklySummary.isEnabled(context)) }
        // Il fumetto del giorno sopra l'otter (specs/otter-daily-hint/).
        var dailyHint by remember { mutableStateOf(OtterHint.isDailyEnabled(context)) }
        val notificationsOn = remember(resumeSignal) { WeeklySummary.notificationsAllowed(context) }
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.06f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                // Sonno e risveglio (specs/sleep-pauses/): una riga sua, in
                // cima. Dentro "Pause programmate" non si trovava.
                SettingsActionRow(
                    label = stringResource(R.string.sleep_section_label),
                    value = if (activeSleep == 0) {
                        stringResource(R.string.sleep_settings_off)
                    } else {
                        pluralStringResource(R.plurals.settings_schedule_count, activeSleep, activeSleep)
                    },
                    onClick = onSleepPauses,
                    icon = { RowIcon(R.drawable.ic_moon) },
                )
                RowDivider()
                SettingsActionRow(
                    label = stringResource(R.string.settings_schedule_label),
                    value = if (activeSchedules == 0) {
                        stringResource(R.string.settings_schedule_none)
                    } else {
                        pluralStringResource(R.plurals.settings_schedule_count, activeSchedules, activeSchedules)
                    },
                    onClick = onScheduledPauses,
                    icon = { RowIcon(Icons.Default.DateRange) },
                )
                RowDivider()
                // Pausa dopo un uso lungo (specs/usage-pause/). Valore corto,
                // come l'uscita lenta: "Dopo 45 min" sta su una riga.
                val usageRule = remember(resumeSignal) { UsagePauseManager.getInstance(context).rule() }
                SettingsActionRow(
                    label = stringResource(R.string.usage_pause_title),
                    value = if (usageRule.enabled) {
                        stringResource(R.string.usage_pause_settings_value, durationWords(LocalContext.current, usageRule.afterMinutes))
                    } else {
                        stringResource(R.string.settings_slow_exit_off)
                    },
                    onClick = onUsagePause,
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.ic_phone_time),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                )
                RowDivider()
                // Un respiro prima (specs/breath-before/): quante app, o "No".
                val breathRule = remember(resumeSignal) { BreathBeforeManager.getInstance(context).rule() }
                SettingsActionRow(
                    label = stringResource(R.string.breath_before_title),
                    value = if (breathRule.enabled) {
                        pluralStringResource(R.plurals.breath_before_settings_value, breathRule.packages.size, breathRule.packages.size)
                    } else {
                        stringResource(R.string.settings_slow_exit_off)
                    },
                    onClick = onBreathBefore,
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.ic_breath),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                )
            }
        }

        SectionLabel(stringResource(R.string.settings_password_label))
        PasswordCard(partnerName = partnerName, hasPassword = hasPassword, onChangePassword = onChangePassword)

        // Promemoria a parte (rivista il 2026-12-10): "In automatico" resta
        // con quello che avvia una pausa o un respiro; questi due sono solo
        // messaggi della lontra.
        SectionLabel(stringResource(R.string.settings_reminders_label))
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.06f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                SettingsSwitchRow(
                    icon = { RowIcon(Icons.Default.Notifications) },
                    label = stringResource(R.string.weekly_note_toggle_label),
                    subtitle = if (notificationsOn) null else stringResource(R.string.weekly_note_notifications_off),
                    checked = weeklyNote,
                    onCheckedChange = {
                        weeklyNote = it
                        WeeklySummary.setEnabled(context, it)
                    },
                )
                // Acceso ma muto: un bottone suo, perché la riga sopra è già tutta interruttore.
                if (weeklyNote && !notificationsOn) {
                    TextButton(
                        onClick = {
                            context.startActivity(
                                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                            )
                        },
                        modifier = Modifier.padding(start = 36.dp, bottom = 4.dp),
                    ) { Text(stringResource(R.string.weekly_note_turn_on_notifications)) }
                }
                RowDivider()
                SettingsSwitchRow(
                    icon = { RowIcon(R.drawable.ic_speech) },
                    label = stringResource(R.string.otter_daily_hint_toggle_label),
                    checked = dailyHint,
                    onCheckedChange = {
                        dailyHint = it
                        OtterHint.setDailyEnabled(context, it)
                    },
                )
            }
        }

        // Voto, inviti, codice, segnalazioni e versione: una pagina a parte
        // (InfoActivity), una riga qui (rivista il 2026-12-10).
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.06f),
            modifier = Modifier.fillMaxWidth().padding(top = 32.dp),
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                SettingsActionRow(
                    label = stringResource(R.string.settings_info_title),
                    onClick = onInfo,
                    icon = { RowIcon(Icons.Default.Info) },
                )
            }
        }
    }

    if (showNfcKeyPassword) {
        PasswordVerifyDialog(
            passwordManager = passwordManager,
            title = stringResource(R.string.settings_nfc_key_label),
            confirmLabel = stringResource(R.string.confirm),
            onDismiss = { showNfcKeyPassword = false },
            onVerified = { showNfcKeyDialog = true },
        )
    }
    if (showNfcKeyDialog) {
        NfcKeyDialog(
            nfcKey = nfcKeyManager,
            onDismiss = { showNfcKeyDialog = false },
            onChanged = { hasNfcKey = nfcKeyManager.hasKey() },
        )
    }
    if (showSlowExitPassword) {
        PasswordVerifyDialog(
            passwordManager = passwordManager,
            title = stringResource(if (hasPassword) R.string.settings_slow_exit_label else R.string.settings_slow_exit_label_solo),
            confirmLabel = stringResource(R.string.confirm),
            onDismiss = { showSlowExitPassword = false },
            onVerified = { showSlowExitChoice = true },
        )
    }
    if (showSlowExitChoice) {
        // null = spenta; altrimenti i minuti di attesa.
        val options = (if (slowExitManager.canBeTurnedOff()) listOf<Int?>(null) else emptyList()) + SlowExitManager.WAIT_OPTIONS
        val current: Int? = if (slowExitEnabled) slowExitWait else null
        AlertDialog(
            onDismissRequest = { showSlowExitChoice = false },
            title = { Text(stringResource(if (hasPassword) R.string.settings_slow_exit_label else R.string.settings_slow_exit_label_solo)) },
            text = {
                Column {
                    Text(
                        text = stringResource(if (hasPassword) R.string.settings_slow_exit_dialog_body else R.string.settings_slow_exit_dialog_body_solo),
                        modifier = Modifier.padding(bottom = 12.dp),
                    )
                    // Pillole come le durate in Home e le scelte delle pause
                    // programmate: prima era una lista di radio, l'unica
                    // scelta fra pochi valori fatta così nell'app.
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        options.forEach { option ->
                            CalmPill(
                                label = if (option == null) {
                                    stringResource(R.string.settings_slow_exit_off)
                                } else {
                                    stringResource(R.string.settings_slow_exit_pill, option)
                                },
                                selected = option == current,
                                // Piccola, come le scelte dentro gli altri
                                // dialoghi: le quattro stanno su una riga.
                                size = CalmPillSize.Small,
                                onClick = {
                                    slowExitEnabled = option != null
                                    if (option != null) slowExitWait = option
                                    slowExitManager.update(enabled = option != null, waitMinutes = option ?: slowExitWait)
                                    showSlowExitChoice = false
                                },
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSlowExitChoice = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }

    if (showSoundDialog) {
        val preview = rememberSoundPreview()
        AlertDialog(
            onDismissRequest = { showSoundDialog = false },
            title = { Text(stringResource(R.string.relax_sound_label)) },
            text = {
                Column {
                    Text(
                        text = stringResource(R.string.relax_sound_dialog_body),
                        modifier = Modifier.padding(bottom = 12.dp),
                    )
                    SoundPicker(
                        selected = generalSound,
                        allowDefault = false,
                        showLabel = false,
                        onChange = { picked ->
                            if (picked != null) {
                                generalSound = picked
                                allowedAppsManager.setGeneralSound(picked)
                            }
                        },
                        onPreview = preview,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showSoundDialog = false }) {
                    Text(stringResource(R.string.close))
                }
            },
        )
    }

    if (showManageAppsDialog) {
        PasswordVerifyDialog(
            passwordManager = passwordManager,
            title = stringResource(R.string.manage_allowed_apps),
            message = stringResource(R.string.manage_allowed_apps_password_prompt),
            confirmLabel = stringResource(R.string.confirm),
            onDismiss = { showManageAppsDialog = false },
            onVerified = onManageAppsVerified,
        )
    }
}

/** Etichetta di sezione uniforme — stesso stile per tutte le card sotto. */
@Composable
internal fun SectionLabel(text: String, topPadding: Dp = 32.dp) {
    // Maiuscolo spaziato e tenue (redesign): con sei sezioni l'occhio deve
    // poterle saltare, e un'etichetta della stessa forza del contenuto
    // costringe a leggerle tutte per capire dove si è.
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        letterSpacing = 0.12.em,
        color = MaterialTheme.colorScheme.muted(0.55f),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = topPadding, bottom = 8.dp)
            // Intestazione per TalkBack: si salta di sezione in sezione.
            .semantics { heading() }
    )
}

/**
 * Icona di riga, dentro la sua pastiglia tonda tinta: lo stesso contenitore
 * delle pastiglie di azione della pausa, così l'app ha una sola forma per
 * "cosa si tocca".
 */
@Composable
internal fun SettingsRowIcon(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)),
        contentAlignment = Alignment.Center,
        content = { content() },
    )
    Spacer(modifier = Modifier.width(12.dp))
}

/**
 * Colori del componente Switch di M3 ristretti agli 8 ruoli personalizzati
 * per palette in CalmOtterTheme.kt (primary/onPrimary/onSurface):
 * SwitchDefaults.colors() di default userebbe surfaceVariant per la track
 * non selezionata, un ruolo NON personalizzato che resta fisso sul
 * viola-grigio di base di Material3 a prescindere dalla palette scelta —
 * la stessa "trappola" già documentata per i mark dell'otter (vedi
 * CLAUDE.md e specs/mascot-marks/design.md).
 */
@Composable
internal fun settingsSwitchColors(): SwitchColors = SwitchDefaults.colors(
    checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
    checkedTrackColor = MaterialTheme.colorScheme.primary,
    checkedBorderColor = MaterialTheme.colorScheme.primary,
    uncheckedThumbColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
    uncheckedTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
    uncheckedBorderColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
)

@Composable
private fun PasswordCard(
    partnerName: String?,
    hasPassword: Boolean,
    onChangePassword: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.06f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            SettingsActionRow(
                label = stringResource(if (hasPassword) R.string.change_password else R.string.add_password),
                // Chi ha scelto la password, come valore della riga invece
                // che come riga a sé senza icona.
                value = if (!hasPassword) {
                    stringResource(R.string.settings_password_none)
                } else {
                    partnerName?.takeIf { it.isNotEmpty() }?.let {
                        stringResource(R.string.settings_password_set_by, it)
                    }
                },
                onClick = onChangePassword,
                icon = { RowIcon(Icons.Default.Lock) },
            )
        }
    }
}


@Composable
private fun RowDivider() = HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))

/** Riga con interruttore, stessa forma di [SettingsActionRow]; [subtitle] facoltativo sotto l'etichetta. */
@Composable
private fun SettingsSwitchRow(
    icon: @Composable () -> Unit,
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // Tutta la riga è l'interruttore: TalkBack la legge una volta
            // sola, con nome e stato ("Mostra le frasi, attivato").
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingsRowIcon { icon() }
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(label, color = MaterialTheme.colorScheme.onSurface)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.muted(0.6f),
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = settingsSwitchColors(),
            // Senza azione propria perderebbe i 48dp e la riga si accorcerebbe.
            modifier = Modifier.minimumInteractiveComponentSize(),
        )
    }
}

/** Riga d'azione interna all'app (non un link esterno, vedi [InfoLinkRow]): stesso layout, freccia semplice invece della freccia diagonale. */
@Composable
internal fun SettingsActionRow(
    label: String,
    onClick: () -> Unit,
    value: String? = null,
    icon: @Composable () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingsRowIcon { icon() }
        Text(
            text = label,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        if (value != null) {
            Text(
                text = value,
                color = MaterialTheme.colorScheme.muted(0.6f),
                modifier = Modifier.padding(start = 12.dp, end = 10.dp),
            )
        }
        Text(
            text = "›",
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}

/** Card neutra a bassa opacità, come le altre sezioni, con le righe di Info. */
@Composable
internal fun InfoCard(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.06f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp)) { content() }
    }
}

@Composable
internal fun InfoDivider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
}

/** Un link del piè di pagina: testo piccolo e pieno, colore primario, 48dp da toccare. */
@Composable
internal fun FooterLink(text: String, onClick: () -> Unit) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(role = Role.Button, onClick = onClick)
            .minimumInteractiveComponentSize()
            .padding(horizontal = 8.dp),
    )
}

/**
 * Una voce di Info: titolo, sottotitolo tenue e, se apre il browser, la
 * freccia ↗ (come l'icona "apri fuori" di Caravella). Senza freccia quando
 * resta nell'app (il menu di condivisione).
 */
@Composable
internal fun InfoLinkRow(label: String, subtitle: String, onClick: () -> Unit, external: Boolean = true) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, color = MaterialTheme.colorScheme.onSurface)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.muted(0.6f),
            )
        }
        if (external) {
            Text(
                text = "↗",
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 12.dp).clearAndSetSemantics {},
            )
        }
    }
}
