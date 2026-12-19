package com.calmotter.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.calmotter.app.bluetooth.groupPauseUnlockToken
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Le decisioni della schermata di blocco (BlockSessionController): chi può
 * rilasciare chi e come finisce la pausa in ogni caso. Prima vivevano nel
 * composable e non erano provabili.
 */
@RunWith(RobolectricTestRunner::class)
class BlockSessionControllerTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var session: SessionManager

    @Before
    fun setUp() {
        context.getSharedPreferences("calm_otter_slow_exit", Context.MODE_PRIVATE).edit().clear().commit()
        session = SessionManager.getInstance(context)
        session.endSession()
    }

    private fun controller(nfc: Boolean = true) =
        BlockSessionController(session, SlowExitManager.getInstance(context), nfcAvailable = nfc)

    private fun lastRecord() = SessionHistoryManager.getInstance(context).getAll().first()

    @Test
    fun aSessionEndedElsewhereBeforeItsTimeIsNotAnExpiry() {
        session.startSession(60)
        val c = controller()
        assertFalse(c.endedEarlyElsewhere())
        session.endSession()
        assertTrue(c.endedEarlyElsewhere())
        assertEquals(0L, session.pendingReflectionId())
    }

    @Test
    fun theHostWhoUnlocksEarlyIsOfferedToReleaseTheOthers() {
        session.startSession(60, isGroupSession = true, companions = listOf("Marta"), groupTag = 7, isHost = true)
        val c = controller()
        assertTrue(c.canReleaseOthers)
        assertFalse(c.canBeReleasedByNfc)
        assertTrue(c.unlockWithPassword())
        assertEquals(EndReason.PASSWORD, lastRecord().endReason)
    }

    @Test
    fun aHostWithoutKnownCompanionsHasNobodyToRelease() {
        // Percorso QR/codice: non si sa con chi si era.
        session.startSession(60, isGroupSession = true, groupTag = 7, isHost = true)
        assertFalse(controller().unlockWithPassword())
    }

    @Test
    fun withoutNfcThereIsNoReleaseEitherWay() {
        session.startSession(60, isGroupSession = true, companions = listOf("Marta"), groupTag = 7, isHost = true)
        assertFalse(controller(nfc = false).canReleaseOthers)
        session.endSession()
        session.startSession(60, isGroupSession = true, companions = listOf("Luca"), groupTag = 7, isHost = false)
        assertFalse(controller(nfc = false).canBeReleasedByNfc)
    }

    @Test
    fun aGuestIsReleasedOnlyByTheTokenOfThisPause() {
        session.startSession(60, isGroupSession = true, companions = listOf("Luca"), groupTag = 7, isHost = false)
        val c = controller()
        assertTrue(c.canBeReleasedByNfc)
        assertFalse(c.canReleaseOthers)

        assertFalse(c.releaseByNfc(groupPauseUnlockToken(8)))
        assertTrue(session.isSessionActive())

        assertTrue(c.releaseByNfc(groupPauseUnlockToken(7)))
        assertFalse(session.isSessionActive())
        assertEquals(EndReason.NFC_RELEASE, lastRecord().endReason)
    }

    @Test
    fun aSoloPauseCannotBeReleasedByNfc() {
        session.startSession(60)
        val c = controller()
        assertFalse(c.canBeReleasedByNfc)
        assertFalse(c.releaseByNfc(groupPauseUnlockToken(0)))
        assertFalse(c.unlockWithPassword())
    }

    @Test
    fun theNaturalEndIsCompleteAndNeverOffersARelease() {
        session.startSession(60, isGroupSession = true, companions = listOf("Marta"), groupTag = 7, isHost = true)
        controller().finishNaturally()
        val record = lastRecord()
        assertTrue(record.completedNaturally)
        assertEquals(EndReason.NATURAL, record.endReason)
    }

    @Test
    fun theSlowExitWaitsThenEndsWithoutPassword() {
        session.startSession(60, isGroupSession = true, companions = listOf("Marta"), groupTag = 7, isHost = true)
        val c = controller()
        assertTrue(c.slowExitAvailable)
        val deadline = c.startSlowExit()
        assertTrue(kotlin.math.abs(deadline - System.currentTimeMillis() - 10 * 60_000L) < 2_000L)
        assertEquals(0.5f, c.slowExitProgress(deadline, now = deadline - 5 * 60_000L), 0.01f)

        assertTrue(c.finishSlowExit()) // l'host esce prima: gli altri vanno rilasciati
        assertEquals(EndReason.SLOW_EXIT, lastRecord().endReason)
    }

    @Test
    fun theEmergencyExitEndsAtOnceEvenWithTheSlowExitOff() {
        // Spegnerla si può solo con una password (senza, è l'unica uscita).
        val slowExit = SlowExitManager(context, hasPassword = { true })
        slowExit.update(enabled = false)
        session.startSession(60)
        val c = BlockSessionController(session, slowExit, nfcAvailable = true)
        assertFalse(c.slowExitAvailable)

        assertFalse(c.emergencyExit()) // pausa da soli: nessuno da rilasciare
        assertFalse(session.isSessionActive())
        assertEquals(EndReason.EMERGENCY, lastRecord().endReason)
        assertFalse(lastRecord().completedNaturally)
    }

    @Test
    fun theHostWhoEndsForAnEmergencyIsOfferedToReleaseTheOthers() {
        session.startSession(60, isGroupSession = true, companions = listOf("Marta"), groupTag = 7, isHost = true)
        assertTrue(controller().emergencyExit())
        assertEquals(EndReason.EMERGENCY, lastRecord().endReason)
    }

    @Test
    fun progressAndBreathingFollowTheDuration() {
        session.startSession(10)
        val c = controller()
        assertTrue(c.isBreathing)
        assertEquals(0.5f, c.progress(remainingMillis = 5 * 60_000L), 0.01f)
        session.endSession()
        session.startSession(60)
        assertFalse(controller().isBreathing)
    }

    // --- Chiave NFC (specs/nfc-key/) ------------------------------------------

    private val keyId = byteArrayOf(0x04, 0x1A, 0x2B, 0x3C, 0x4D, 0x5E, 0x6F)

    private fun keyController(nfc: Boolean = true) = BlockSessionController(
        session, SlowExitManager.getInstance(context), nfcAvailable = nfc,
        nfcKey = NfcKeyManager.getInstance(context),
    )

    @Test
    fun thePairedKeyEndsThePauseAndHistorySaysSo() {
        NfcKeyManager.getInstance(context).pair(keyId)
        session.startSession(60)
        val c = keyController()
        assertTrue(c.canUseNfcKey)
        assertEquals(false, c.unlockWithKey(keyId.copyOf()))
        assertFalse(session.isSessionActive())
        assertEquals(EndReason.NFC_KEY, lastRecord().endReason)
    }

    @Test
    fun anotherTagDoesNotEndThePause() {
        NfcKeyManager.getInstance(context).pair(keyId)
        session.startSession(60)
        val c = keyController()
        assertEquals(null, c.unlockWithKey(byteArrayOf(0x04, 0x00, 0x11)))
        assertEquals(null, c.unlockWithKey(ByteArray(0)))
        assertTrue(session.isSessionActive())
    }

    @Test
    fun withoutAKeyOrWithoutNfcTheKeyIsNotAWayOut() {
        session.startSession(60)
        assertFalse(keyController().canUseNfcKey)
        assertEquals(null, keyController().unlockWithKey(keyId))
        NfcKeyManager.getInstance(context).pair(keyId)
        assertFalse(keyController(nfc = false).canUseNfcKey)
        assertTrue(session.isSessionActive())
    }

    @Test
    fun theHostWhoEndsWithTheKeyIsOfferedToReleaseTheOthers() {
        NfcKeyManager.getInstance(context).pair(keyId)
        session.startSession(60, isGroupSession = true, companions = listOf("Marta"), groupTag = 7, isHost = true)
        assertEquals(true, keyController().unlockWithKey(keyId))
    }
}
