package com.calmotter.app.ui.screens

import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.runtime.saveable.rememberSaveable
import com.calmotter.app.SlowExitManager
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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
 * Schermata di cambio password (pilota della migrazione a Compose).
 * Riproduce esattamente il comportamento della precedente versione XML/View:
 * stessa validazione, stesso trattamento del rate-limiting (vedi
 * [PasswordManager]/LockoutPolicy), stesse stringhe.
 */
@Composable
fun ChangePasswordScreen(
    passwordManager: PasswordManager,
    onDone: () -> Unit
) {
    val context = LocalContext.current

    // Senza password (onboarding "Da solo") la pagina la aggiunge: niente
    // campo "password attuale" da verificare.
    val hasPassword = remember { passwordManager.isPasswordSet() }
    var current by remember { mutableStateOf("") }
    var showRemoveConfirm by rememberSaveable { mutableStateOf(false) }
    var new1 by remember { mutableStateOf("") }
    var new2 by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf("") }
    // Secondi di lockout rimanenti (null = nessun lockout in corso). Separato
    // dal testo formattato: stringResource() è @Composable e non può essere
    // chiamata dentro il LaunchedEffect che aggiorna il conto alla rovescia.
    var lockoutSecondsRemaining by remember { mutableStateOf<Int?>(null) }
    var isLockedOut by remember { mutableStateOf(passwordManager.isLockedOut()) }
    // TODO.md "3.1": verify()/setPassword() fanno girare PBKDF2 a 120k
    // iterazioni ciascuna — misurato ~167ms sull'emulatore (probabilmente
    // ottimistico rispetto a un device reale/più vecchio, ma comunque nella
    // fascia "centinaia di millisecondi" che il TODO indicava come soglia).
    // Questo bottone li chiama entrambi in sequenza nel percorso di
    // successo — fino a ~330ms sul thread principale, prima di questo fix.
    var isChanging by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val busy = isLockedOut || isChanging

    // Equivalente Compose del CountDownTimer usato dalla versione XML: finché
    // il lockout è attivo, aggiorna il messaggio con il conto alla rovescia
    // una volta al secondo, poi si riabilita da sola.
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

    val displayErrorMessage = lockoutSecondsRemaining?.let {
        pluralStringResource(R.plurals.password_locked_out, it, it)
    } ?: errorMessage

    // Bottone ancorato al fondo pagina, a tutta larghezza, 48.dp — stesso
    // standard applicato al resto dell'app in questa serie di modifiche
    // (vedi OnboardingScreen.kt, la cui Column del passo password usa
    // esattamente questa stessa struttura): i campi vivono in una Column
    // scrollabile con weight(1f), "Cambia password" resta l'ultimo fratello
    // non pesato.
    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .pageWidth()
            .padding(horizontal = PageMargin, vertical = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
        ) {
            Text(
                text = stringResource(if (hasPassword) R.string.change_password_info else R.string.add_password_info),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(bottom = 24.dp)
            )

            if (hasPassword) PasswordOutlinedTextField(
                value = current,
                onValueChange = { current = it },
                label = stringResource(R.string.hint_current_password),
                enabled = !busy,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp)
            )

            // new1/new2 restano scrivibili durante il lockout (comportamento
            // preesistente, invariato: solo la password *attuale* è sotto
            // rate-limiting) — disabilitati solo mentre isChanging è vera,
            // non durante l'intero isLockedOut.
            PasswordOutlinedTextField(
                value = new1,
                onValueChange = { new1 = it },
                label = stringResource(R.string.hint_new_password),
                enabled = !isChanging,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp)
            )

            PasswordOutlinedTextField(
                value = new2,
                onValueChange = { new2 = it },
                label = stringResource(R.string.hint_confirm_password),
                enabled = !isChanging,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp)
            )

            if (displayErrorMessage.isNotBlank()) {
                Text(
                    text = displayErrorMessage,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(bottom = 16.dp)
                )
            }

            // Tornare a "Solo io" (specs/onboarding-and-password/): un'azione
            // distruttiva, quindi un bottone di testo sotto i campi e non il
            // posto del bottone principale. Serve la password attuale, come
            // per cambiarla, e una conferma.
            if (hasPassword) {
                val needsCurrentText = stringResource(R.string.remove_password_needs_current)
                TextButton(
                    enabled = !busy,
                    onClick = {
                        if (current.isEmpty()) errorMessage = needsCurrentText else showRemoveConfirm = true
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.remove_password))
                }
            }
        }

        if (showRemoveConfirm) {
            val wrongCurrentText = stringResource(R.string.wrong_current_password)
            val removedText = stringResource(R.string.password_removed)
            val minutes = remember { SlowExitManager.getInstance(context).waitMinutes() }
            AlertDialog(
                onDismissRequest = { showRemoveConfirm = false },
                title = { Text(stringResource(R.string.remove_password_title)) },
                text = { Text(pluralStringResource(R.plurals.remove_password_body, minutes, minutes)) },
                confirmButton = {
                    TextButton(
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        onClick = {
                            showRemoveConfirm = false
                            if (passwordManager.isLockedOut()) {
                                isLockedOut = true
                                return@TextButton
                            }
                            scope.launch {
                                isChanging = true
                                val valid = withContext(Dispatchers.Default) { passwordManager.verify(current) }
                                isChanging = false
                                if (valid) {
                                    passwordManager.chooseSolo()
                                    withContext(Dispatchers.Main) {
                                        Toast.makeText(context, removedText, Toast.LENGTH_SHORT).show()
                                        onDone()
                                    }
                                } else {
                                    current = ""
                                    errorMessage = wrongCurrentText
                                    if (passwordManager.isLockedOut()) isLockedOut = true
                                }
                            }
                        },
                    ) { Text(stringResource(R.string.remove_password_confirm)) }
                },
                dismissButton = {
                    TextButton(onClick = { showRemoveConfirm = false }) { Text(stringResource(android.R.string.cancel)) }
                },
            )
        }

        val wrongCurrentPasswordText = stringResource(R.string.wrong_current_password)
        val passwordTooShortText = stringResource(R.string.password_too_short)
        val passwordsDontMatchText = stringResource(R.string.passwords_dont_match)
        val passwordChangedText = stringResource(R.string.password_changed)

        Button(
            contentPadding = CtaPadding,
            onClick = {
                if (passwordManager.isLockedOut()) {
                    isLockedOut = true
                    return@Button
                }

                scope.launch {
                    isChanging = true
                    // verify() ha effetti collaterali sul rate-limiting: va
                    // chiamata una sola volta e il risultato riutilizzato,
                    // non richiamata due volte. Entrambe le chiamate PBKDF2
                    // (verify + l'eventuale setPassword) girano fuori dal
                    // thread principale — vedi il commento su isChanging
                    // qui sopra.
                    val currentValid = !hasPassword || withContext(Dispatchers.Default) {
                        passwordManager.verify(current)
                    }

                    val error = when {
                        !currentValid -> wrongCurrentPasswordText
                        new1.length < 4 -> passwordTooShortText
                        new1 != new2 -> passwordsDontMatchText
                        else -> null
                    }

                    if (error != null) {
                        errorMessage = error
                        // Pulisce solo il campo errato per non costringere a riscrivere tutto
                        if (!currentValid) {
                            current = ""
                        } else {
                            new1 = ""
                            new2 = ""
                        }

                        if (passwordManager.isLockedOut()) {
                            isLockedOut = true
                        }
                        isChanging = false
                    } else {
                        withContext(Dispatchers.Default) {
                            passwordManager.setPassword(new1)
                        }
                        isChanging = false
                        Toast.makeText(context, passwordChangedText, Toast.LENGTH_SHORT).show()
                        onDone()
                    }
                }
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
        ) {
            if (isChanging) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp))
            } else {
                Text(stringResource(if (hasPassword) R.string.change_password_confirm else R.string.add_password))
            }
        }
    }
}
