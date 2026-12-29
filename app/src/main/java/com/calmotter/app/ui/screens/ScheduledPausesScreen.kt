package com.calmotter.app.ui.screens

import android.text.format.DateFormat
import com.calmotter.app.clockTime
import androidx.annotation.StringRes
import com.calmotter.app.durationWords
import androidx.compose.ui.platform.LocalContext
import androidx.annotation.DrawableRes
import com.calmotter.app.ui.theme.muted
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerColors
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.TimePickerDialogDefaults
import androidx.compose.material3.TimePickerDisplayMode
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TimeInputColors
import androidx.compose.material3.TimeInputDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calmotter.app.AllowedAppsProfile
import com.calmotter.app.DEFAULT_SESSION_DURATION_MINUTES
import com.calmotter.app.R
import com.calmotter.app.SESSION_DURATION_OPTIONS
import com.calmotter.app.PauseKind
import com.calmotter.app.ScheduledPause
import com.calmotter.app.defaultSleepPause
import com.calmotter.app.followsAlarm
import com.calmotter.app.durationPillLabel
import com.calmotter.app.surpriseWindowFrom
import com.calmotter.app.ui.mascot.OtterZenMark
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

private const val ALL_DAYS = 0b1111111
private const val WEEKDAYS = 0b0011111
private const val WEEKEND = 0b1100000

/** La pausa che "Aggiungi" propone: feriali alle 21, durata predefinita. */
fun newScheduledPause(): ScheduledPause = ScheduledPause(
    id = 0,
    days = WEEKDAYS,
    startMinuteOfDay = 21 * 60,
    durationMinutes = DEFAULT_SESSION_DURATION_MINUTES,
)

/**
 * Le pause programmate (specs/scheduled-pauses/): l'elenco, con un
 * interruttore per ciascuna, e "Aggiungi". Toccare una pausa apre
 * [ScheduleEditorScreen]. Le regole sulla password (cosa allenta il patto)
 * non stanno qui: la schermata segnala la modifica e l'Activity decide se
 * chiederla.
 */
@Composable
fun ScheduledPausesScreen(
    schedules: List<ScheduledPause>,
    onToggle: (ScheduledPause) -> Unit,
    onEdit: (ScheduledPause) -> Unit,
    // Permesso "Sveglie e promemoria": senza, le pause partono con qualche
    // minuto di ritardo e senza notifica finché non si apre l'app (vedi
    // ScheduleAlarms). Mai obbligatorio: un invito, solo se c'è una pausa.
    exactAlarmsAllowed: Boolean = true,
    onAllowExactAlarms: () -> Unit = {},
) {
    val locale = LocalConfiguration.current.locales[0]
    val custom = schedules.filter { it.kind == PauseKind.CUSTOM }

    // "Aggiungi" fisso in fondo (regola della CTA), l'elenco scorre sopra.
    // Introduzione di una riga: la regola della protezione la spiega la
    // pagina di modifica, accanto all'interruttore (review UI: erano cinque
    // righe prima di qualunque pausa).
    Column(modifier = Modifier.fillMaxSize().safeDrawingPadding().pageWidth()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = PageMargin, vertical = 16.dp),
        ) {
            Text(
                text = stringResource(R.string.schedule_intro),
                color = MaterialTheme.colorScheme.muted(0.75f),
                modifier = Modifier.padding(bottom = 16.dp),
            )
            if (custom.isNotEmpty() && !exactAlarmsAllowed) ExactAlarmsNotice(onAllowExactAlarms)
            if (custom.isEmpty()) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
                ) {
                    OtterZenMark(markSize = 96.dp)
                    Text(
                        text = stringResource(R.string.schedule_empty),
                        color = MaterialTheme.colorScheme.muted(0.65f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
            }
            custom.forEach { schedule ->
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.06f),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clickable { onEdit(schedule) }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = startLabel(schedule) + " · " + durationWords(LocalContext.current, schedule.durationMinutes),
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                if (schedule.locked) {
                                    Icon(
                                        Icons.Filled.Lock,
                                        contentDescription = stringResource(R.string.schedule_locked_label),
                                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                                        modifier = Modifier.padding(start = 8.dp).size(16.dp),
                                    )
                                }
                            }
                            Text(
                                text = if (schedule.isSurprise) {
                                    daysLabel(schedule.days, locale) + " · " + stringResource(R.string.schedule_surprise_tag)
                                } else {
                                    daysLabel(schedule.days, locale)
                                },
                                color = MaterialTheme.colorScheme.muted(0.75f),
                            )
                        }
                        // Fuori dalla riga (che apre l'editor), quindi con un
                        // nome suo: da solo TalkBack diceva "Attivato" e basta.
                        val switchLabel = startLabel(schedule) + ", " + daysLabel(schedule.days, locale)
                        Switch(
                            checked = schedule.enabled,
                            onCheckedChange = { onToggle(schedule.copy(enabled = it)) },
                            colors = settingsSwitchColors(),
                            modifier = Modifier.semantics { contentDescription = switchLabel },
                        )
                    }
                }
            }
        }
        Button(
            contentPadding = CtaPadding,
            onClick = { onEdit(newScheduledPause()) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PageMargin, vertical = 16.dp)
                .heightIn(min = 52.dp),
        ) {
            Text(stringResource(R.string.schedule_add))
        }
    }
}

/**
 * "Sonno e risveglio" (specs/sleep-pauses/): le due pause fisse, con luna e
 * sole. Niente "Aggiungi": ce n'è una per tipo. Toccarne una apre
 * [ScheduleEditorScreen].
 */
@Composable
fun SleepPausesScreen(
    schedules: List<ScheduledPause>,
    onToggle: (ScheduledPause) -> Unit,
    onEdit: (ScheduledPause) -> Unit,
    exactAlarmsAllowed: Boolean = true,
    onAllowExactAlarms: () -> Unit = {},
    // La prossima sveglia, se la si vede: "Al risveglio" la segue.
    clockAlarm: Long? = null,
) {
    val locale = LocalConfiguration.current.locales[0]
    val pauses = listOf(PauseKind.BEDTIME, PauseKind.WAKE).map { kind ->
        schedules.firstOrNull { it.kind == kind } ?: defaultSleepPause(kind)
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .pageWidth()
            .padding(horizontal = PageMargin, vertical = 16.dp),
    ) {
        Text(
            text = stringResource(R.string.sleep_intro),
            color = MaterialTheme.colorScheme.muted(0.75f),
            modifier = Modifier.padding(bottom = 16.dp),
        )
        if (pauses.any { it.enabled } && !exactAlarmsAllowed) ExactAlarmsNotice(onAllowExactAlarms)
        EditorCard {
            Column {
                pauses.forEachIndexed { index, pause ->
                    if (index > 0) CardDivider()
                    SleepPauseRow(
                        pause = pause,
                        clockAlarm = clockAlarm,
                        locale = locale,
                        onToggle = { onToggle(pause.copy(enabled = it)) },
                        onEdit = { onEdit(pause) },
                    )
                }
            }
        }
    }
}

/** Invito a concedere "Sveglie e promemoria", in cima alle due pagine e nel foglio delle onde. */
@Composable
internal fun ExactAlarmsNotice(
    onAllow: () -> Unit,
    modifier: Modifier = Modifier.padding(bottom = 16.dp),
    @StringRes text: Int = R.string.schedule_exact_notice,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.06f),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringResource(text),
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
            )
            TextButton(
                onClick = onAllow,
                modifier = Modifier.offset(x = (-12).dp),
            ) {
                Text(stringResource(R.string.schedule_exact_action))
            }
        }
    }
}

/** Una delle due pause di "Sonno e risveglio": icona, nome, quando parte, interruttore. */
@Composable
private fun SleepPauseRow(
    pause: ScheduledPause,
    clockAlarm: Long?,
    locale: Locale,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
) {
    val wake = pause.kind == PauseKind.WAKE
    val title = stringResource(if (wake) R.string.sleep_wake_title else R.string.sleep_bedtime_title)
    val duration = durationWords(LocalContext.current, pause.durationMinutes)
    val followed = clockAlarm?.takeIf { wake && followsAlarm(pause, it) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.clickable(onClick = onEdit).padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        SettingsRowIcon { RowIcon(if (wake) R.drawable.ic_wake else R.drawable.ic_moon) }
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                if (pause.locked) {
                    Icon(
                        Icons.Filled.Lock,
                        contentDescription = stringResource(R.string.schedule_locked_label),
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                        modifier = Modifier.padding(start = 8.dp).size(16.dp),
                    )
                }
            }
            Text(
                text = when {
                    followed != null -> stringResource(R.string.sleep_wake_after_alarm, clockTime(LocalContext.current, followed))
                    wake && !pause.locked -> stringResource(R.string.sleep_wake_no_alarm, timeLabel(pause.startMinuteOfDay))
                    else -> timeLabel(pause.startMinuteOfDay)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.muted(0.75f),
            )
            Text(
                text = daysLabel(pause.days, locale) + " · " + duration,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.muted(0.75f),
            )
        }
        Switch(
            checked = pause.enabled,
            onCheckedChange = onToggle,
            colors = settingsSwitchColors(),
            modifier = Modifier.semantics { contentDescription = title },
        )
    }
}

/**
 * Nuova pausa programmata o modifica di una esistente, a tutta pagina, sul
 * modello della sveglia di Android: in cima l'ora grande (apre il
 * TimePickerDialog di Material) con sotto il riepilogo in una riga, poi
 * giorni, durata e, se ce n'è più d'uno, il profilo. "Salva" sta fisso in
 * fondo, fuori dallo scroll (regola di design, vedi CLAUDE.md); "Elimina"
 * è il cestino nella barra in alto, gestito dall'Activity.
 *
 * Arrivata così dopo due tentativi: il quadrante dentro la pagina ne
 * riempiva metà, e TimeInput apriva la tastiera da solo e con "00" già
 * scritto trasformava "30" in "03". Tolte anche le scorciatoie Lun–Ven /
 * Sab–Dom / Ogni giorno: con i sette tondi erano una riga di pillole in più
 * per risparmiare un paio di tocchi.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleEditorScreen(
    original: ScheduledPause,
    profiles: List<AllowedAppsProfile>,
    onSave: (ScheduledPause) -> Unit,
    onSkipNext: () -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0]
    var days by rememberSaveable { mutableIntStateOf(original.days) }
    var duration by rememberSaveable { mutableIntStateOf(original.durationMinutes) }
    var profileId by rememberSaveable { mutableIntStateOf(original.profileId) }
    var minute by rememberSaveable { mutableIntStateOf(original.startMinuteOfDay) }
    // A sorpresa (specs/surprise-pauses/): si sceglie solo "non prima
    // delle" ([minute]); la fascia la calcola [surpriseWindowFrom], due ore
    // per partire. Vicino a mezzanotte l'inizio può scendere da solo.
    var surprise by rememberSaveable { mutableStateOf(original.isSurprise) }
    val window = surpriseWindowFrom(minute, duration)
    var pickingTime by rememberSaveable { mutableStateOf(false) }
    var locked by rememberSaveable { mutableStateOf(original.locked) }
    var pickingProfile by rememberSaveable { mutableStateOf(false) }
    val isNew = original.id == 0
    val wake = original.kind == PauseKind.WAKE
    val timeTitle = stringResource(
        when {
            surprise -> R.string.schedule_window_from_label
            wake && !locked -> R.string.sleep_wake_fallback_label
            else -> R.string.schedule_time_label
        }
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .pageWidth(),
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = PageMargin, vertical = 16.dp),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp),
            ) {
                // Al risveglio l'ora grande è solo la riserva: va detto,
                // altrimenti sembra l'ora in cui parte.
                if (wake && !locked) {
                    Text(
                        text = timeTitle,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.muted(0.7f),
                        modifier = Modifier.padding(bottom = 8.dp).clearAndSetSemantics {},
                    )
                }
                BigTime(
                    minute = if (surprise) window.first else minute,
                    description = timeTitle,
                    onClick = { pickingTime = true },
                )
                Text(
                    text = when {
                        days == 0 -> stringResource(R.string.schedule_pick_a_day)
                        // Due righe centrate: quando e quanto, poi la fascia
                        // in cui può partire (su una riga sola andava a capo).
                        surprise -> stringResource(R.string.schedule_summary_short, daysLabel(days, locale), durationWords(LocalContext.current, duration)) +
                            "\n" + stringResource(R.string.schedule_summary_surprise, timeLabel(window.first), timeLabel(window.second - duration))
                        else -> stringResource(R.string.schedule_summary_short, daysLabel(days, locale), durationWords(LocalContext.current, duration))
                    },
                    color = MaterialTheme.colorScheme.muted(0.65f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 10.dp),
                )
                if (wake) {
                    Text(
                        text = stringResource(if (locked) R.string.sleep_wake_locked_hint else R.string.sleep_wake_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.muted(0.65f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 10.dp).padding(horizontal = CenteredTextInset),
                    )
                }
            }

            // Due blocchi, come le card di Impostazioni: "quando" (giorni e
            // durata) e "come" (app consentite, protezione, salta la
            // prossima). Prima ogni campo aveva un aspetto suo — tondi,
            // pillole, un link, una card — e la pagina non stava insieme.
            EditorCard(modifier = Modifier.padding(top = 24.dp)) {
                Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                    FieldLabel(stringResource(R.string.schedule_days_label), topPadding = 16.dp)
                    DayCircles(days = days, locale = locale, onChange = { days = it })
                    Spacer(Modifier.height(16.dp))
                    CardDivider()
                    DurationStepper(duration = duration, onChange = { duration = it })
                    // Sonno e risveglio hanno già il loro momento: niente sorpresa.
                    if (original.kind == PauseKind.CUSTOM) {
                        CardDivider()
                        // A sorpresa (specs/surprise-pauses/): un interruttore
                        // come "Protetta da password", non due pillole in cima
                        // (scartate nella review: pesavano più dell'ora stessa).
                        // Acceso, in cima l'ora diventa una fascia.
                        val toggleSurprise = { on: Boolean -> surprise = on }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .toggleable(value = surprise, role = Role.Switch, onValueChange = toggleSurprise)
                                .padding(vertical = 14.dp),
                        ) {
                            SettingsRowIcon {
                                Icon(
                                    painter = painterResource(R.drawable.ic_surprise),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(stringResource(R.string.schedule_surprise_label), color = MaterialTheme.colorScheme.onSurface)
                                Text(
                                    text = stringResource(R.string.schedule_surprise_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.muted(0.65f),
                                )
                            }
                            Switch(
                checked = surprise,
                onCheckedChange = null,
                colors = settingsSwitchColors(),
                // Senza azione propria perderebbe i 48dp e la riga si accorcerebbe.
                modifier = Modifier.minimumInteractiveComponentSize(),
            )
                        }
                    }
                }
            }

            EditorCard(modifier = Modifier.padding(top = 16.dp)) {
                Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                    // Il profilo con lo stesso dialogo della Home; la riga
                    // c'è solo con più di un profilo, come in Home.
                    if (profiles.size > 1) {
                        SettingsActionRow(
                            label = stringResource(R.string.schedule_profile_label),
                            value = profiles.firstOrNull { it.id == profileId }?.name,
                            onClick = { pickingProfile = true },
                            icon = { RowIcon(Icons.AutoMirrored.Filled.List) },
                        )
                        CardDivider()
                    }
                    // Spenta di default: la pausa è di chi l'ha messa. Accesa
                    // è un patto; la password la chiede l'Activity al
                    // salvataggio, non qui.
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(value = locked, role = Role.Switch, onValueChange = { locked = it })
                            .padding(vertical = 14.dp),
                    ) {
                        SettingsRowIcon { RowIcon(Icons.Filled.Lock) }
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(stringResource(R.string.schedule_locked_label), color = MaterialTheme.colorScheme.onSurface)
                            Text(
                                text = stringResource(R.string.schedule_locked_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.muted(0.65f),
                            )
                        }
                        Switch(
            checked = locked,
            onCheckedChange = null,
            colors = settingsSwitchColors(),
            // Senza azione propria perderebbe i 48dp e la riga si accorcerebbe.
            modifier = Modifier.minimumInteractiveComponentSize(),
        )
                    }
                    if (!isNew && original.enabled) {
                        CardDivider()
                        SettingsActionRow(
                            label = stringResource(R.string.schedule_skip_next),
                            onClick = onSkipNext,
                            icon = { RowIcon(Icons.Filled.DateRange) },
                        )
                    }
                }
            }
        }

        Button(
            contentPadding = CtaPadding,
            enabled = days != 0,
            onClick = {
                onSave(
                    original.copy(
                        days = days,
                        startMinuteOfDay = if (surprise) window.first else minute,
                        windowEndMinuteOfDay = if (surprise) window.second else -1,
                        durationMinutes = duration,
                        profileId = profileId,
                        enabled = if (isNew) true else original.enabled,
                        locked = locked,
                    )
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PageMargin, vertical = 16.dp)
                .heightIn(min = 52.dp),
        ) {
            Text(stringResource(R.string.allowed_profile_save))
        }
    }

    if (pickingProfile) {
        AllowedProfileDialog(
            profiles = profiles,
            selectedProfileId = profileId,
            onSelect = { profileId = it; pickingProfile = false },
            onDismiss = { pickingProfile = false },
        )
    }
    if (pickingTime) {
        TimeDialog(
            title = timeTitle,
            initialMinute = if (surprise) window.first else minute,
            onDismiss = { pickingTime = false },
            onConfirm = { minute = it; pickingTime = false },
        )
    }
}

/** L'ora grande in cima alla pagina, da toccare per cambiarla. */
@Composable
private fun BigTime(minute: Int, description: String, onClick: () -> Unit) {
    val time = timeLabel(minute)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f),
        modifier = Modifier.semantics { contentDescription = "$description $time" },
    ) {
        Text(
            text = time,
            maxLines = 1,
            // "11:30 PM" col testo grande non ci sta: si riduce invece di andare a capo.
            autoSize = TextAutoSize.StepBased(minFontSize = 24.sp, maxFontSize = 56.sp),
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 32.dp, vertical = 4.dp),
        )
    }
}

/** Etichetta di un campo della pagina: discreta, a sinistra, come un riferimento e non un titolo. */
@Composable
private fun FieldLabel(text: String, topPadding: Dp = 20.dp) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.muted(0.7f),
        modifier = Modifier.padding(top = topPadding, bottom = 10.dp),
    )
}

/** La card delle sezioni di Impostazioni, qui per i due blocchi della pagina. */
@Composable
internal fun EditorCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.06f),
        modifier = modifier.fillMaxWidth(),
        content = content,
    )
}

@Composable
internal fun CardDivider() = HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))

@Composable
internal fun RowIcon(icon: ImageVector) = Icon(
    imageVector = icon,
    contentDescription = null,
    tint = MaterialTheme.colorScheme.primary,
    modifier = Modifier.size(18.dp),
)

/** Come sopra, per le icone disegnate a mano in `res/drawable`. */
@Composable
internal fun RowIcon(@DrawableRes icon: Int) = Icon(
    painter = painterResource(icon),
    contentDescription = null,
    tint = MaterialTheme.colorScheme.primary,
    modifier = Modifier.size(18.dp),
)

/**
 * Il TimePickerDialog di Material: quadrante a 12 o 24 ore come il telefono, e in basso a sinistra
 * l'icona per scrivere l'ora con la tastiera.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(title: String, initialMinute: Int, onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    val state = rememberTimePickerState(
        initialHour = initialMinute / 60,
        initialMinute = initialMinute % 60,
        is24Hour = DateFormat.is24HourFormat(LocalContext.current),
    )
    var mode by remember { mutableStateOf(TimePickerDisplayMode.Picker) }
    TimePickerDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        confirmButton = {
            TextButton(onClick = { onConfirm(state.hour * 60 + state.minute) }) {
                Text(stringResource(R.string.allowed_profile_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) }
        },
        modeToggleButton = {
            TimePickerDialogDefaults.DisplayModeToggle(
                onDisplayModeChange = {
                    mode = if (mode == TimePickerDisplayMode.Picker) TimePickerDisplayMode.Input else TimePickerDisplayMode.Picker
                },
                displayMode = mode,
            )
        },
    ) {
        if (mode == TimePickerDisplayMode.Picker) {
            TimePicker(state = state, colors = calmTimePickerColors())
        } else {
            TimeInput(state = state, colors = calmTimeInputColors())
        }
    }
}

/**
 * I sette giorni come tondi su una riga intera, uno per giorno, con gli
 * stessi colori di [CalmPill]. Ognuno è un interruttore (si accende e si
 * spegne da solo) e si legge col nome intero del giorno.
 */
@Composable
private fun DayCircles(days: Int, locale: Locale, onChange: (Int) -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        DayOfWeek.entries.forEach { day ->
            val bit = 1 shl (day.value - 1)
            val selected = days and bit != 0
            val fullName = day.getDisplayName(TextStyle.FULL, locale)
            Surface(
                checked = selected,
                onCheckedChange = { onChange(days xor bit) },
                shape = CircleShape,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f),
                modifier = Modifier
                    .weight(1f)
                    .aspectRatio(1f)
                    .semantics { contentDescription = fullName },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = day.getDisplayName(TextStyle.SHORT, locale).trimEnd('.'),
                        maxLines = 1,
                        // Il tondo non può crescere (sette su una riga): col
                        // testo grande di sistema l'etichetta si riduce fino a
                        // starci invece di uscire dal bordo. Il nome intero
                        // per TalkBack resta nella contentDescription.
                        autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = 13.sp),
                        // Letto già col nome intero (sopra): "lunedì lun" no.
                        modifier = Modifier.clearAndSetSemantics {},
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.muted(0.65f),
                    )
                }
            }
        }
    }
}

/**
 * I colori di default di TimePicker e TimeInput vengono da ruoli che le palette non
 * personalizzano (primaryContainer, surfaceContainerHighest: vedi la nota
 * in CLAUDE.md), e sarebbero rimasti lilla-M3 su ogni palette. Qui sono
 * presi da primary/tertiary come il resto delle scelte dell'app.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun calmTimeInputColors(): TimeInputColors {
    val scheme = MaterialTheme.colorScheme
    return TimeInputDefaults.colors(
        timeTextFieldColors = TextFieldDefaults.colors(
            focusedContainerColor = scheme.primary.copy(alpha = 0.14f),
            unfocusedContainerColor = scheme.tertiary.copy(alpha = 0.55f),
            focusedTextColor = scheme.primary,
            unfocusedTextColor = scheme.onSurface,
            cursorColor = scheme.primary,
            focusedIndicatorColor = scheme.primary,
            unfocusedIndicatorColor = Color.Transparent,
            focusedSupportingTextColor = scheme.muted(0.6f),
            unfocusedSupportingTextColor = scheme.muted(0.6f),
        ),
        // Come nel quadrante, vedi [calmTimePickerColors].
        periodSelectorBorderColor = scheme.primary.copy(alpha = 0.3f),
        periodSelectorSelectedContainerColor = scheme.primary,
        periodSelectorSelectedContentColor = scheme.onPrimary,
        periodSelectorContainerColor = scheme.tertiary.copy(alpha = 0.55f),
        periodSelectorContentColor = scheme.onSurface,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun calmTimePickerColors(): TimePickerColors {
    val scheme = MaterialTheme.colorScheme
    return TimePickerDefaults.colors(
        clockDialColor = scheme.tertiary.copy(alpha = 0.55f),
        clockDialSelectedContentColor = scheme.onPrimary,
        clockDialContentColor = scheme.onSurface,
        selectorColor = scheme.primary,
        timeSelectorSelectedContainerColor = scheme.primary,
        timeSelectorSelectedContentColor = scheme.onPrimary,
        timeSelectorContainerColor = scheme.tertiary.copy(alpha = 0.55f),
        timeSelectorContentColor = scheme.onSurface,
        // AM/PM, con l'orologio a 12 ore: di suo usa il terziario di Material, viola.
        periodSelectorBorderColor = scheme.primary.copy(alpha = 0.3f),
        periodSelectorSelectedContainerColor = scheme.primary,
        periodSelectorSelectedContentColor = scheme.onPrimary,
        periodSelectorContainerColor = scheme.tertiary.copy(alpha = 0.55f),
        periodSelectorContentColor = scheme.onSurface,
    )
}

@Composable
private fun timeLabel(minuteOfDay: Int): String = clockTime(LocalContext.current, minuteOfDay)

/** "21:00", o per una pausa a sorpresa quando può partire, "14:00–16:00" (mai l'ora estratta). */
@Composable
private fun startLabel(schedule: ScheduledPause): String =
    if (schedule.isSurprise) timeLabel(schedule.startMinuteOfDay) + "–" + timeLabel(schedule.windowEndMinuteOfDay - schedule.durationMinutes)
    else timeLabel(schedule.startMinuteOfDay)

@Composable
private fun daysLabel(days: Int, locale: Locale): String = when (days) {
    ALL_DAYS -> stringResource(R.string.schedule_every_day)
    WEEKDAYS -> stringResource(R.string.schedule_weekdays)
    WEEKEND -> stringResource(R.string.schedule_weekend)
    else -> compactDays(days) { day ->
        day.getDisplayName(TextStyle.SHORT, locale).trimEnd('.').replaceFirstChar { it.titlecase(locale) }
    }
}

/**
 * I giorni scelti, con i tratti di tre o più giorni consecutivi compattati
 * in un intervallo: "Lun–Sab", "Lun–Mer, Ven", "Mar, Gio". Due giorni di
 * fila restano separati ("Sab, Dom" si legge meglio di "Sab–Dom" quando
 * non è la scorciatoia del weekend, che ha già la sua etichetta). La
 * settimana parte dal lunedì e non si richiude sulla domenica.
 */
internal fun compactDays(days: Int, name: (DayOfWeek) -> String): String {
    val chosen = DayOfWeek.entries.filter { days and (1 shl (it.value - 1)) != 0 }
    val runs = mutableListOf<MutableList<DayOfWeek>>()
    chosen.forEach { day ->
        val last = runs.lastOrNull()
        if (last != null && last.last().value + 1 == day.value) last += day else runs += mutableListOf(day)
    }
    return runs.joinToString(", ") { run ->
        if (run.size >= 3) "${name(run.first())}–${name(run.last())}" else run.joinToString(", ") { name(it) }
    }
}

/**
 * La durata come contatore in una riga della card: "–" e "+" scorrono le
 * stesse durate della Home ([SESSION_DURATION_OPTIONS]) e si spengono ai due
 * estremi. Prima era una riga di pillole che dentro la card scorreva e
 * restava tagliata sul bordo; la durata è anche il valore che si cambia più
 * spesso, e così si regola senza aprire nulla.
 */
@Composable
private fun DurationStepper(duration: Int, onChange: (Int) -> Unit) = OptionStepper(
    label = stringResource(R.string.schedule_duration_label),
    options = SESSION_DURATION_OPTIONS,
    value = duration,
    lessDescription = stringResource(R.string.schedule_duration_shorter),
    moreDescription = stringResource(R.string.schedule_duration_longer),
    onChange = onChange,
)

/**
 * Una riga con "–" / "+" che scorrono [options]: la durata qui, e le soglie
 * della pausa dopo un uso lungo. Un valore fuori elenco vale il primo.
 */
@Composable
internal fun OptionStepper(
    label: String,
    options: List<Int>,
    value: Int,
    lessDescription: String,
    moreDescription: String,
    onChange: (Int) -> Unit,
    // Il valore com'è scritto fra i due tasti: di solito una durata breve.
    valueLabel: @Composable (Int) -> String = { durationPillLabel(it) },
    icon: @Composable () -> Unit = {
        Icon(
            painter = painterResource(R.drawable.ic_hourglass),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
        )
    },
) {
    val index = options.indexOf(value).coerceAtLeast(0)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
    ) {
        SettingsRowIcon { icon() }
        Text(
            text = label,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        StepButton(
            plus = false,
            description = lessDescription,
            enabled = index > 0,
            onClick = { onChange(options[index - 1]) },
        )
        Text(
            text = valueLabel(options[index]),
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(76.dp),
        )
        StepButton(
            plus = true,
            description = moreDescription,
            enabled = index < options.lastIndex,
            onClick = { onChange(options[index + 1]) },
        )
    }
}

/**
 * Un tasto tondo del contatore, nella stessa pastiglia tinta delle icone di
 * riga. Segni disegnati e non caratteri: "+" e "–" del font stanno su
 * altezze diverse e i due tasti sembravano storti.
 */
@Composable
private fun StepButton(plus: Boolean, description: String, enabled: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primary.copy(alpha = if (enabled) 0.12f else 0.05f),
        modifier = Modifier.size(36.dp).semantics { contentDescription = description },
    ) {
        val tint = MaterialTheme.colorScheme.primary.copy(alpha = if (enabled) 1f else 0.35f)
        Box(contentAlignment = Alignment.Center) {
            if (plus) {
                Icon(Icons.Filled.Add, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            } else {
                Box(Modifier.size(width = 14.dp, height = 2.5.dp).background(tint, RoundedCornerShape(2.dp)))
            }
        }
    }
}
