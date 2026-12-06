package com.calmotter.app.ui.screens

import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import com.calmotter.app.ui.theme.muted
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.calmotter.app.PasswordManager
import com.calmotter.app.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Dialog Material3 riusato ovunque un'azione protetta richieda di verificare
 * la password: sblocco di [BlockScreen], apertura di "Gestisci app
 * consentite" da Settings — prima ognuno con la propria implementazione
 * (`BlockScreen` già in Compose, Settings tramite un `AlertDialog.Builder`
 * di sistema con un `EditText`, non Material e visivamente fuori posto nel
 * resto di un'app 100% Compose). Estratto qui perché entrambi facevano
 * esattamente la stessa cosa: campo password, errore inline se sbagliata,
 * countdown di lockout live al secondo — solo Settings lo faceva peggio (un
 * Toast statico con i secondi residui *al momento del tap*, non aggiornato).
 *
 * Tutto lo stato (`password`, l'errore, il lockout) vive qui dentro, non
 * hoisted dal chiamante: dato che questo Composable viene invocato solo
 * dentro un `if (show) { PasswordVerifyDialog(...) }`, Compose distrugge il
 * suo `remember` quando il dialog si chiude — la volta successiva riparte
 * pulito da solo, senza bisogno di resettare i campi a mano come nella
 * versione precedente.
 *
 * Alla verifica riuscita chiama prima [onDismiss] poi [onVerified]: il
 * dialog si chiude sempre da solo, il chiamante decide solo cosa succede
 * dopo (terminare la sessione e fare il forward per BlockScreen, aprire
 * AllowedAppsActivity per Settings) senza doversene preoccupare.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PasswordVerifyDialog(
    passwordManager: PasswordManager,
    title: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onVerified: () -> Unit,
    message: String? = null,
    // Uscita lenta (specs/slow-exit/): se non null, sotto i bottoni c'è una
    // sezione a parte che la spiega e la avvia ([slowExitMinutes] di attesa).
    // Solo sullo sblocco della pausa, mai sugli altri usi di questo dialogo.
    onSlowExit: (() -> Unit)? = null,
    slowExitMinutes: Int = 0,
    // Uscita d'emergenza (specs/slow-exit/, User Story 2): se non null, in
    // fondo c'è "Emergenza? Chiudi subito". Il dialogo si chiude e il
    // chiamante chiede la conferma. Solo sullo sblocco della pausa.
    onEmergency: (() -> Unit)? = null,
) {
    var password by remember { mutableStateOf("") }
    var statusText by remember { mutableStateOf("") }
    var lockoutSecondsRemaining by remember { mutableStateOf<Int?>(null) }
    var isLockedOut by remember { mutableStateOf(passwordManager.isLockedOut()) }
    // TODO.md "3.1": verify() fa girare PBKDF2 a 120k iterazioni — misurato
    // ~167ms sull'emulatore (probabilmente ottimistico rispetto a un
    // device reale/più vecchio, ma comunque nella fascia "centinaia di
    // millisecondi" che il TODO indicava come soglia). Chiamarla diretta
    // dal thread principale, nel momento più delicato del prodotto (chi
    // tiene in mano il telefono di un altro), rischiava di leggersi come
    // "l'app si è bloccata" invece che "sta controllando".
    var isVerifying by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val busy = isLockedOut || isVerifying

    // Finché il lockout è attivo, aggiorna il messaggio con il conto alla
    // rovescia una volta al secondo, poi si riabilita da sola.
    LaunchedEffect(isLockedOut) {
        if (isLockedOut) {
            while (passwordManager.isLockedOut()) {
                lockoutSecondsRemaining = passwordManager.lockoutRemainingSeconds()
                delay(1000)
            }
            isLockedOut = false
            lockoutSecondsRemaining = null
        }
    }

    val wrongPasswordText = stringResource(R.string.wrong_password)
    val displayStatusText = lockoutSecondsRemaining?.let {
        pluralStringResource(R.plurals.password_locked_out, it, it)
    } ?: statusText

    // BasicAlertDialog e non AlertDialog: AlertDialog mette sempre i bottoni
    // in fondo, e l'uscita lenta va *sotto* "Annulla / Sblocca", come una
    // strada a parte, non come un terzo bottone. Forma, colore e spaziature
    // sono quelli di AlertDialog (AlertDialogDefaults, 24dp).
    BasicAlertDialog(onDismissRequest = onDismiss) {
        Surface(
            shape = AlertDialogDefaults.shape,
            color = AlertDialogDefaults.containerColor,
            tonalElevation = AlertDialogDefaults.TonalElevation,
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = AlertDialogDefaults.titleContentColor,
                    modifier = Modifier.padding(bottom = 16.dp),
                )
                if (message != null) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = AlertDialogDefaults.textContentColor,
                        modifier = Modifier.padding(bottom = 12.dp),
                    )
                }
                PasswordOutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = stringResource(R.string.hint_unlock_password),
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth()
                )
                // L'errore subito sotto il campo, piccolo e allineato al suo
                // testo (16dp, come il supporting text di M3). Annunciato a
                // TalkBack quando compare.
                if (displayStatusText.isNotBlank()) {
                    Text(
                        text = displayStatusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, top = 6.dp)
                            .semantics { liveRegion = LiveRegionMode.Polite }
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(android.R.string.cancel))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    TextButton(
                        enabled = !busy,
                        onClick = {
                            if (passwordManager.isLockedOut()) {
                                isLockedOut = true
                                return@TextButton
                            }
                            scope.launch {
                                isVerifying = true
                                // PBKDF2 fuori dal thread principale — vedi il
                                // commento su isVerifying qui sopra.
                                val verified = withContext(Dispatchers.Default) {
                                    passwordManager.verify(password)
                                }
                                isVerifying = false
                                if (verified) {
                                    onDismiss()
                                    onVerified()
                                } else {
                                    password = ""
                                    if (passwordManager.isLockedOut()) {
                                        isLockedOut = true
                                    } else {
                                        statusText = wrongPasswordText
                                    }
                                }
                            }
                        }
                    ) {
                        if (isVerifying) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp))
                        } else {
                            Text(confirmLabel)
                        }
                    }
                }
                if (onSlowExit != null) {
                    SlowExitSection(minutes = slowExitMinutes, onStart = { onDismiss(); onSlowExit() })
                }
                if (onEmergency != null) {
                    EmergencySection(divider = onSlowExit == null, onClick = { onDismiss(); onEmergency() })
                }
            }
        }
    }
}

/**
 * L'uscita lenta come strada a parte, sotto la password: la situazione
 * ("non riesci a raggiungere chi ha la password?"), cosa comporta (si
 * aspetta, e resta in Cronologia) e l'azione con il suo prezzo ("Esci dopo
 * 10 minuti"). Prima era un link "Non ho la password" — una confessione più
 * che una scelta — che apriva un secondo dialogo di conferma (segnalato).
 * Ora il tocco avvia subito l'attesa: è lei la conferma, la schermata di
 * blocco la mostra con "Resto in pausa" per annullarla.
 */
@Composable
private fun SlowExitSection(minutes: Int, onStart: () -> Unit) {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
        modifier = Modifier.padding(top = 16.dp, bottom = 16.dp),
    )
    Text(
        text = stringResource(R.string.slow_exit_context_title),
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
    )
    Text(
        text = stringResource(R.string.slow_exit_context_body),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.muted(0.7f),
        modifier = Modifier.padding(top = 2.dp),
    )
    // -12dp: il testo del TextButton cade allineato al paragrafo sopra.
    TextButton(onClick = onStart, modifier = Modifier.padding(top = 4.dp).offset(x = (-12).dp)) {
        Icon(
            painter = painterResource(R.drawable.ic_hourglass),
            contentDescription = null,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(pluralStringResource(R.plurals.slow_exit_action, minutes, minutes))
    }
}

/**
 * L'uscita d'emergenza, l'ultima strada del dialogo: chiude la pausa subito.
 * Più quieta dell'uscita lenta (solo un bottone di testo, nel colore
 * d'errore) perché è per i casi veri, non la scorciatoia di tutti i giorni;
 * la conferma con le sue conseguenze la mostra il chiamante.
 */
@Composable
private fun EmergencySection(divider: Boolean, onClick: () -> Unit) {
    if (divider) {
        HorizontalDivider(
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
            modifier = Modifier.padding(top = 16.dp, bottom = 8.dp),
        )
    }
    // -12dp: il testo del TextButton cade allineato al paragrafo sopra.
    TextButton(onClick = onClick, modifier = Modifier.offset(x = (-12).dp)) {
        Text(
            stringResource(R.string.emergency_exit_action),
            color = MaterialTheme.colorScheme.error,
        )
    }
}
