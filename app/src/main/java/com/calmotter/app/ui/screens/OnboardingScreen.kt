package com.calmotter.app.ui.screens

import com.calmotter.app.ui.theme.muted
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import com.calmotter.app.SlowExitManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calmotter.app.PasswordManager
import com.calmotter.app.R
import com.calmotter.app.ui.mascot.OtterZenMark

/**
 * I passi: la password ha una schermata sua solo con la persona di
 * fiducia (con "Solo io" si salta), così la scelta resta una pagina pulita
 * di due card e i campi arrivano quando servono.
 */
private enum class Step { INTRO, KEY, PASSWORD, DONE }

private fun steps(keyHolder: KeyHolder?): List<Step> =
    if (keyHolder == KeyHolder.PARTNER) Step.entries else listOf(Step.INTRO, Step.KEY, Step.DONE)

/** Chi può chiudere una pausa prima: la scelta del secondo passo. */
private enum class KeyHolder { PARTNER, SOLO }

/**
 * Wizard di onboarding a 3 step: benvenuto+funzionamento (uniti in un solo
 * step), chi tiene la chiave (password di una persona di fiducia, oppure
 * "Solo io" senza password), fatto. Ridotto da 5 step — lo step dei permessi è stato
 * rimosso perché ormai ridondante: i permessi si chiedono, con spiegazione,
 * al primo tap sull'otter in Home se ancora mancanti (vedi
 * PermissionExplainerDialog in MainScreen.kt e
 * specs/home-and-settings/requirements.md "Permissions off Home"), non c'è
 * più bisogno di chiederli anche qui. Di conseguenza questo screen non ha
 * più bisogno di un resumeSignal: nessuno stato di sistema osservabile
 * dall'esterno resta da ricalcolare al ritorno da un'altra schermata.
 */
@Composable
fun OnboardingScreen(
    passwordManager: PasswordManager,
    onFinished: () -> Unit,
) {
    var currentIndex by rememberSaveable { mutableIntStateOf(0) }
    // Nessuna scelta all'inizio: "Avanti" si accende quando se ne fa una.
    // Prima la persona di fiducia era l'unica strada, e chi installa da solo
    // leggeva "Passa il telefono a una persona di fiducia" e si fermava.
    var keyHolder by rememberSaveable { mutableStateOf<KeyHolder?>(null) }
    val slowExitMinutes = remember { SlowExitManager.DEFAULT_WAIT_MINUTES }
    val steps = steps(keyHolder)
    val currentStep = steps[currentIndex.coerceAtMost(steps.lastIndex)]

    var passwordError by remember { mutableStateOf<String?>(null) }
    var partnerName by rememberSaveable { mutableStateOf("") }
    // Le password restano `remember`, non `rememberSaveable`: lo stato
    // salvato finisce in un Bundle fuori dal nostro controllo, e la password
    // in chiaro non si conserva da nessuna parte. Se l'Activity viene
    // ricreata (tema scuro, testo più grande) si riscrivono.
    var password by remember { mutableStateOf("") }
    var passwordConfirm by remember { mutableStateOf("") }

    // Il tasto "Next" della tastiera passa al campo successivo invece di
    // chiudersi — segnalato: facilita il riempimento dei tre campi in fila
    // durante l'onboarding. `passwordFocusRequester`/`confirmFocusRequester`
    // sono gli unici due bersagli possibili (il nome è il primo campo, non
    // serve un requester per raggiungerlo).
    //
    // **Tentativo scartato**: sostituire i due `FocusRequester` con
    // `LocalFocusManager.moveFocus(FocusDirection.Next)`, dopo un report
    // ("su Samsung, con Gboard, Next non fa nulla") non riproducibile
    // sull'emulatore. Sembrava l'API più robusta — cammina l'albero del
    // focus invece di richiedere un bersaglio piazzato a mano — ma
    // verificato sull'emulatore ha un bug concreto e peggiore di quello
    // che doveva risolvere: dal campo password, `moveFocus(Next)` non
    // arriva al campo "Conferma password", arriva prima all'icona
    // "mostra password" dello stesso campo password (`trailingIcon` di
    // [PasswordOutlinedTextField], anch'essa un bersaglio di focus valido
    // per la ricerca direzionale) — confermato con `uiautomator dump`:
    // dopo il secondo "Next" il nodo con `focused="true"` è
    // `content-desc="Show password"`, non il campo successivo, tastiera
    // chiusa, nessun campo di testo a fuoco. Il primo salto (nome →
    // password, nessuna icona di mezzo) funzionava, il secondo no — motivo
    // per cui un test rapido su un solo hop può sembrare che funzioni.
    // Tornato ai due `FocusRequester`: mirano esattamente al campo voluto,
    // senza passare per una ricerca direzionale che può fermarsi su
    // qualunque altro elemento focusabile di mezzo.
    val passwordFocusRequester = remember { FocusRequester() }
    val confirmFocusRequester = remember { FocusRequester() }

    // .imePadding() sull'intera colonna (non solo sull'area scrollabile
    // interna) è ciò che tiene la riga Back/Next sopra la tastiera: senza,
    // sull'unico step con campi di testo (password) la tastiera copriva
    // Back/Next senza ridimensionare il layout, costringendo a chiuderla a
    // mano per proseguire — il "si perde il focus" segnalato.
    Column(modifier = Modifier.fillMaxSize().calmBackground().safeDrawingPadding().imePadding().pageWidth()) {
        StepIndicator(
            stepCount = steps.size,
            activeIndex = currentIndex,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 24.dp, bottom = 8.dp)
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = PageMargin, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            when (currentStep) {
                Step.INTRO -> {
                    StepBody(
                        // Stessa mascotte della Home ("Living Pond", vedi
                        // MainScreen.kt) invece di un'illustrazione dedicata:
                        // la prima cosa che l'utente vede in assoluto è così
                        // già l'otter che ritroverà a ogni apertura dell'app.
                        illustration = { OtterZenMark(markSize = 120.dp) },
                        titleRes = R.string.onb1_title,
                        bodyRes = null,
                    )
                    // Tre righe invece di una frase sola sopra mezza pagina
                    // vuota: cosa succede in pausa, e che si può sempre uscire.
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.padding(top = 8.dp)) {
                        IntroRow(
                            icon = { Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(20.dp)) },
                            title = R.string.onb1_row1_title,
                            body = R.string.onb1_row1_body,
                        )
                        IntroRow(
                            icon = { Icon(Icons.Default.Notifications, contentDescription = null, modifier = Modifier.size(20.dp)) },
                            title = R.string.onb1_row2_title,
                            body = R.string.onb1_row2_body,
                        )
                        IntroRow(
                            icon = { Icon(painterResource(R.drawable.ic_hourglass), contentDescription = null, modifier = Modifier.size(20.dp)) },
                            title = R.string.onb1_row3_title,
                            body = R.string.onb1_row3_body,
                        )
                    }
                }
                Step.KEY -> {
                    StepBody(
                        // L'otter anche qui: la mascotte dà ai tre passi la
                        // stessa faccia invece di tre illustrazioni diverse.
                        illustration = { OtterZenMark(markSize = 96.dp) },
                        titleRes = R.string.onb_key_title,
                        bodyRes = null,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 16.dp)) {
                        ChoiceCard(
                            title = stringResource(R.string.onb_key_partner),
                            body = stringResource(R.string.onb_key_partner_body),
                            selected = keyHolder == KeyHolder.PARTNER,
                            onClick = { keyHolder = KeyHolder.PARTNER; passwordError = null },
                        )
                        ChoiceCard(
                            title = stringResource(R.string.onb_key_solo),
                            body = pluralStringResource(R.plurals.onb_key_solo_body, slowExitMinutes, slowExitMinutes),
                            selected = keyHolder == KeyHolder.SOLO,
                            onClick = { keyHolder = KeyHolder.SOLO; passwordError = null },
                        )
                    }
                    // Sempre visibile: chi non ha una persona di fiducia deve
                    // sapere subito che l'app funziona lo stesso.
                    OnboardingNote(R.string.onb_solo_note)
                }
                Step.PASSWORD -> {
                    StepBody(
                        illustration = { OtterZenMark(markSize = 96.dp) },
                        titleRes = R.string.onb_password_title,
                        bodyRes = R.string.onb4_body,
                        bodyBottomPadding = 8.dp,
                    )
                    // L'uscita lenta (accesa di default, specs/slow-exit/):
                    // chi tiene la password deve saperlo qui.
                    OnboardingNote(R.string.onboarding_slow_exit_note, bottom = 16.dp)

                    CalmTextField(
                        value = partnerName,
                        onValueChange = { partnerName = it },
                        label = stringResource(R.string.hint_partner_name),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        keyboardActions = KeyboardActions(
                            onNext = { passwordFocusRequester.requestFocus() }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp)
                    )

                    PasswordOutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = stringResource(R.string.hint_new_password),
                        imeAction = ImeAction.Next,
                        keyboardActions = KeyboardActions(
                            onNext = { confirmFocusRequester.requestFocus() }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(passwordFocusRequester)
                            .padding(bottom = 10.dp)
                    )

                    PasswordOutlinedTextField(
                        value = passwordConfirm,
                        onValueChange = { passwordConfirm = it },
                        label = stringResource(R.string.hint_confirm_password),
                        // Solo `imeAction = Done` (etichetta del tasto,
                        // niente `onNext`/campo successivo — è l'ultimo),
                        // senza un `onDone` custom: un `clearFocus()`
                        // esplicito qui, con o senza `force = true`,
                        // rimandava il fuoco al campo nome invece di
                        // chiudere la tastiera — verificato sull'emulatore.
                        // Il comportamento di default del tasto Done
                        // (chiude la tastiera, lascia il fuoco dov'è) basta.
                        imeAction = ImeAction.Done,
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(confirmFocusRequester)
                    )

                    val error = passwordError
                    if (error != null) {
                        Text(
                            text = error,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp)
                        )
                    }
                }
                Step.DONE -> {
                    StepBody(
                        illustration = { OtterZenMark(markSize = 120.dp) },
                        titleRes = R.string.onb5_title,
                        bodyRes = R.string.onb5_body,
                        bodyBottomPadding = 12.dp
                    )
                    OnboardingNote(R.string.onb5_note)
                }
            }
        }

        // A tutta larghezza, una sotto l'altra invece che affiancate, ancorate
        // al fondo pagina (già così: la Column scrollabile sopra ha
        // weight(1f), vedi sopra) — su richiesta esplicita, applicata qui e
        // alla lobby Bluetooth host (vedi GroupPauseBluetoothLobbyHostScreen.kt),
        // non ai dialoghi Material3 con confirmButton/dismissButton, lasciati
        // affiancati. L'ordine è stato invertito su richiesta successiva:
        // **l'azione primaria (Next/Finish) è l'ultima**, non la prima — Back
        // sopra, Next/Finish sotto. Altezza 48.dp esplicita su entrambi: il
        // default M3 (`ButtonDefaults.MinHeight`) è 40.dp, sotto il target
        // minimo di tocco raccomandato (48dp, Material Design/WCAG 2.5.5).
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PageMargin, vertical = 24.dp),
            // `spacedBy` e non `.padding(top = 8.dp)` sul secondo bottone:
            // applicato *dopo* `.height(48.dp)` nella catena di modifier, il
            // padding veniva "mangiato" dentro l'altezza già fissata invece
            // di aggiungersi sopra — misurato 40dp invece di 48dp
            // sull'emulatore. Lo spazio fra i due va sulla Column, e con un
            // solo bottone (step 0, niente Back) non lascia comunque spazio
            // fantasma perché non ha nulla da distanziare.
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val passwordTooShortText = stringResource(R.string.password_too_short)
            val passwordsDontMatchText = stringResource(R.string.passwords_dont_match)

            if (currentIndex > 0) {
                OutlinedButton(
                    contentPadding = CtaPadding,
                    onClick = { currentIndex -= 1 },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.onb_back))
                }
            }

            Button(
                contentPadding = CtaPadding,
                onClick = {
                    // Step password: validazione obbligatoria solo all'uscita
                    // dallo step, non a ogni carattere digitato.
                    if (currentStep == Step.KEY && keyHolder == KeyHolder.SOLO) {
                        passwordManager.chooseSolo()
                    } else if (currentStep == Step.PASSWORD) {
                        val error = when {
                            password.length < 4 -> passwordTooShortText
                            password != passwordConfirm -> passwordsDontMatchText
                            else -> null
                        }
                        if (error != null) {
                            passwordError = error
                            return@Button
                        }
                        passwordManager.setPassword(password, partnerName)
                        passwordError = null
                    }

                    if (currentIndex < steps.lastIndex) {
                        currentIndex += 1
                    } else {
                        onFinished()
                    }
                },
                // Sul passo della chiave, "Avanti" solo dopo una scelta.
                enabled = currentStep != Step.KEY || keyHolder != null,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Text(
                    stringResource(
                        if (currentStep == Step.DONE) R.string.onb_finish else R.string.onb_next
                    )
                )
            }
        }
    }
}

/**
 * Indicatore a pallini dello step corrente: i drawable esistenti
 * (dot_active/dot_inactive) sono forme piatte statiche (uno <shape> ovale
 * con un solo colore fisso, non uno StateListDrawable con stato isSelected
 * come i theme_dot_* usati da MainScreen), quindi una riproduzione nativa
 * Compose è più semplice dell'interop AndroidView vista lì.
 */
@Composable
private fun StepIndicator(
    stepCount: Int,
    activeIndex: Int,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.Center
    ) {
        repeat(stepCount) { index ->
            Column(modifier = Modifier.padding(horizontal = 4.dp)) {
                // Stessa coppia di colori semantici usata dal resto delle schermate
                // migrate (titolo/accento = primary, testo secondario = onSurface),
                // al posto dei due colori statici hardcoded @color/pause_accent /
                // @color/pause_on_background_secondary usati dai drawable XML
                // originali — così l'indicatore segue il tema (Sage/Lavender/
                // Terracotta) scelto dall'utente invece di restare sempre verde.
                // Gli inattivi tenui: pieni in onSurface erano neri e quasi
                // indistinguibili dall'attivo (verde scuro). L'attivo è anche
                // più largo, così non dipende solo dal colore.
                val active = index == activeIndex
                val color = if (active) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f)
                }
                Column(
                    modifier = Modifier
                        .size(width = if (active) 20.dp else 8.dp, height = 8.dp)
                        .clip(CircleShape)
                        .background(color)
                ) {}
            }
        }
    }
}

/** Una riga piccola sotto il testo di uno step: una nota, non un paragrafo. */
@Composable
private fun OnboardingNote(textRes: Int, bottom: Dp = 6.dp) {
    Text(
        text = boldAnnotatedString(stringResource(textRes)),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.muted(0.65f),
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(bottom = bottom),
    )
}

@Composable
private fun StepBody(
    titleRes: Int,
    bodyRes: Int?,
    illustration: @Composable () -> Unit,
    bodyBottomPadding: Dp = 0.dp,
) {
    illustration()
    Spacer(modifier = Modifier.height(24.dp))
    Text(
        text = stringResource(titleRes),
        fontSize = 26.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(bottom = 16.dp)
    )
    if (bodyRes != null) Text(
        text = boldAnnotatedString(stringResource(bodyRes)),
        color = MaterialTheme.colorScheme.onBackground,
        textAlign = TextAlign.Center,
        fontSize = 16.sp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = bodyBottomPadding)
    )
}

/** Una riga del primo passo: icona in un cerchio, titolo e una riga di spiegazione. */
@Composable
private fun IntroRow(icon: @Composable () -> Unit, title: Int, body: Int) {
    Row(verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth()) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)),
        ) {
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.primary) { icon() }
        }
        Column(modifier = Modifier.padding(start = 14.dp).weight(1f)) {
            Text(
                text = stringResource(title),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = stringResource(body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.muted(0.75f),
            )
        }
    }
}

/**
 * Una delle due scelte del passo della chiave: una card selezionabile, con
 * il bordo pieno quando è scelta. Per TalkBack è un radio button.
 */
@Composable
private fun ChoiceCard(title: String, body: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) colors.primary.copy(alpha = 0.10f) else colors.onSurface.copy(alpha = 0.04f))
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) colors.primary else colors.onSurface.copy(alpha = 0.12f),
                shape = RoundedCornerShape(16.dp),
            )
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) colors.primary else colors.onBackground,
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.muted(0.75f),
        )
    }
}

/**
 * Evidenzia in grassetto il testo racchiuso tra <b> e </b> in una string
 * resource (scritti come &lt;b&gt;/&lt;/b&gt; in strings.xml così che
 * getString() li restituisca come testo letterale invece di scartarli, come
 * farebbe con i tag di styling nativi di Android). Basta questo parsing
 * minimale — non serve un parser HTML completo — per evidenziare una singola
 * frase chiave per step di onboarding.
 */
internal fun boldAnnotatedString(text: String): AnnotatedString {
    val openTag = "<b>"
    val closeTag = "</b>"
    return buildAnnotatedString {
        var index = 0
        while (index < text.length) {
            val openIndex = text.indexOf(openTag, index)
            if (openIndex == -1) {
                append(text.substring(index))
                break
            }
            append(text.substring(index, openIndex))
            val closeIndex = text.indexOf(closeTag, openIndex)
            if (closeIndex == -1) {
                append(text.substring(openIndex + openTag.length))
                break
            }
            pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
            append(text.substring(openIndex + openTag.length, closeIndex))
            pop()
            index = closeIndex + closeTag.length
        }
    }
}


