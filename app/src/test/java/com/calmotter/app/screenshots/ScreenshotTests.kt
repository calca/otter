package com.calmotter.app.screenshots

import com.calmotter.app.useClock
import com.calmotter.app.ui.screens.AshoreScreen
import com.calmotter.app.ui.screens.HomeMode
import com.calmotter.app.ui.screens.WavePlanChooser
import com.calmotter.app.WaveManager
import com.calmotter.app.WavePlan
import com.calmotter.app.ui.screens.AshoreClock
import com.calmotter.app.ui.screens.WeekShareChooser
import com.calmotter.app.ui.screens.weekCardDataOf
import com.calmotter.app.ui.screens.WeekShareCard
import com.calmotter.app.ui.screens.WeekCardStyle
import com.calmotter.app.R
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.isDialog
import com.calmotter.app.ui.screens.EmergencyExitDialog
import com.calmotter.app.ui.screens.PasswordVerifyCard
import androidx.test.core.app.ApplicationProvider
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onNodeWithText
import com.calmotter.app.ui.screens.OnboardingScreen
import com.calmotter.app.AllowedAppsManager
import com.calmotter.app.AllowedAppsMode
import com.calmotter.app.AppTheme
import com.calmotter.app.CalmCountdown
import com.calmotter.app.EndReason
import com.calmotter.app.Mood
import com.calmotter.app.PasswordManager
import com.calmotter.app.PauseOrigin
import com.calmotter.app.ScheduleManager
import com.calmotter.app.OtterHint
import com.calmotter.app.PhraseManager
import com.calmotter.app.ScheduledPause
import com.calmotter.app.UsagePauseRule
import com.calmotter.app.SessionHistoryManager
import com.calmotter.app.SessionManager
import com.calmotter.app.SessionRecord
import com.calmotter.app.installFakeAndroidKeyStore
import com.calmotter.app.ui.screens.AllowedAppsScreen
import com.calmotter.app.ui.screens.ProfilesScreen
import com.calmotter.app.ui.screens.AppItem
import com.calmotter.app.ui.screens.BlockScreen
import com.calmotter.app.ui.screens.ClosingMomentScreen
import com.calmotter.app.ui.screens.HistoryScreen
import com.calmotter.app.ui.screens.HistoryTab
import com.calmotter.app.ui.screens.MainScreen
import com.calmotter.app.ui.screens.QuickTogetherReaderScreen
import com.calmotter.app.ui.screens.ScheduleEditorScreen
import com.calmotter.app.ui.screens.ScheduledPausesScreen
import com.calmotter.app.ui.screens.SleepPausesScreen
import com.calmotter.app.ui.screens.UsagePauseScreen
import com.calmotter.app.ui.screens.BreathBeforeScreen
import com.calmotter.app.ui.screens.BreathBeforeSettingsScreen
import com.calmotter.app.BreathAllowance
import com.calmotter.app.BreathOutcome
import com.calmotter.app.BreathRecord
import com.calmotter.app.BreathBeforeRule
import com.calmotter.app.ui.screens.InfoScreen
import com.calmotter.app.ui.screens.SettingsScreen
import com.calmotter.app.ui.theme.CalmOtterTheme
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.random.Random

/**
 * Lo sfondo della finestra. Nell'app lo dà il tema XML dell'Activity (overlay
 * della palette, vedi values/themes.xml) e le schermate ci disegnano sopra
 * veli traslucidi; l'Activity vuota dei test ha la finestra bianca di
 * default, che in modalità scura si vedeva attraverso. Qui la si ridipinge
 * con lo stesso colore della palette.
 */
@Composable
internal fun WindowBackground(content: @Composable () -> Unit) {
    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { content() }
}

/** Telefono di riferimento: 411x891 dp a densità hdpi (immagini leggere da tenere nel repo). */
private const val PHONE = "w411dp-h891dp-hdpi"

/** "Adesso" fisso per le schermate che dipendono dal giorno: giovedì 1 ottobre 2026, 18:00. */
private val NOW: Long = LocalDateTime.of(2026, 10, 1, 18, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

private fun at(day: Int, month: Int, hour: Int): Long =
    LocalDateTime.of(2026, month, day, hour, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

/**
 * Home e schermata di blocco: le due schermate che tutti vedono sempre, in
 * ogni palette e in chiaro e scuro. È qui che sono passate le regressioni
 * visive più frequenti (CTA troppo brillanti in scuro, bottone Sblocca
 * invisibile, pillola di durata invisibile).
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = PHONE)
class PaletteScreenshotTest(private val theme: AppTheme, private val night: Boolean) {

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}-{1}")
        fun params(): List<Array<Any>> =
            AppTheme.entries.flatMap { listOf(arrayOf<Any>(it, false), arrayOf<Any>(it, true)) }
    }

    @get:Rule val compose = createComposeRule()
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val name get() = "${theme.key}-${if (night) "dark" else "light"}"

    @Before
    fun setUp() {
        installFakeAndroidKeyStore()
        useClock(ApplicationProvider.getApplicationContext(), 24)
        // Con una password, come quasi sempre: senza (onboarding "Solo io")
        // sblocco e Impostazioni cambiano aspetto.
        PasswordManager.getInstance(ApplicationProvider.getApplicationContext()).setPassword("1234")
        if (night) RuntimeEnvironment.setQualifiers("+night")
        CalmCountdown.random = Random(1)
        // Fermo: le animazioni infinite (stagno, otter che galleggia) non
        // lascerebbero mai la schermata "ferma" per la cattura.
        compose.mainClock.autoAdvance = false
    }

    private fun capture(screen: String, content: @Composable () -> Unit) {
        compose.setContent { CalmOtterTheme(appTheme = theme) { WindowBackground(content) } }
        compose.mainClock.advanceTimeBy(1_000)
        Screenshots.assertMatches(compose.onRoot(), "$screen-$name")
    }

    @Test
    fun home() = capture("home") {
        MainScreen(
            resumeSignal = 0,
            sessionManager = SessionManager.getInstance(context),
            sessionHistoryManager = SessionHistoryManager.getInstance(context),
            isAccessibilityServiceEnabled = { true },
            isDndAccessGranted = { true },
            onGrantAccessibility = {},
            onGrantDnd = {},
            onHistory = {},
            onSettings = {},
            hasNfc = true,
            selectedDurationMinutes = 60,
            onSelectDuration = {},
            showPermissionDialog = false,
            onDismissPermissionDialog = {},
        )
    }

    @Test
    fun block() {
        SessionManager.getInstance(context).startSession(60)
        capture("block") {
            BlockScreen(
                sessionManager = SessionManager.getInstance(context),
                passwordManager = PasswordManager.getInstance(context),
                phraseText = "“Look out the window. The world is still there.”",
                onExpiredImmediately = {},
                onExpiredNaturally = {},
                onUnlocked = {},
            )
        }
    }
}

/** Le altre schermate principali, in Salvia chiaro e scuro. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = PHONE)
class ScreenScreenshotTest(private val night: Boolean) {

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "night={0}")
        fun params(): List<Array<Any>> = listOf(arrayOf<Any>(false), arrayOf<Any>(true))
    }

    @get:Rule val compose = createComposeRule()
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val mode get() = if (night) "dark" else "light"

    @Before
    fun setUp() {
        installFakeAndroidKeyStore()
        useClock(ApplicationProvider.getApplicationContext(), 24)
        // Con una password, come quasi sempre: senza (onboarding "Solo io")
        // sblocco e Impostazioni cambiano aspetto.
        PasswordManager.getInstance(ApplicationProvider.getApplicationContext()).setPassword("1234")
        if (night) RuntimeEnvironment.setQualifiers("+night")
        // La frase del tempo rimasto è a caso: fissata, come sopra.
        CalmCountdown.random = Random(1)
        compose.mainClock.autoAdvance = false
    }

    private fun capture(screen: String, content: @Composable () -> Unit) {
        compose.setContent { CalmOtterTheme(appTheme = AppTheme.SAGE) { WindowBackground(content) } }
        compose.mainClock.advanceTimeBy(1_000)
        Screenshots.assertMatches(compose.onRoot(), "$screen-sage-$mode")
    }

    private val history = listOf(
        SessionRecord(startTimeMs = at(1, 10, 9), plannedMinutes = 60, effectiveMinutes = 60, completedNaturally = true,
            isGroupSession = true, companions = "Marta", activityId = 16, mood = Mood.CALM, note = "letto al parco",
            endReason = EndReason.NATURAL),
        SessionRecord(startTimeMs = at(30, 9, 21), plannedMinutes = 45, effectiveMinutes = 45, completedNaturally = true,
            endReason = EndReason.NATURAL),
        SessionRecord(startTimeMs = at(29, 9, 18), plannedMinutes = 60, effectiveMinutes = 12, completedNaturally = false,
            endReason = EndReason.SLOW_EXIT),
        SessionRecord(startTimeMs = at(28, 9, 20), plannedMinutes = 90, effectiveMinutes = 90, completedNaturally = true,
            isGroupSession = true, companions = "Marta\nLuca", activityId = 10, endReason = EndReason.NATURAL),
        SessionRecord(startTimeMs = at(27, 9, 10), plannedMinutes = 30, effectiveMinutes = 30, completedNaturally = true,
            endReason = EndReason.NATURAL),
    )

    /**
     * Il dialogo di sblocco della pausa, con le altre strade: uscita lenta ed
     * emergenza. Il contenuto senza la finestra (vedi [PasswordVerifyCard]).
     */
    @Test
    fun unlockDialog() = capture("unlock-dialog") {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            PasswordVerifyCard(
                passwordManager = PasswordManager.getInstance(context),
                title = "Unlock",
                confirmLabel = "Unlock",
                onDismiss = {},
                onVerified = {},
                message = null,
                onSlowExit = {},
                slowExitMinutes = 10,
                onEmergency = {},
            )
        }
    }

    /** Con un sassolino associato: il dialogo lo ricorda (specs/nfc-key/). */
    @Test
    fun unlockDialogPebble() = capture("unlock-dialog-pebble") {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            PasswordVerifyCard(
                passwordManager = PasswordManager.getInstance(context),
                title = "Unlock",
                confirmLabel = "Unlock",
                onDismiss = {},
                onVerified = {},
                message = null,
                onSlowExit = {},
                slowExitMinutes = 10,
                onEmergency = {},
                pebble = true,
            )
        }
    }

    /** Lo stesso dialogo senza password (onboarding "Solo io"): solo le strade per uscire. */
    @Test
    fun unlockDialogSolo() {
        PasswordManager.getInstance(context).chooseSolo()
        capture("unlock-dialog-solo") {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                PasswordVerifyCard(
                    passwordManager = PasswordManager.getInstance(context),
                    title = "Leave early",
                    confirmLabel = "Unlock",
                    onDismiss = {},
                    onVerified = {},
                    message = null,
                    onSlowExit = {},
                    slowExitMinutes = 10,
                    onEmergency = {},
                )
            }
        }
    }

    /** L'onboarding: il primo passo e quello della chiave ("Chi tiene la chiave?"). */
    @Test
    fun onboarding() {
        val passwords = PasswordManager.getInstance(context)
        compose.setContent { CalmOtterTheme(appTheme = AppTheme.SAGE) { WindowBackground { OnboardingScreen(passwords, onFinished = {}) } } }
        compose.mainClock.advanceTimeBy(1_000)
        Screenshots.assertMatches(compose.onRoot(), "onboarding-intro-sage-$mode")
        compose.onNodeWithText(context.getString(R.string.onb_next)).performClick()
        compose.mainClock.advanceTimeBy(1_000)
        // Le due scelte ancora da fare; la scelta stessa è in SoloModeTest.
        Screenshots.assertMatches(compose.onRoot(), "onboarding-key-sage-$mode")
    }

    /** La conferma dell'uscita d'emergenza (una finestra di dialogo: niente campi animati). */
    @Test
    fun emergencyDialog() {
        compose.setContent { CalmOtterTheme(appTheme = AppTheme.SAGE) { WindowBackground { EmergencyExitDialog(onStay = {}, onConfirm = {}) } } }
        compose.mainClock.advanceTimeBy(1_000)
        Screenshots.assertMatches(compose.onNode(isDialog()), "emergency-dialog-sage-$mode")
    }

    /** Una pausa programmata appena partita: l'origine al posto di "In pausa" e il benvenuto. */
    @Test
    fun blockScheduled() {
        SessionManager.getInstance(context).startSession(60, origin = PauseOrigin.SCHEDULED, originDetail = 21 * 60)
        capture("block-scheduled") {
            BlockScreen(
                sessionManager = SessionManager.getInstance(context),
                passwordManager = PasswordManager.getInstance(context),
                phraseText = "“Look out the window. The world is still there.”",
                onExpiredImmediately = {},
                onExpiredNaturally = {},
                onUnlocked = {},
            )
        }
    }

    // --- Onde (specs/waves/) ---

    @Test fun homeWaves() = capture("home-waves") {
        MainScreen(
            resumeSignal = 0,
            sessionManager = SessionManager.getInstance(context),
            sessionHistoryManager = SessionHistoryManager.getInstance(context),
            isAccessibilityServiceEnabled = { true },
            isDndAccessGranted = { true },
            onGrantAccessibility = {},
            onGrantDnd = {},
            onHistory = {},
            onSettings = {},
            mode = HomeMode.WAVES,
            hasNfc = true,
            selectedDurationMinutes = 60,
            onSelectDuration = {},
            showPermissionDialog = false,
            onDismissPermissionDialog = {},
        )
    }

    @Test fun homeTogether() = capture("home-together") {
        MainScreen(
            resumeSignal = 0,
            sessionManager = SessionManager.getInstance(context),
            sessionHistoryManager = SessionHistoryManager.getInstance(context),
            isAccessibilityServiceEnabled = { true },
            isDndAccessGranted = { true },
            onGrantAccessibility = {},
            onGrantDnd = {},
            onHistory = {},
            onSettings = {},
            mode = HomeMode.TOGETHER,
            hasNfc = true,
            selectedDurationMinutes = 60,
            onSelectDuration = {},
            showPermissionDialog = false,
            onDismissPermissionDialog = {},
        )
    }

    @Test
    fun wavesChooser() = capture("waves-chooser") {
        WavePlanChooser(
            plan = WavePlan(), onPlanChange = {}, exactAlarmsAllowed = false, onAllowExactAlarms = {}, onDone = {}, now = NOW,
        )
    }

    /** La seconda onda di quattro: arriva da sola, quindi con il benvenuto. */
    @Test
    fun blockWave() {
        SessionManager.getInstance(context).startSession(25, origin = PauseOrigin.WAVES, originDetail = 204)
        capture("block-wave") {
            BlockScreen(
                sessionManager = SessionManager.getInstance(context),
                passwordManager = PasswordManager.getInstance(context),
                phraseText = "“Look out the window. The world is still there.”",
                onExpiredImmediately = {},
                onExpiredNaturally = {},
                onUnlocked = {},
            )
        }
    }

    @Test
    fun ashore() {
        val waves = WaveManager.getInstance(context)
        waves.start()
        SessionManager.getInstance(context).endSession(completedNaturally = true)
        // L'ora di ripartire cambierebbe a ogni giro: fissata lontana, a un'ora tonda.
        context.getSharedPreferences("calm_otter_waves", Context.MODE_PRIVATE).edit()
            .putLong("break_end", LocalDateTime.of(2090, 1, 1, 11, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()).commit()
        AshoreClock.now = { waves.breakEndMillis() - 4 * 60_000L }
        try {
            capture("ashore") {
                AshoreScreen(
                    waves = WaveManager.getInstance(context),
                    passwordManager = PasswordManager.getInstance(context),
                    onOver = {}, onStartNow = {}, onStop = {},
                )
            }
        } finally {
            AshoreClock.now = System::currentTimeMillis
        }
    }

    @Test
    fun closingWaves() = capture("closing-waves") {
        ClosingMomentScreen(effectiveMinutes = 100, waves = 4, onDone = { _, _ -> }, onSkip = {})
    }

    @Test
    fun historyWaves() = capture("history-waves") {
        HistoryScreen(
            sessions = listOf(
                SessionRecord(startTimeMs = at(1, 10, 10), plannedMinutes = 100, effectiveMinutes = 100, completedNaturally = true,
                    endReason = EndReason.NATURAL, origin = PauseOrigin.WAVES.name, waves = 4, wavesDone = 4, mood = Mood.CALM),
                SessionRecord(startTimeMs = at(30, 9, 15), plannedMinutes = 100, effectiveMinutes = 50, completedNaturally = false,
                    endReason = EndReason.STOPPED, origin = PauseOrigin.WAVES.name, waves = 4, wavesDone = 2),
            ),
            goal = null, onEditGoal = {}, now = NOW, initialTab = HistoryTab.Sessions,
        )
    }

    /** "Prima di dormire": luna, nome e benvenuto suoi (specs/sleep-pauses/). */
    @Test
    fun blockBedtime() {
        SessionManager.getInstance(context).startSession(60, origin = PauseOrigin.BEDTIME)
        capture("block-bedtime") {
            BlockScreen(
                sessionManager = SessionManager.getInstance(context),
                passwordManager = PasswordManager.getInstance(context),
                phraseText = "“Look out the window. The world is still there.”",
                onExpiredImmediately = {},
                onExpiredNaturally = {},
                onUnlocked = {},
            )
        }
    }

    /** Con un sassolino associato, la pausa lo dice in alto (specs/nfc-key/). */
    @Test
    fun blockPebble() {
        org.robolectric.Shadows.shadowOf(context.packageManager)
            .setSystemFeature(android.content.pm.PackageManager.FEATURE_NFC, true)
        com.calmotter.app.NfcKeyManager.getInstance(context).pair(byteArrayOf(1, 2, 3, 4))
        SessionManager.getInstance(context).startSession(60)
        capture("block-pebble") {
            BlockScreen(
                sessionManager = SessionManager.getInstance(context),
                passwordManager = PasswordManager.getInstance(context),
                phraseText = "“Look out the window. The world is still there.”",
                onExpiredImmediately = {},
                onExpiredNaturally = {},
                onUnlocked = {},
            )
        }
    }

    /** La Home con il fumetto del giorno sopra l'otter (specs/otter-daily-hint/). */
    @Test
    fun homeDailyHint() {
        ScheduleManager.getInstance(context).save(
            ScheduledPause(id = 0, days = 0b1111111, startMinuteOfDay = 21 * 60, durationMinutes = 60),
        )
        captureHomeHint("home-daily-hint", Random(2))
    }

    /** Senza pause programmate, la frase che le ricorda (il tocco apre la loro schermata). */
    @Test
    fun homeDailyHintSchedules() {
        // Il primo seme per cui esce la frase sulle pause programmate (una su quattro).
        val seed = (0..100).first { Random(it).nextInt(4) == 0 }
        captureHomeHint("home-daily-hint-schedules", Random(seed))
    }

    /** Una volta sola, cosa sono le due icone senza nome nella barra. */
    @Test
    fun homeModesHint() = captureHomeHint("home-modes-hint", Random(1), modesSeen = false)

    private fun captureHomeHint(screen: String, random: Random, modesSeen: Boolean = true) {
        SessionHistoryManager.getInstance(context).add(history[1])
        if (modesSeen) OtterHint.markModesDone(context)
        OtterHint.random = random
        compose.setContent {
            CalmOtterTheme(appTheme = AppTheme.SAGE) {
                WindowBackground {
                    MainScreen(
                        resumeSignal = 0,
                        sessionManager = SessionManager.getInstance(context),
                        sessionHistoryManager = SessionHistoryManager.getInstance(context),
                        isAccessibilityServiceEnabled = { true },
                        isDndAccessGranted = { true },
                        onGrantAccessibility = {},
                        onGrantDnd = {},
                        onHistory = {},
                        onSettings = {},
                        hasNfc = true,
                        selectedDurationMinutes = 60,
                        onSelectDuration = {},
                        showPermissionDialog = false,
                        onDismissPermissionDialog = {},
                    )
                }
            }
        }
        // Il fumetto arriva dopo due secondi, con una dissolvenza.
        compose.mainClock.advanceTimeBy(3_000)
        Screenshots.assertMatches(compose.onRoot(), "$screen-sage-$mode")
    }

    /** La Home con più profili di app consentite: la riga del profilo sotto le durate. */
    @Test
    fun homeProfiles() {
        AllowedAppsManager.getInstance(context).createProfile("Lavoro")
        capture("home-profiles") {
            MainScreen(
                resumeSignal = 0,
                sessionManager = SessionManager.getInstance(context),
                sessionHistoryManager = SessionHistoryManager.getInstance(context),
                isAccessibilityServiceEnabled = { true },
                isDndAccessGranted = { true },
                onGrantAccessibility = {},
                onGrantDnd = {},
                onHistory = {},
                onSettings = {},
                hasNfc = true,
                selectedDurationMinutes = 60,
                onSelectDuration = {},
                showPermissionDialog = false,
                onDismissPermissionDialog = {},
            )
        }
    }

    @Test
    fun history() = capture("history") {
        HistoryScreen(sessions = history, goal = null, onEditGoal = {}, now = NOW, onShareWeek = {})
    }

    /** Le tre schede della settimana da condividere, con i dati della Cronologia di prova. */
    private fun weekCard(style: WeekCardStyle) = capture("week-card-${style.name.lowercase()}") {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            WeekShareCard(
                style = style,
                data = weekCardDataOf(history, "The mind needs empty space to make room for ideas.", now = NOW),
                now = NOW,
            )
        }
    }

    /** Il foglio di scelta: le tre schede in miniatura, la prima scelta. */
    @Test
    fun weekShareChooser() = capture("week-share-chooser") {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            WeekShareChooser(
                data = weekCardDataOf(history, "The mind needs empty space to make room for ideas.", now = NOW),
                initialStyle = WeekCardStyle.RHYTHM,
                onStyleChange = {},
                onShare = {},
                now = NOW,
            )
        }
    }

    @Test fun weekCardRhythm() = weekCard(WeekCardStyle.RHYTHM)
    @Test fun weekCardStreak() = weekCard(WeekCardStyle.STREAK)
    @Test fun weekCardPhrase() = weekCard(WeekCardStyle.PHRASE)

    @Test
    fun historySessions() = capture("history-sessions") {
        // Due respiri fra le pause (specs/breath-before/): senza nome dell'app.
        val breaths = listOf(
            BreathRecord(id = 1, timeMs = NOW - 2 * 3_600_000L, outcome = BreathOutcome.LET_GO),
            BreathRecord(id = 2, timeMs = NOW - 26 * 3_600_000L, outcome = BreathOutcome.OPENED),
        )
        HistoryScreen(sessions = history, breaths = breaths, goal = null, onEditGoal = {}, now = NOW, initialTab = HistoryTab.Sessions)
    }

    @Test
    fun historyTogether() = capture("history-together") {
        HistoryScreen(sessions = history, goal = null, onEditGoal = {}, now = NOW, initialTab = HistoryTab.Together)
    }

    @Test
    fun quickTogether() = capture("quick-together") {
        QuickTogetherReaderScreen(
            durationMinutes = 60,
            activityId = 16,
            message = null,
            onAnotherActivity = {},
            onOtherWays = {},
            onBack = {},
        )
    }

    @Test
    fun closingMoment() = capture("closing") {
        ClosingMomentScreen(effectiveMinutes = 60, onDone = { _, _ -> }, onSkip = {})
    }

    /** Con l'orologio a 12 ore gli orari sono più lunghi: l'ora grande e la fascia a sorpresa devono starci. */
    @Test
    fun scheduleEditorTwelveHours() {
        useClock(context, 12)
        capture("schedule-editor-12h") {
            ScheduleEditorScreen(
                original = ScheduledPause(id = 1, days = 0b0011111, startMinuteOfDay = 22 * 60 + 30, durationMinutes = 60),
                profiles = AllowedAppsManager.getInstance(context).profiles(),
                onSave = {},
                onSkipNext = {},
            )
        }
    }

    @Test
    fun scheduledPausesTwelveHours() {
        useClock(context, 12)
        capture("schedules-12h") { SchedulesSample() }
    }

    @Test
    fun scheduledPauses() = capture("schedules") { SchedulesSample() }

    @Composable
    private fun SchedulesSample() {
        ScheduledPausesScreen(
            schedules = listOf(
                ScheduledPause(id = 1, days = 0b0011111, startMinuteOfDay = 21 * 60, durationMinutes = 60),
                ScheduledPause(id = 2, days = 0b1000000, startMinuteOfDay = 9 * 60, durationMinutes = 120, enabled = false),
                ScheduledPause(id = 3, days = 0b0011111, startMinuteOfDay = 14 * 60, durationMinutes = 30, windowEndMinuteOfDay = 18 * 60),
            ),
            onToggle = {},
            onEdit = {},
        )
    }

    /** Sonno e risveglio (specs/sleep-pauses/). */
    @Test
    fun sleepPauses() = capture("sleep-pauses") {
        SleepPausesScreen(
            schedules = listOf(com.calmotter.app.defaultSleepPause(com.calmotter.app.PauseKind.WAKE).copy(id = 1, enabled = true)),
            // Una sveglia alle 7:30 ora locale: il giorno non si vede.
            clockAlarm = java.time.LocalDate.of(2026, 10, 1).atTime(7, 30).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(),
            onToggle = {},
            onEdit = {},
        )
    }

    @Test
    fun wakeEditor() = capture("wake-editor") {
        ScheduleEditorScreen(
            original = com.calmotter.app.defaultSleepPause(com.calmotter.app.PauseKind.WAKE).copy(id = 1, enabled = true),
            profiles = AllowedAppsManager.getInstance(context).profiles(),
            onSave = {},
            onSkipNext = {},
        )
    }

    @Test
    fun scheduleEditor() = capture("schedule-editor") {
        ScheduleEditorScreen(
            original = ScheduledPause(id = 1, days = 0b0011111, startMinuteOfDay = 21 * 60, durationMinutes = 60),
            profiles = AllowedAppsManager.getInstance(context).profiles(),
            onSave = {},
            onSkipNext = {},
        )
    }

    @Test
    fun scheduleEditorSurprise() = capture("schedule-editor-surprise") {
        ScheduleEditorScreen(
            original = ScheduledPause(
                id = 1, days = 0b0011111, startMinuteOfDay = 14 * 60, durationMinutes = 30, windowEndMinuteOfDay = 18 * 60,
            ),
            profiles = AllowedAppsManager.getInstance(context).profiles(),
            onSave = {},
            onSkipNext = {},
        )
    }

    @Test
    fun usagePause() = capture("usage-pause") {
        UsagePauseScreen(
            rule = UsagePauseRule(enabled = true),
            profiles = AllowedAppsManager.getInstance(context).profiles(),
            accessibilityOn = true,
            onChange = {},
        )
    }

    /** Un respiro prima, a respiro finito: le tre scelte. */
    @Test
    fun breathBefore() = capture("breath-before") {
        BreathBeforeScreen(appLabel = "Instagram", countToday = 4, onLetGo = {}, onOpen = {}, onPause = {}, startReady = true)
    }

    /** Durante il respiro: solo "Lascia stare", le altre scelte arrivano dopo. */
    @Test
    fun breathBeforeBreathing() = capture("breath-before-breathing") {
        BreathBeforeScreen(appLabel = "Instagram", countToday = 1, onLetGo = {}, onOpen = {}, onPause = {})
    }

    @Test
    fun breathBeforeSettings() = capture("breath-before-settings") {
        BreathBeforeSettingsScreen(
            rule = BreathBeforeRule(enabled = true, packages = setOf("a", "b", "c"), allowance = BreathAllowance.OPENS),
            appNames = listOf("Instagram", "TikTok", "YouTube"),
            accessibilityOn = true,
            onChange = {},
            onPickApps = {},
        )
    }

    // In italiano e alla larghezza di un Galaxy S25 (384dp): le etichette
    // lunghe ("Chiede di nuovo dopo") e il loro valore su una riga.
    @Test
    @Config(qualifiers = "it-w384dp-h891dp-hdpi")
    fun breathBeforeSettingsItalian() = capture("breath-before-settings-it") {
        BreathBeforeSettingsScreen(
            rule = BreathBeforeRule(enabled = true, packages = setOf("a", "b", "c"), allowance = BreathAllowance.MINUTES),
            appNames = listOf("Instagram", "TikTok", "YouTube"),
            accessibilityOn = true,
            onChange = {},
            onPickApps = {},
        )
    }

    @Test
    fun settings() = capture("settings") {
        SettingsScreen(
            currentTheme = AppTheme.SAGE,
            partnerName = "Alex",
            passwordManager = PasswordManager.getInstance(context),
            phraseManager = PhraseManager.getInstance(context),
            resumeSignal = 0,
            isAccessibilityServiceEnabled = { true },
            isDndAccessGranted = { true },
            onGrantAccessibility = {},
            onGrantDnd = {},
            onPickTheme = {},
            onManageAppsVerified = {},
            onChangePassword = {},
        )
    }

    /**
     * Info e supporto: le voci e il piè di pagina, gli stessi di Caravella
     * (versione, "Fatta da calca" · "Licenza").
     */
    @Test
    fun info() = capture("info") {
        InfoScreen(onOpenSource = {}, versionName = "1.2.0", versionCode = 210)
    }

    /** Le Impostazioni intere, con un permesso mancante: la sezione compare in cima. */
    @Test
    @Config(qualifiers = "w411dp-h1800dp-hdpi") // la pagina intera, fino in fondo
    fun settingsFull() {
        compose.setContent {
            CalmOtterTheme(appTheme = AppTheme.SAGE) {
                WindowBackground {
                    SettingsScreen(
                        currentTheme = AppTheme.SAGE,
                        partnerName = "Alex",
                        passwordManager = PasswordManager.getInstance(context),
                        phraseManager = PhraseManager.getInstance(context),
                        resumeSignal = 0,
                        isAccessibilityServiceEnabled = { false },
                        isDndAccessGranted = { true },
                        onGrantAccessibility = {},
                        onGrantDnd = {},
                        onPickTheme = {},
                        onManageAppsVerified = {},
                        onChangePassword = {},
                    )
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        Screenshots.assertMatches(compose.onRoot(), "settings-full-sage-$mode")
    }

    private fun testIcon(): Bitmap = Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888)

    /** La pagina di un profilo: suono, regola (allowlist/blocklist, issue #2), app. */
    @Test
    fun allowedApps() = capture("allowed-apps") {
        val apps = listOf(
            AppItem(label = "Mappe", packageName = "com.maps", icon = testIcon(), isAllowed = true),
            AppItem(label = "Messaggi", packageName = "com.messages", icon = testIcon(), isAllowed = false),
            AppItem(label = "Social", packageName = "com.social", icon = testIcon(), isAllowed = false),
        )
        AllowedAppsScreen(
            isLoading = false,
            apps = apps,
            onToggle = {},
            onRefresh = {},
            profile = AllowedAppsManager.getInstance(context).profile(AllowedAppsManager.DEFAULT_PROFILE_ID),
        )
    }

    @Test
    fun allowedAppsBlocklist() = capture("allowed-apps-blocklist") {
        AllowedAppsManager.getInstance(context).setMode(AllowedAppsManager.DEFAULT_PROFILE_ID, AllowedAppsMode.BLOCKLIST)
        val apps = listOf(
            AppItem(label = "Social", packageName = "com.social", icon = testIcon(), isAllowed = true),
            AppItem(label = "Mappe", packageName = "com.maps", icon = testIcon(), isAllowed = false),
        )
        AllowedAppsScreen(
            isLoading = false,
            apps = apps,
            onToggle = {},
            onRefresh = {},
            profile = AllowedAppsManager.getInstance(context).profile(AllowedAppsManager.DEFAULT_PROFILE_ID),
        )
    }

    /** Il bivio dei profili: uno per regola, con riassunto e "Nuovo profilo" in fondo. */
    @Test
    fun profiles() = capture("profiles") {
        val manager = AllowedAppsManager.getInstance(context)
        manager.setPackages(AllowedAppsManager.DEFAULT_PROFILE_ID, setOf("com.maps", "com.messages"))
        val work = manager.createProfile("Lavoro")!!
        manager.setMode(work.id, AllowedAppsMode.BLOCKLIST)
        manager.setPackages(work.id, setOf("com.social"))
        ProfilesScreen(
            profiles = manager.profiles(),
            canCreateProfile = manager.canCreateProfile(),
            onOpenProfile = {},
            onCreateProfile = {},
        )
    }
}
