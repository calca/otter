package com.calmotter.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
    // Un sassolino associato (specs/nfc-key/): prima riga delle altre strade.
    // Non si tocca, si fa: il lettore è già attivo mentre il dialogo è aperto.
    pebble: Boolean = false,
) {
    // Senza password (onboarding "Da solo") non c'è niente da verificare:
    // le Impostazioni e le altre pagine protette si aprono subito. Lo
    // sblocco della pausa invece (ha le altre strade) mostra lo stesso
    // dialogo senza il campo, vedi [PasswordVerifyCard].
    if (!passwordManager.isPasswordSet() && onSlowExit == null && onEmergency == null) {
        LaunchedEffect(Unit) {
            onDismiss()
            onVerified()
        }
        return
    }
    BasicAlertDialog(onDismissRequest = onDismiss) {
        PasswordVerifyCard(
            passwordManager = passwordManager,
            title = title,
            confirmLabel = confirmLabel,
            onDismiss = onDismiss,
            onVerified = onVerified,
            message = message,
            onSlowExit = onSlowExit,
            slowExitMinutes = slowExitMinutes,
            onEmergency = onEmergency,
            pebble = pebble,
        )
    }
}

/**
 * Il contenuto di [PasswordVerifyDialog], senza la finestra del dialogo:
 * separato perché i test lo possano disegnare (nella finestra del dialogo
 * l'occhio animato del campo password non lascia mai Compose a riposo).
 */
@Composable
internal fun PasswordVerifyCard(
    passwordManager: PasswordManager,
    title: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onVerified: () -> Unit,
    message: String?,
    onSlowExit: (() -> Unit)?,
    slowExitMinutes: Int,
    onEmergency: (() -> Unit)?,
    pebble: Boolean = false,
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

    // Senza password: niente campo né "Sblocca", solo le strade per uscire.
    val hasPassword = remember { passwordManager.isPasswordSet() }

    val wrongPasswordText = stringResource(R.string.wrong_password)
    val displayStatusText = lockoutSecondsRemaining?.let {
        pluralStringResource(R.plurals.password_locked_out, it, it)
    } ?: statusText

    // Dentro un BasicAlertDialog e non un AlertDialog: AlertDialog mette
    // sempre i bottoni in fondo, e le altre strade vanno *sotto* "Annulla /
    // Sblocca", come strade a parte, non come altri bottoni. Forma, colore e
    // spaziature sono quelli di AlertDialog (AlertDialogDefaults, 24dp).
    Surface(
        shape = AlertDialogDefaults.shape,
        color = AlertDialogDefaults.containerColor,
        tonalElevation = AlertDialogDefaults.TonalElevation,
    ) {
        // Scorre: in una finestra bassa (metà schermo, orizzontale) le
        // strade sotto, "Emergenza" compresa, finivano tagliate fuori.
        Column(modifier = Modifier.verticalScroll(rememberScrollState()).padding(24.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = AlertDialogDefaults.titleContentColor,
                modifier = Modifier.padding(bottom = 16.dp),
            )
            if (!hasPassword) {
                Text(
                    text = stringResource(R.string.unlock_solo_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = AlertDialogDefaults.textContentColor,
                    modifier = Modifier.padding(bottom = 12.dp),
                )
            }
            if (message != null) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = AlertDialogDefaults.textContentColor,
                    modifier = Modifier.padding(bottom = 12.dp),
                )
            }
            if (hasPassword) PasswordOutlinedTextField(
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
            if (hasPassword) Row(
                horizontalArrangement = Arrangement.End,
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
            ) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(android.R.string.cancel))
                }
                run {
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
            }
            if (onSlowExit != null || onEmergency != null) {
                WaysOut(
                    slowExitMinutes = slowExitMinutes,
                    onSlowExit = onSlowExit?.let { { onDismiss(); it() } },
                    onEmergency = onEmergency?.let { { onDismiss(); it() } },
                    // Senza password le strade sono le uniche: niente
                    // "Altre strade", e l'attesa non parla di chi tiene la password.
                    alongsidePassword = hasPassword,
                    pebble = pebble,
                )
            }
            if (!hasPassword) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.End).padding(top = 8.dp),
                ) {
                    Text(stringResource(R.string.slow_exit_stay))
                }
            }
        }
    }
}

/**
 * Le altre strade per uscire, sotto la password: l'uscita lenta (se è
 * accesa) e l'emergenza (sempre). Due righe con icona, titolo e una riga di
 * spiegazione, invece di un paragrafo più un link rosso in fondo: si legge
 * a colpo d'occhio cosa costa ognuna. L'uscita lenta parte al tocco (è
 * l'attesa la conferma, si annulla con "Resto in pausa"); l'emergenza chiede
 * conferma nel dialogo successivo ([EmergencyExitDialog]).
 */
@Composable
private fun WaysOut(
    slowExitMinutes: Int,
    onSlowExit: (() -> Unit)?,
    onEmergency: (() -> Unit)?,
    alongsidePassword: Boolean = true,
    pebble: Boolean = false,
) {
    if (alongsidePassword) {
        HorizontalDivider(
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
            modifier = Modifier.padding(top = 16.dp, bottom = 12.dp),
        )
        Text(
            text = stringResource(R.string.ways_out_label),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.muted(0.7f),
            modifier = Modifier.padding(bottom = 4.dp),
        )
    }
    if (pebble) {
        // Prima delle altre: è la strada pensata per uscire, non un ripiego.
        // Senza tocco (onClick null): basta avvicinare il sassolino, e una
        // riga che sembra un bottone ma non fa nulla confonderebbe. Per
        // questo il titolo non è colorato come quelli toccabili.
        WayOutRow(
            icon = { Icon(painterResource(R.drawable.ic_nfc_key), contentDescription = null, modifier = Modifier.size(20.dp)) },
            title = stringResource(R.string.nfc_key_way_title),
            subtitle = stringResource(R.string.nfc_key_way_subtitle),
            tint = MaterialTheme.colorScheme.primary,
            container = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
            onClick = null,
        )
    }
    if (onSlowExit != null) {
        WayOutRow(
            icon = { Icon(painterResource(R.drawable.ic_hourglass), contentDescription = null, modifier = Modifier.size(20.dp)) },
            title = pluralStringResource(R.plurals.slow_exit_action, slowExitMinutes, slowExitMinutes),
            subtitle = stringResource(if (alongsidePassword) R.string.slow_exit_row_subtitle else R.string.slow_exit_row_subtitle_solo),
            tint = MaterialTheme.colorScheme.primary,
            container = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
            onClick = onSlowExit,
        )
    }
    if (onEmergency != null) {
        WayOutRow(
            icon = { Icon(Icons.Filled.Warning, contentDescription = null, modifier = Modifier.size(20.dp)) },
            title = stringResource(R.string.emergency_exit_row_title),
            subtitle = stringResource(R.string.emergency_exit_row_subtitle),
            tint = MaterialTheme.colorScheme.error,
            container = MaterialTheme.colorScheme.error.copy(alpha = 0.10f),
            onClick = onEmergency,
        )
    }
}

@Composable
private fun WayOutRow(
    icon: @Composable () -> Unit,
    title: String,
    subtitle: String,
    tint: Color,
    container: Color,
    onClick: (() -> Unit)?,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier.semantics(mergeDescendants = true) {})
            .heightIn(min = 56.dp)
            .padding(vertical = 8.dp, horizontal = 4.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(40.dp).clip(CircleShape).background(container),
        ) {
            CompositionLocalProvider(LocalContentColor provides tint) { icon() }
        }
        Column(modifier = Modifier.padding(start = 14.dp).weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (onClick != null) tint else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.muted(0.7f),
            )
        }
    }
}

/**
 * Conferma dell'uscita d'emergenza: un solo passo, chiaro su cosa succede.
 * Icona in alto e testo centrato come un dialogo M3 con icona; l'azione
 * distruttiva è il bottone pieno nel colore d'errore, "Resto in pausa" un
 * bottone di testo sotto, a tutta larghezza come lei — due scelte nette,
 * non due link affiancati.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmergencyExitDialog(onStay: () -> Unit, onConfirm: () -> Unit) {
    BasicAlertDialog(onDismissRequest = onStay) {
        Surface(
            shape = AlertDialogDefaults.shape,
            color = AlertDialogDefaults.containerColor,
            tonalElevation = AlertDialogDefaults.TonalElevation,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(24.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.error.copy(alpha = 0.12f)),
                ) {
                    Icon(
                        Icons.Filled.Warning,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(28.dp),
                    )
                }
                Text(
                    text = stringResource(R.string.emergency_exit_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = AlertDialogDefaults.titleContentColor,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 16.dp, bottom = 12.dp),
                )
                Text(
                    text = stringResource(R.string.emergency_exit_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = AlertDialogDefaults.textContentColor,
                    textAlign = TextAlign.Center,
                )
                Button(
                    onClick = onConfirm,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    contentPadding = CtaPadding,
                    modifier = Modifier.fillMaxWidth().padding(top = 24.dp).heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.emergency_exit_confirm))
                }
                TextButton(
                    onClick = onStay,
                    contentPadding = CtaPadding,
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp).heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.slow_exit_stay))
                }
            }
        }
    }
}
