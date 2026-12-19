package com.calmotter.app

import android.content.Context
import android.util.Base64
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** La chiave NFC (specs/nfc-key/): si salva solo un'impronta del tag. */
@RunWith(RobolectricTestRunner::class)
class NfcKeyManagerTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val tag = byteArrayOf(0x04, 0x1A, 0x2B, 0x3C, 0x4D, 0x5E, 0x6F)

    @Test
    fun noKeyAtFirst() {
        val keys = NfcKeyManager(context)
        assertFalse(keys.hasKey())
        assertFalse(keys.matches(tag))
    }

    @Test
    fun thePairedTagMatchesAndOthersDont() {
        val keys = NfcKeyManager(context)
        assertTrue(keys.pair(tag))
        assertTrue(keys.hasKey())
        assertTrue(keys.matches(tag.copyOf()))
        assertFalse(keys.matches(byteArrayOf(0x04, 0x1A, 0x2B)))
        assertFalse(keys.matches(ByteArray(0)))
    }

    @Test
    fun aTagWithoutAnIdCannotBePaired() {
        val keys = NfcKeyManager(context)
        assertFalse(keys.pair(ByteArray(0)))
        assertFalse(keys.hasKey())
    }

    @Test
    fun theKeySurvivesARestartAndCanBeRemoved() {
        NfcKeyManager(context).pair(tag)
        val afterRestart = NfcKeyManager(context)
        assertTrue(afterRestart.matches(tag))
        afterRestart.remove()
        assertFalse(NfcKeyManager(context).hasKey())
    }

    @Test
    fun theTagIdItselfIsNeverStored() {
        NfcKeyManager(context).pair(tag)
        val stored = context.getSharedPreferences("calm_otter_nfc_key", Context.MODE_PRIVATE).all.values.joinToString()
        val raw = Base64.encodeToString(tag, Base64.NO_WRAP)
        val hex = tag.joinToString("") { "%02x".format(it) }
        assertFalse(stored.contains(raw))
        assertFalse(stored.lowercase().contains(hex))
    }
}
