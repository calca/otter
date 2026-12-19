package com.calmotter.app.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.calmotter.app.NfcKeyManager
import com.calmotter.app.R
import com.calmotter.app.nfc.NfcTagReader
import kotlinx.coroutines.delay

/**
 * Associa, cambia o toglie la chiave NFC (specs/nfc-key/). Si apre solo dopo
 * la verifica della password, se c'è: chi tiene la password decide anche
 * della chiave. Con una chiave già associata mostra cosa fa e le due azioni;
 * altrimenti (o con "Cambia chiave") ascolta l'NFC finché arriva un tag.
 */
@Composable
fun NfcKeyDialog(
    nfcKey: NfcKeyManager,
    onDismiss: () -> Unit,
    onChanged: () -> Unit,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    var pairing by rememberSaveable { mutableStateOf(!nfcKey.hasKey()) }
    var nfcOn by remember { mutableStateOf(NfcTagReader.isEnabled(activity)) }
    var errorText by remember { mutableStateOf("") }
    val pairedText = stringResource(R.string.nfc_key_paired)
    val removedText = stringResource(R.string.nfc_key_removed)
    val noIdText = stringResource(R.string.nfc_key_no_id)

    // L'NFC si accende dalle impostazioni di sistema: al ritorno la lettura
    // deve partire da sola, senza riaprire il dialogo.
    LaunchedEffect(pairing) {
        while (pairing) {
            nfcOn = NfcTagReader.isEnabled(activity)
            delay(1_000)
        }
    }

    if (pairing && nfcOn && activity != null) {
        DisposableEffect(Unit) {
            val main = Handler(Looper.getMainLooper())
            val reader = NfcTagReader(activity)
            reader.start { tag ->
                val id = tag.id ?: ByteArray(0)
                main.post {
                    if (nfcKey.pair(id)) {
                        Toast.makeText(context, pairedText, Toast.LENGTH_SHORT).show()
                        onChanged()
                        onDismiss()
                    } else {
                        errorText = noIdText
                    }
                }
            }
            onDispose { reader.stop() }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (pairing) R.string.nfc_key_pair_title else R.string.nfc_key_paired)) },
        text = {
            Column {
                Text(stringResource(if (pairing) R.string.nfc_key_pair_body else R.string.nfc_key_paired_body))
                if (pairing) {
                    if (nfcOn) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(top = 20.dp),
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text(stringResource(R.string.nfc_key_waiting), color = MaterialTheme.colorScheme.primary)
                        }
                    } else {
                        Text(
                            stringResource(R.string.nfc_key_turn_on),
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(top = 16.dp),
                        )
                    }
                    if (errorText.isNotEmpty()) {
                        Text(errorText, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 12.dp))
                    }
                }
            }
        },
        confirmButton = {
            when {
                pairing && !nfcOn -> TextButton(onClick = {
                    context.startActivity(Intent(Settings.ACTION_NFC_SETTINGS))
                }) { Text(stringResource(R.string.nfc_key_open_settings)) }
                !pairing -> TextButton(onClick = { errorText = ""; pairing = true }) {
                    Text(stringResource(R.string.nfc_key_change))
                }
                else -> {}
            }
        },
        dismissButton = {
            Row {
                if (!pairing) {
                    TextButton(
                        onClick = {
                            nfcKey.remove()
                            Toast.makeText(context, removedText, Toast.LENGTH_SHORT).show()
                            onChanged()
                            onDismiss()
                        },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) { Text(stringResource(R.string.nfc_key_remove)) }
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(if (pairing) android.R.string.cancel else R.string.close))
                }
            }
        },
    )
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
