package com.calmotter.app.nfc

import android.app.Activity
import android.nfc.NfcAdapter
import android.nfc.Tag
import com.calmotter.app.ignoringErrors

/**
 * Lettore NFC per qualunque tag (specs/nfc-key/): la chiave può essere un
 * adesivo, una tessera o un portachiavi, quindi tutte le tecnologie, non
 * solo NFC-A come per i telefoni. Niente lettura NDEF: serve solo
 * l'identificativo del tag ([Tag.getId]).
 *
 * La callback gira su un thread Binder: chi tocca stato Compose o la
 * sessione deve passare al thread principale.
 */
class NfcTagReader(private val activity: Activity) {

    fun start(onTag: (Tag) -> Unit) {
        val adapter = NfcAdapter.getDefaultAdapter(activity) ?: return
        adapter.enableReaderMode(
            activity,
            { tag: Tag -> onTag(tag) },
            NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_NFC_B or
                NfcAdapter.FLAG_READER_NFC_F or NfcAdapter.FLAG_READER_NFC_V or
                NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK,
            null,
        )
    }

    fun stop() {
        val adapter = NfcAdapter.getDefaultAdapter(activity) ?: return
        ignoringErrors { adapter.disableReaderMode(activity) }
    }

    companion object {
        /** Il telefono ha l'NFC (acceso o spento). */
        fun isSupported(activity: Activity?): Boolean =
            activity != null && NfcAdapter.getDefaultAdapter(activity) != null

        /** L'NFC è acceso: se è spento, la lettura non parte e va detto. */
        fun isEnabled(activity: Activity?): Boolean =
            activity != null && NfcAdapter.getDefaultAdapter(activity)?.isEnabled == true
    }
}
