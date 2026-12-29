package com.calmotter.app.screenshots
import com.calmotter.app.useClock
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
import org.junit.Assume.assumeTrue
import org.junit.Before
import com.calmotter.app.BuildConfig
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
import java.io.File
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage

/**
 * Le schermate principali nei formati che Google Play chiede dal 2027
 * ("Adaptive ready", Tier 3): pieghevole aperto, tablet in orizzontale e le
 * due mezze finestre della finestra divisa, bassa e quadrata. È nelle
 * finestre basse che Home, blocco e respiro si rompevano (otter sopra i
 * bottoni, stato sotto la CTA): questo test li tiene d'occhio.
 *
 * mdpi per tenere leggere le immagini: qui conta l'impaginazione, non il
 * dettaglio, che i test da telefono già coprono.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LargeScreenScreenshotTest(private val size: String) {
    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun params(): List<Array<Any>> = listOf(
            "w673dp-h841dp", // Pixel 9 Pro Fold aperto
            "w1280dp-h800dp", // tablet in orizzontale
            "w841dp-h400dp", // mezza finestra bassa (pieghevole orizzontale, divisa)
            "w420dp-h420dp", // mezza finestra quadrata
        ).map { arrayOf<Any>(it) }
    }

    @get:Rule val compose = createComposeRule()
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        // Solo stable: in beta il titolo della Home è "Calm Otter Beta", e a
        // mdpi quella parola in più supera la tolleranza del confronto.
        assumeTrue(BuildConfig.FLAVOR == "stable")
        RuntimeEnvironment.setQualifiers("en-$size-mdpi")
        installFakeAndroidKeyStore()
        useClock(ApplicationProvider.getApplicationContext(), 24)
        PasswordManager.getInstance(context).setPassword("1234")
        CalmCountdown.random = Random(1)
        compose.mainClock.autoAdvance = false
    }

    private fun peek(screen: String, content: @Composable () -> Unit) {
        compose.setContent { CalmOtterTheme(appTheme = AppTheme.SAGE) { WindowBackground(content) } }
        compose.mainClock.advanceTimeBy(1_000)
        Screenshots.assertMatches(compose.onRoot(), "large-$screen-$size")
    }

    @Test fun home() = peek("home") {
        MainScreen(resumeSignal = 0, sessionManager = SessionManager.getInstance(context),
            sessionHistoryManager = SessionHistoryManager.getInstance(context), isAccessibilityServiceEnabled = { true },
            isDndAccessGranted = { true }, onGrantAccessibility = {}, onGrantDnd = {}, onHistory = {}, onSettings = {},
            hasNfc = true, selectedDurationMinutes = 60, onSelectDuration = {}, showPermissionDialog = false,
            onDismissPermissionDialog = {})
    }
    @Test fun block() {
        SessionManager.getInstance(context).startSession(60)
        peek("block") {
            BlockScreen(sessionManager = SessionManager.getInstance(context), passwordManager = PasswordManager.getInstance(context),
                phraseText = "“Look out the window. The world is still there.”", onExpiredImmediately = {}, onExpiredNaturally = {}, onUnlocked = {})
        }
    }
    @Test fun onboarding() = peek("onboarding") { OnboardingScreen(PasswordManager.getInstance(context), onFinished = {}) }
    @Test fun settings() = peek("settings") {
        SettingsScreen(currentTheme = AppTheme.SAGE, partnerName = "Alex", passwordManager = PasswordManager.getInstance(context),
            phraseManager = PhraseManager.getInstance(context), resumeSignal = 0, isAccessibilityServiceEnabled = { true },
            isDndAccessGranted = { true }, onGrantAccessibility = {}, onGrantDnd = {}, onPickTheme = {},
            onManageAppsVerified = {}, onChangePassword = {})
    }
    @Test fun together() = peek("together") {
        QuickTogetherReaderScreen(durationMinutes = 60, activityId = 16, message = null, onAnotherActivity = {}, onOtherWays = {}, onBack = {})
    }
    @Test fun scheduleEditor() = peek("schedule-editor") {
        ScheduleEditorScreen(original = ScheduledPause(id = 1, days = 0b0011111, startMinuteOfDay = 21 * 60, durationMinutes = 60),
            profiles = AllowedAppsManager.getInstance(context).profiles(), onSave = {}, onSkipNext = {})
    }
    @Test fun breath() = peek("breath") {
        BreathBeforeScreen(appLabel = "Instagram", countToday = 4, onLetGo = {}, onOpen = {}, onPause = {}, startReady = true)
    }
    @Test fun unlock() = peek("unlock") {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            PasswordVerifyCard(passwordManager = PasswordManager.getInstance(context), title = "Unlock", confirmLabel = "Unlock",
                onDismiss = {}, onVerified = {}, message = null, onSlowExit = {}, slowExitMinutes = 10, onEmergency = {})
        }
    }
}
