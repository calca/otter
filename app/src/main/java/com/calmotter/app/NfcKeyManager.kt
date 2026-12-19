package com.calmotter.app

import android.content.Context
import android.util.Base64
import androidx.core.content.edit
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * La chiave NFC (specs/nfc-key/, issue #9): un tag qualsiasi — un adesivo,
 * una tessera, un portachiavi — associato come modo in più per chiudere
 * prima una pausa. Password, attesa ed emergenza restano: il blocco resta
 * morbido, e una chiave persa non chiude dentro nessuno.
 *
 * Si salva solo l'impronta (SHA-256 con un sale casuale) dell'identificativo
 * del tag, mai l'identificativo: non è un segreto (chi ha il tag in mano lo
 * legge), ma non serve tenerlo. SharedPreferences semplici.
 */
class NfcKeyManager internal constructor(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun hasKey(): Boolean = prefs.contains(KEY_HASH)

    /**
     * Associa il tag. Va chiamata solo dopo la verifica della password, se
     * c'è. Un identificativo vuoto non vale: non distinguerebbe niente.
     * @return false se il tag non ha un identificativo.
     */
    fun pair(tagId: ByteArray): Boolean {
        if (tagId.isEmpty()) return false
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        prefs.edit {
            putString(KEY_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
            putString(KEY_HASH, Base64.encodeToString(digest(salt, tagId), Base64.NO_WRAP))
        }
        return true
    }

    fun matches(tagId: ByteArray): Boolean {
        if (tagId.isEmpty()) return false
        val salt = prefs.getString(KEY_SALT, null)?.let { Base64.decode(it, Base64.NO_WRAP) } ?: return false
        val hash = prefs.getString(KEY_HASH, null)?.let { Base64.decode(it, Base64.NO_WRAP) } ?: return false
        return MessageDigest.isEqual(hash, digest(salt, tagId))
    }

    /** Va chiamata solo dopo la verifica della password, se c'è. */
    fun remove() = prefs.edit {
        remove(KEY_SALT)
        remove(KEY_HASH)
    }

    private fun digest(salt: ByteArray, tagId: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256").run {
            update(salt)
            digest(tagId)
        }

    companion object {
        private const val PREFS_NAME = "calm_otter_nfc_key"
        private const val KEY_SALT = "salt"
        private const val KEY_HASH = "hash"

        /** L'istanza dell'app: vive in [AppGraph], una per Application (vedi CalmOtterApplication). */
        fun getInstance(context: Context): NfcKeyManager = context.appGraph.nfcKeyManager
    }
}
