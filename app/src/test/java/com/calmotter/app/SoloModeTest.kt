package com.calmotter.app

import android.content.Context
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.calmotter.app.ui.screens.OnboardingScreen
import com.calmotter.app.ui.theme.CalmOtterTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * "Solo io" nell'onboarding: l'app senza password
 * (specs/onboarding-and-password/, "Solo, without a password").
 */
@RunWith(RobolectricTestRunner::class)
class SoloModeTest {

    @get:Rule val compose = createComposeRule()
    private lateinit var context: Context

    @Before
    fun setUp() {
        installFakeAndroidKeyStore()
        context = ApplicationProvider.getApplicationContext()
    }

    private val passwords get() = PasswordManager.getInstance(context)

    @Test
    fun notSetUpUntilAChoiceIsMade() {
        assertFalse(passwords.isSetUp())
        passwords.chooseSolo()
        assertTrue(passwords.isSetUp())
        assertFalse(passwords.isPasswordSet())
    }

    @Test
    fun aPasswordAlsoCountsAsSetUp() {
        passwords.setPassword("1234")
        assertTrue(passwords.isSetUp())
    }

    @Test
    fun choosingSoloAfterAPasswordRemovesIt() {
        passwords.setPassword("1234", "Marta")
        passwords.chooseSolo()
        assertFalse(passwords.isPasswordSet())
        assertTrue(passwords.isSetUp())
    }

    @Test
    fun withoutPasswordTheSlowExitCannotBeTurnedOff() {
        passwords.chooseSolo()
        val slowExit = SlowExitManager(context)
        slowExit.update(enabled = false)
        assertTrue(slowExit.isEnabled())
        assertFalse(slowExit.canBeTurnedOff())
    }

    @Test
    fun withAPasswordTheSlowExitCanBeTurnedOff() {
        passwords.setPassword("1234")
        val slowExit = SlowExitManager(context)
        slowExit.update(enabled = false)
        assertFalse(slowExit.isEnabled())
        assertTrue(slowExit.canBeTurnedOff())
    }

    @Test
    fun onboardingAsksWhoHoldsTheKeyAndSoloSkipsThePassword() {
        var finished = false
        compose.setContent {
            CalmOtterTheme(appTheme = AppTheme.SAGE) { OnboardingScreen(passwords, onFinished = { finished = true }) }
        }
        val next = context.getString(R.string.onb_next)
        compose.onNodeWithText(next).performClick()
        // Sul passo della chiave "Avanti" resta spento finché non si sceglie.
        compose.onNodeWithText(next).assertIsNotEnabled()
        compose.onNodeWithText(context.getString(R.string.onb_key_solo)).performScrollTo().performClick()
        compose.onNodeWithText(next).assertIsEnabled().performClick()
        assertTrue(passwords.isSetUp())
        assertFalse(passwords.isPasswordSet())
        compose.onNodeWithText(context.getString(R.string.onb_finish)).performClick()
        assertTrue(finished)
    }

    @Test
    fun withSomeoneYouTrustThePasswordHasItsOwnStep() {
        compose.setContent {
            CalmOtterTheme(appTheme = AppTheme.SAGE) { OnboardingScreen(passwords, onFinished = {}) }
        }
        val next = context.getString(R.string.onb_next)
        compose.onNodeWithText(next).performClick()
        compose.onNodeWithText(context.getString(R.string.onb_key_partner)).performScrollTo().performClick()
        // I campi non stanno sotto le card: arrivano nel passo dopo.
        compose.onNodeWithText(context.getString(R.string.hint_new_password)).assertDoesNotExist()
        compose.onNodeWithText(next).performClick()
        compose.onNodeWithText(context.getString(R.string.onb_password_title)).assertExists()
        compose.onNodeWithText(context.getString(R.string.hint_new_password)).performScrollTo().performTextInput("1234")
        compose.onNodeWithText(context.getString(R.string.hint_confirm_password)).performScrollTo().performTextInput("1234")
        compose.onNodeWithText(next).performClick()
        assertTrue(passwords.isPasswordSet())
        compose.onNodeWithText(context.getString(R.string.onb_finish)).assertExists()
    }

    @Test
    fun removingThePasswordGoesBackToJustMe() {
        passwords.setPassword("1234")
        compose.setContent {
            CalmOtterTheme(appTheme = AppTheme.SAGE) {
                com.calmotter.app.ui.screens.ChangePasswordScreen(passwords, onDone = {})
            }
        }
        // Il dialogo chiede la password da sé: i campi della pagina restano vuoti.
        compose.onNodeWithText(context.getString(R.string.remove_password)).performScrollTo().performClick()
        compose.onNodeWithText(context.getString(R.string.remove_password_title)).assertExists()
        compose.onNodeWithText(context.getString(R.string.hint_unlock_password)).performTextInput("1234")
        compose.onNodeWithText(context.getString(R.string.remove_password_confirm)).performClick()
        compose.waitUntil(5_000) { !passwords.isPasswordSet() }
        assertTrue(passwords.isSetUp())
    }

    @Test
    fun removingNeedsTheRightPassword() {
        passwords.setPassword("1234")
        compose.setContent {
            CalmOtterTheme(appTheme = AppTheme.SAGE) {
                com.calmotter.app.ui.screens.ChangePasswordScreen(passwords, onDone = {})
            }
        }
        compose.onNodeWithText(context.getString(R.string.remove_password)).performScrollTo().performClick()
        compose.onNodeWithText(context.getString(R.string.hint_unlock_password)).performTextInput("9999")
        compose.onNodeWithText(context.getString(R.string.remove_password_confirm)).performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText(context.getString(R.string.wrong_password)).fetchSemanticsNodes().isNotEmpty() }
        assertTrue(passwords.isPasswordSet())
    }
}
