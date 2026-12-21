package com.calmotter.app.screenshots

import com.calmotter.app.PhraseManager
import com.calmotter.app.ui.screens.SettingsScreen
import androidx.compose.ui.res.stringResource
import androidx.compose.material3.Surface
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.ColumnScope
import com.calmotter.app.ui.screens.OnboardingScreen
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.calmotter.app.ui.screens.SoundPicker
import com.calmotter.app.sound.RelaxSound
import com.calmotter.app.R
import com.calmotter.app.AllowedAppsManager
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.unit.em
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.core.app.ApplicationProvider
import com.calmotter.app.AppTheme
import com.calmotter.app.CalmCountdown
import com.calmotter.app.EndReason
import com.calmotter.app.Mood
import com.calmotter.app.PasswordManager
import com.calmotter.app.ScheduledPause
import com.calmotter.app.SessionHistoryManager
import com.calmotter.app.SessionManager
import com.calmotter.app.SessionRecord
import com.calmotter.app.installFakeAndroidKeyStore
import com.calmotter.app.ui.mascot.OtterZenMark
import com.calmotter.app.ui.screens.BlockScreen
import com.calmotter.app.ui.screens.HistoryScreen
import com.calmotter.app.ui.screens.MainScreen
import com.calmotter.app.ui.screens.QuickTogetherReaderScreen
import com.calmotter.app.ui.screens.ScheduledPausesScreen
import com.calmotter.app.ui.theme.CalmOtterTheme
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random

/**
 * Le immagini della scheda di Google Play, in italiano e in inglese:
 * screenshot "da store" (didascalia in alto, la schermata vera dell'app in
 * una cornice di telefono) e l'immagine in evidenza. Le schermate sono le
 * stesse composable dell'app con dati finti, come negli screenshot test,
 * quindi si rigenerano dopo ogni cambio di grafica invece di rifare le
 * catture a mano sull'emulatore. Non è un controllo: gira solo su richiesta —
 * `./gradlew testStableDebugUnitTest --tests "*StoreScreenshotsTest*" -Pstore.graphics=true`.
 * Escono in docs/store/screenshots/<lingua>/ e docs/store/graphics/.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StoreScreenshotsTest(private val lang: String) {

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun params(): List<Array<Any>> =
            listOf("it", "en", "es", "fr", "de", "pt", "ja", "zh").map { arrayOf<Any>(it) }

    }

    /**
     * Dove finisce l'immagine e che apparecchio c'è dentro. Per i
     * pieghevoli Play Console chiede tre formati precisi: aperto 1:1
     * ([FOLD_SQUARE], 1600x1600), aperto 4:3 ([FOLD_LANDSCAPE], 2048x1536)
     * e lo schermo esterno da chiuso, 10:16 ([FOLD_OUTER], 1200x1920).
     * Non c'è un tipo per i pieghevoli nell'API di Play: si caricano dalla
     * Console. [PHONE]:
     * 1080x1920, la fila del telefono (il telefono a 0,8: Play mostra gli
     * screenshot piccoli, e a 0,72 il testo dentro l'app non si leggeva).
     * Il pieghevole aperto è 673x841dp, come il Pixel 9 Pro Fold.
     */
    private enum class ShotFormat(
        val qualifiers: String, val deviceW: Dp, val deviceH: Dp, val scale: Float,
        val maxCaption: Int, val captionHeight: Dp, val dir: String,
    ) {
        PHONE("w360dp-h640dp-xxhdpi", 411.dp, 891.dp, 0.8f, 31, 134.dp, "screenshots"),
        FOLD_SQUARE("w800dp-h800dp-xhdpi", 673.dp, 841.dp, 0.95f, 40, 160.dp, "screenshots-fold"),
        FOLD_LANDSCAPE("w1024dp-h768dp-xhdpi", 841.dp, 673.dp, 0.95f, 40, 160.dp, "screenshots-fold"),
        FOLD_OUTER("w600dp-h960dp-xhdpi", 411.dp, 891.dp, 1.2f, 36, 170.dp, "screenshots-fold"),
    }

    @get:Rule val compose = createComposeRule()
    private val context: Context = ApplicationProvider.getApplicationContext()

    /**
     * Una didascalia nella lingua della scheda. Le lingue in cui l'app non è
     * tradotta usano l'inglese finché manca la loro.
     */
    private fun t(
        it: String, en: String, es: String = en, fr: String = en, de: String = en,
        pt: String = en, ja: String = en, zh: String = en,
    ) = when (lang) {
        "it" -> it; "es" -> es; "fr" -> fr; "de" -> de; "pt" -> pt; "ja" -> ja; "zh" -> zh
        else -> en
    }

    /**
     * La lingua dell'app dentro la cornice: l'app è in italiano, inglese e
     * cinese, quindi le schede in spagnolo, francese, tedesco, portoghese e
     * giapponese mostrano l'app in inglese, come la vedrà chi la installa
     * (la scheda lo dice nell'ultimo paragrafo, "Lingua").
     */
    private val uiLocale = when (lang) {
        "it" -> "it"
        "zh" -> "zh-rCN"
        else -> "en"
    }

    /** Un testo che compare dentro l'app, nella lingua di [uiLocale]. */
    private fun ui(it: String, en: String, zh: String) = when (lang) {
        "it" -> it; "zh" -> zh; else -> en
    }

    @Before
    fun setUp() {
        assumeTrue(System.getProperty("store.graphics") == "true")
        installFakeAndroidKeyStore()
        CalmCountdown.random = Random(1)
        compose.mainClock.autoAdvance = false
    }

    private fun save(name: String, dir: File) {
        compose.mainClock.advanceTimeBy(4_000)
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        dir.mkdirs()
        File(dir, name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /**
     * 1080x1920 (9:16, il formato che Play preferisce per i telefoni).
     * Play li mostra piccoli, in fila: per questo il telefono è grande e
     * esce dal bordo in basso (niente fondo vuoto rimpicciolito), e ogni
     * schermata ha una delle quattro palette dell'app, così la fila non è
     * sei volte lo stesso verde.
     */
    private fun storeShot(
        name: String, caption: String, theme: AppTheme,
        prepare: () -> Unit = {},
        format: ShotFormat = ShotFormat.PHONE,
        screen: @Composable () -> Unit,
    ) {
        RuntimeEnvironment.setQualifiers("$uiLocale-${format.qualifiers}")
        compose.setContent {
            CalmOtterTheme(appTheme = theme) {
                val colors = MaterialTheme.colorScheme
                Box(modifier = Modifier.fillMaxSize().background(colors.primary)) {
                    // Gli anelli dello stagno, appena visibili dietro il telefono.
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val c = Offset(size.width / 2, size.height * 0.62f)
                        listOf(0.95f, 0.72f, 0.5f).forEach { r ->
                            drawCircle(colors.onPrimary.copy(alpha = 0.06f), radius = size.width * r, center = c, style = Stroke(1.5.dp.toPx()))
                        }
                        drawCircle(colors.onPrimary.copy(alpha = 0.04f), radius = size.width * 0.5f, center = c)
                    }
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        // Due righe al massimo: in tedesco, spagnolo e francese
                        // alcune didascalie a 31sp andavano a capo su tre e
                        // finivano sotto il telefono; così il carattere scende
                        // finché stanno.
                        BasicText(
                            caption,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                color = colors.onPrimary,
                                lineHeight = 1.16.em,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                            ),
                            maxLines = 2,
                            autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = format.maxCaption.sp, stepSize = 1.sp),
                            modifier = Modifier.fillMaxWidth().height(format.captionHeight).padding(start = 24.dp, end = 24.dp, top = 36.dp),
                        )
                        // Ancorato in alto e libero di uscire dal fondo: senza
                        // `unbounded` la colonna lo centrerebbe, coprendo la didascalia.
                        Box(
                            modifier = Modifier.fillMaxWidth().weight(1f)
                                .wrapContentHeight(Alignment.Top, unbounded = true),
                            contentAlignment = Alignment.TopCenter,
                        ) { Phone(scale = format.scale, screenWidth = format.deviceW, screenHeight = format.deviceH, screen = screen) }
                    }
                }
            }
        }
        prepare()
        save(name, File("../docs/store/${format.dir}/$lang"))
    }

    /**
     * La schermata vera, grande come un telefono, rimpicciolita dentro una
     * cornice. Alta quanto il telefono vero e non meno: la Home e la pausa
     * ancorano l'otter all'altezza dello schermo, e sotto le ~890dp lo
     * spostano (vedi OtterAnchoredScreen). Il fondo esce dall'immagine.
     */
    @Composable
    private fun Phone(scale: Float, screenWidth: Dp, screenHeight: Dp, screen: @Composable () -> Unit) {
        val bezel = 7.dp
        val w: Dp = screenWidth * scale
        val h: Dp = screenHeight * scale
        Box(
            modifier = Modifier
                .requiredSize(w + bezel * 2, h + bezel * 2)
                .clip(RoundedCornerShape(34.dp))
                .background(Color(0xFF1C2420))
                .padding(bezel),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(w, h)
                    .clip(RoundedCornerShape(27.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .requiredSize(screenWidth, screenHeight)
                        .graphicsLayer(scaleX = scale, scaleY = scale)
                        .background(MaterialTheme.colorScheme.background),
                ) { screen() }
            }
        }
    }

    private fun daysAgo(days: Long, hour: Int): Long =
        LocalDate.now().minusDays(days).atTime(hour, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private val history by lazy {
        listOf(
            SessionRecord(startTimeMs = daysAgo(0, 9), plannedMinutes = 60, effectiveMinutes = 60, completedNaturally = true,
                isGroupSession = true, companions = "Marta", activityId = 16, mood = Mood.CALM,
                note = ui("letto al parco", "read in the park", "在公园看书"), endReason = EndReason.NATURAL),
            SessionRecord(startTimeMs = daysAgo(1, 21), plannedMinutes = 45, effectiveMinutes = 45, completedNaturally = true,
                endReason = EndReason.NATURAL),
            SessionRecord(startTimeMs = daysAgo(2, 18), plannedMinutes = 60, effectiveMinutes = 60, completedNaturally = true,
                mood = Mood.CALM, endReason = EndReason.NATURAL),
            SessionRecord(startTimeMs = daysAgo(3, 20), plannedMinutes = 90, effectiveMinutes = 90, completedNaturally = true,
                isGroupSession = true, companions = "Marta\nLuca", activityId = 10, endReason = EndReason.NATURAL),
            SessionRecord(startTimeMs = daysAgo(4, 10), plannedMinutes = 30, effectiveMinutes = 30, completedNaturally = true,
                endReason = EndReason.NATURAL),
        )
    }

    @Test fun s2Home() = home()
    @Test fun f2Home() = home("02-open-4x3-home.png", ShotFormat.FOLD_LANDSCAPE)

    private fun home(name: String = "03-home.png", format: ShotFormat = ShotFormat.PHONE) {
        val historyManager = SessionHistoryManager.getInstance(context)
        history.forEach { historyManager.add(it) }
        storeShot(
            name,
            t("Tocca l'otter,\nscegli quanto", "Tap the otter,\npick how long", "Toca la nutria,\nelige cuánto",
                "Touchez la loutre,\nchoisissez la durée", "Tipp auf den Otter,\nwähl die Dauer",
                "Toque na lontra,\nescolha quanto", "カワウソをタップ、\n時間を選ぶだけ", "点一下水獭，\n选好时长"),
            AppTheme.SAGE,
            format = format,
        ) {
            MainScreen(
                resumeSignal = 0,
                sessionManager = SessionManager.getInstance(context),
                sessionHistoryManager = historyManager,
                isAccessibilityServiceEnabled = { true },
                isDndAccessGranted = { true },
                onGrantAccessibility = {},
                onGrantDnd = {},
                onHistory = {},
                onSettings = {},
                onQuickTogether = {},
                selectedDurationMinutes = 60,
                onSelectDuration = {},
                showPermissionDialog = false,
                onDismissPermissionDialog = {},
            )
        }
    }

    @Test fun s1Block() = hero()

    /**
     * La prima, rifatta il 2026-12-19 per fare impressione: una promessa
     * grande ("Metti giù il telefono"), sotto cosa succede davvero, e il
     * telefono con la pausa inquadrata sull'otter e sul tempo che resta
     * (la parte alta della schermata è vuota per scelta, e nella miniatura
     * di Play sembrava un telefono spento). Le versioni da pieghevole
     * restano [pause].
     */
    private fun hero() {
        AllowedAppsManager.getInstance(context).setGeneralSound(RelaxSound.RAIN)
        SessionManager.getInstance(context).startSession(60)
        val format = ShotFormat.PHONE
        RuntimeEnvironment.setQualifiers("$uiLocale-${format.qualifiers}")
        val title = t("Metti giù\nil telefono", "Put the phone\ndown", "Deja el móvil\na un lado", "Posez\nle téléphone",
            "Leg das Handy\nweg", "Largue\no celular", "スマホを\n置こう", "放下\n手机")
        val sub = t("Le app si fermano, le notifiche tacciono. Chiamate e sveglie passano.",
            "Apps stop, notifications go quiet. Calls and alarms still get through.",
            "Las apps se detienen y las notificaciones callan. Llamadas y alarmas pasan.",
            "Les applis s'arrêtent, les notifications se taisent. Appels et alarmes passent.",
            "Apps halten an, Benachrichtigungen schweigen. Anrufe und Wecker kommen durch.",
            "Os apps param e as notificações silenciam. Chamadas e alarmes passam.",
            "アプリは止まり、通知は静かに。\n電話とアラームは届きます。",
            "应用停下，通知安静。\n来电和闹钟照常。")
        compose.setContent {
            CalmOtterTheme(appTheme = AppTheme.STILL_WATER) {
                val colors = MaterialTheme.colorScheme
                Box(modifier = Modifier.fillMaxSize().background(colors.primary)) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val c = Offset(size.width / 2, size.height * 0.68f)
                        listOf(1.1f, 0.85f, 0.6f).forEach { r ->
                            drawCircle(colors.onPrimary.copy(alpha = 0.07f), radius = size.width * r, center = c, style = Stroke(1.5.dp.toPx()))
                        }
                    }
                    Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                        BasicText(
                            title,
                            style = MaterialTheme.typography.displaySmall.copy(
                                color = colors.onPrimary, fontWeight = FontWeight.ExtraBold,
                                lineHeight = 1.08.em, textAlign = TextAlign.Center,
                            ),
                            maxLines = 2,
                            autoSize = TextAutoSize.StepBased(minFontSize = 28.sp, maxFontSize = 46.sp, stepSize = 1.sp),
                            modifier = Modifier.fillMaxWidth().height(140.dp).padding(start = 20.dp, end = 20.dp, top = 34.dp),
                        )
                        BasicText(
                            sub,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                color = colors.onPrimary.copy(alpha = 0.88f), lineHeight = 1.3.em, textAlign = TextAlign.Center,
                            ),
                            maxLines = 3,
                            autoSize = TextAutoSize.StepBased(minFontSize = 13.sp, maxFontSize = 17.sp, stepSize = 0.5.sp),
                            modifier = Modifier.fillMaxWidth().height(74.dp).padding(start = 36.dp, end = 36.dp, top = 8.dp),
                        )
                        Box(
                            modifier = Modifier.fillMaxWidth().weight(1f).padding(top = 14.dp)
                                .wrapContentHeight(Alignment.Top, unbounded = true),
                            contentAlignment = Alignment.TopCenter,
                        ) {
                            Phone(scale = 0.8f, screenWidth = format.deviceW, screenHeight = format.deviceH) {
                                // Inquadra l'otter e il tempo: la parte alta vuota esce dal telefono.
                                Box(modifier = Modifier.fillMaxSize().offset(y = (-150).dp)) {
                                    BlockScreen(
                                        sessionManager = SessionManager.getInstance(context),
                                        passwordManager = PasswordManager.getInstance(context),
                                        phraseText = ui("“Guarda fuori dalla finestra. Il mondo è ancora lì.”",
                                            "“Look out the window. The world is still there.”", "“看看窗外，世界还在那里。”"),
                                        onExpiredImmediately = {},
                                        onExpiredNaturally = {},
                                        onUnlocked = {},
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        save("01-pause.png", File("../docs/store/${format.dir}/$lang"))
    }
    @Test fun f1Pause() = pause("01-open-1x1-pause.png", ShotFormat.FOLD_SQUARE)

    private fun pause(name: String = "01-pause.png", format: ShotFormat = ShotFormat.PHONE) {
        // Con la pioggia: sotto la frase compare "Pioggia · accesa".
        AllowedAppsManager.getInstance(context).setGeneralSound(RelaxSound.RAIN)
        SessionManager.getInstance(context).startSession(60)
        // La prima: dice cosa fa l'app. Nel dicembre 2026 solo l'1,8% di chi
        // vedeva l'app su Play apriva la scheda (docs/store/listing.md).
        storeShot(
            name,
            t("App bloccate,\nnotifiche zitte", "Apps blocked,\nnotifications quiet", "Apps bloqueadas,\nmóvil en silencio",
                "Applis bloquées,\ntéléphone muet", "Apps gesperrt,\nHandy stumm", "Apps bloqueados,\ncelular em silêncio",
                "アプリを止めて、\n通知も静かに", "应用停下，\n通知安静"),
            AppTheme.STILL_WATER,
            format = format,
        ) {
            BlockScreen(
                sessionManager = SessionManager.getInstance(context),
                passwordManager = PasswordManager.getInstance(context),
                phraseText = ui("“Guarda fuori dalla finestra. Il mondo è ancora lì.”",
                    "“Look out the window. The world is still there.”", "“看看窗外，世界还在那里。”"),
                onExpiredImmediately = {},
                onExpiredNaturally = {},
                onUnlocked = {},
            )
        }
    }

    /**
     * La seconda (2026-12-19): la privacy, in vista. Su Play solo 1
     * visitatore su 12 installava, e il permesso di accessibilità è quello
     * che fa più paura. Il riquadro è l'informativa vera dell'app (stessi
     * testi di AccessibilityDisclosure, senza il primo paragrafo), sopra la Home oscurata: disegnato
     * qui in linea perché un AlertDialog vive in un'altra finestra e la
     * cattura non lo vedrebbe. Dice anche che l'app non usa internet:
     * nel manifest unito non c'è il permesso INTERNET.
     */
    @Test
    fun s2Privacy() {
        val historyManager = SessionHistoryManager.getInstance(context)
        history.forEach { historyManager.add(it) }
        storeShot(
            "02-privacy.png",
            t("Niente account,\nniente internet", "No account,\nno internet", "Sin cuenta,\nsin internet",
                "Sans compte,\nsans internet", "Kein Konto,\nkein Internet", "Sem conta,\nsem internet",
                "アカウント不要、\nネットも使わない", "无需账号，\n也不联网"),
            AppTheme.DAWN_CLAY,
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                MainScreen(
                    resumeSignal = 0,
                    sessionManager = SessionManager.getInstance(context),
                    sessionHistoryManager = historyManager,
                    isAccessibilityServiceEnabled = { true },
                    isDndAccessGranted = { true },
                    onGrantAccessibility = {},
                    onGrantDnd = {},
                    onHistory = {},
                    onSettings = {},
                    onQuickTogether = {},
                    selectedDurationMinutes = 60,
                    onSelectDuration = {},
                    showPermissionDialog = false,
                    onDismissPermissionDialog = {},
                )
                Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.32f)))
                DisclosureCard(modifier = Modifier.align(Alignment.TopCenter).padding(top = 230.dp, start = 24.dp, end = 24.dp))
            }
        }
    }

    /** L'informativa sull'accessibilità come la disegna AlertDialog (M3). */
    @Composable
    private fun DisclosureCard(modifier: Modifier = Modifier) {
        val colors = MaterialTheme.colorScheme
        Surface(shape = RoundedCornerShape(28.dp), color = colors.surfaceContainerHigh, modifier = modifier) {
            Column(modifier = Modifier.padding(24.dp)) {
                Text(
                    stringResource(R.string.a11y_disclosure_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.onSurface,
                    modifier = Modifier.padding(bottom = 16.dp),
                )
                val body = MaterialTheme.typography.bodyMedium
                // Senza il primo paragrafo (a11y_disclosure_what), lungo: nella
                // miniatura di Play copriva la frase che conta.
                Text(stringResource(R.string.a11y_disclosure_not), style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.onSurface)
                Text(stringResource(R.string.a11y_disclosure_off), style = body, color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(top = 10.dp))
                Row(modifier = Modifier.fillMaxWidth().padding(top = 24.dp), horizontalArrangement = Arrangement.End) {
                    Text(stringResource(R.string.a11y_disclosure_decline), style = MaterialTheme.typography.labelLarge,
                        color = colors.primary, modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp))
                    Text(stringResource(R.string.a11y_disclosure_accept), style = MaterialTheme.typography.labelLarge,
                        color = colors.primary, modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp))
                }
            }
        }
    }

    /**
     * La scelta del suono, con la pioggia scelta. Da sola, sul fondo
     * dell'app: sopra le Impostazioni (com'è davvero) la schermata era
     * troppo piena per l'immagine piccola di Play.
     */
    @Test
    fun s3Sound() = storeShot("05-sound.png", t("Pioggia, onde\no silenzio", "Rain, waves\nor silence", "Lluvia, olas\no silencio", "Pluie, vagues\nou silence",
        "Regen, Wellen\noder Stille", "Chuva, ondas\nou silêncio", "雨、波、\nそれとも静寂", "雨声、海浪，\n或是安静"), AppTheme.DUSK_SAND) {
        Column(
            modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
                .padding(start = 28.dp, end = 28.dp, top = 110.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            OtterZenMark(markSize = 120.dp)
            Text(
                stringResource(R.string.relax_sound_label),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 28.dp),
            )
            Text(
                stringResource(R.string.relax_sound_dialog_body),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 12.dp, bottom = 24.dp),
            )
            SoundPicker(selected = RelaxSound.RAIN, allowDefault = false, onChange = {}, showLabel = false, onPreview = {})
        }
    }

    /**
     * Da soli o con qualcuno (1.10): il passo dell'onboarding "Chi tiene la
     * chiave?", con le due strade alla pari (nessuna scelta). Prima qui c'era il dialogo con la
     * password, che faceva sembrare la password obbligatoria.
     */
    @Test fun s3AloneOrTogether() = aloneOrTogether()
    @Test fun f3AloneOrTogether() = aloneOrTogether("03-folded-10x16-alone-or-together.png", ShotFormat.FOLD_OUTER)

    private fun aloneOrTogether(name: String = "04-alone-or-together.png", format: ShotFormat = ShotFormat.PHONE) = storeShot(
        name,
        t("Da solo\no con qualcuno", "On your own\nor with someone", "Solo\no en compañía", "Seul\nou à deux",
            "Allein\noder zu zweit", "Sozinho\nou com alguém", "ひとりでも、\n誰かとでも", "一个人，\n或和别人一起"),
        AppTheme.STILL_WATER,
        prepare = {
            compose.mainClock.autoAdvance = true
            compose.onNodeWithText(context.getString(R.string.onb_next)).performClick()
            compose.mainClock.autoAdvance = false
        },
        format = format,
    ) {
        OnboardingScreen(PasswordManager.getInstance(context), onFinished = {})
    }

    @Test
    fun s4Together() = storeShot("06-together.png", t("Una pausa insieme,\ncon un tocco", "Pause together,\nwith one tap", "Una pausa juntos,\ncon un toque",
        "Une pause ensemble,\nd'un geste", "Gemeinsam pausieren,\nmit einem Tipp", "Uma pausa juntos,\ncom um toque",
        "みんなで休憩、\nワンタップで", "一起暂停，\n一碰即可"), AppTheme.DAWN_CLAY) {
        QuickTogetherReaderScreen(durationMinutes = 60, activityId = 16, message = null, onAnotherActivity = {}, onOtherWays = {}, onBack = {})
    }

    @Test
    fun s5Schedules() = storeShot("07-schedules.png", t("Pause che partono\nda sole", "Pauses that start\non their own", "Pausas que empiezan\nsolas",
        "Des pauses qui\ndémarrent seules", "Pausen, die von\nselbst starten", "Pausas que começam\nsozinhas", "自動で始まる\n休憩", "自动开始的\n暂停"), AppTheme.SAGE) {
        ScheduledPausesScreen(
            schedules = listOf(
                ScheduledPause(id = 1, days = 0b0011111, startMinuteOfDay = 21 * 60, durationMinutes = 60),
                ScheduledPause(id = 2, days = 0b1000000, startMinuteOfDay = 9 * 60, durationMinutes = 120),
                ScheduledPause(id = 3, days = 0b0011111, startMinuteOfDay = 14 * 60, durationMinutes = 30, windowEndMinuteOfDay = 16 * 60),
                ScheduledPause(id = 4, days = 0b0100000, startMinuteOfDay = 10 * 60, durationMinutes = 180),
                ScheduledPause(id = 5, days = 0b1111111, startMinuteOfDay = 22 * 60 + 30, durationMinutes = 45),
            ),
            onToggle = {},
            onEdit = {},
        )
    }

    @Test
    fun s8History() = storeShot("08-history.png", t("La tua settimana,\na colpo d'occhio", "Your week,\nat a glance", "Tu semana,\nde un vistazo",
        "Votre semaine\nen un coup d'œil", "Deine Woche\nauf einen Blick", "Sua semana\nnum relance", "1週間を\nひと目で", "一周概况，\n一目了然"), AppTheme.DAWN_CLAY) {
        HistoryScreen(sessions = history, goal = null, onEditGoal = {}, now = System.currentTimeMillis())
    }

    /**
     * Immagine in evidenza 1024x500: l'otter nello stagno della Home, con la
     * frase della scheda. Niente telefono né schermate (quelle stanno negli
     * screenshot): Play la mostra piccola e a volte ritagliata, quindi poco
     * testo e il soggetto lontano dai bordi.
     */
    @Test
    fun featureGraphic() {
        RuntimeEnvironment.setQualifiers("$uiLocale-w1024dp-h500dp-mdpi")
        compose.setContent {
            CalmOtterTheme(appTheme = AppTheme.SAGE) { FeatureGraphic() }
        }
        save("feature-$lang.png", File("../docs/store/graphics"))
    }

    /**
     * Chiara di proposito: gli screenshot sono su fondi scuri, e accanto a
     * loro un'immagine chiara si distingue invece di confondersi.
     */
    @Composable
    private fun FeatureGraphic() {
        val colors = MaterialTheme.colorScheme
        // Centro dello stagno, in dp sull'immagine 1024x500.
        val pondX = 748.dp
        val pondY = 250.dp
        val otter = 190.dp

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.linearGradient(listOf(colors.background, lerp(colors.background, colors.secondary, 0.28f)))),
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val c = Offset(pondX.toPx(), pondY.toPx())
                val unit = otter.toPx()
                // Anelli larghi e tenui, come lo stagno della Home a riposo.
                listOf(2.6f to 0.025f, 2.0f to 0.035f, 1.5f to 0.045f, 1.1f to 0.06f).forEach { (r, a) ->
                    drawCircle(colors.primary.copy(alpha = a), radius = unit * r, center = c)
                }
                listOf(3.3f, 2.3f).forEach { r ->
                    drawCircle(colors.primary.copy(alpha = 0.12f), radius = unit * r, center = c, style = Stroke(1.5.dp.toPx()))
                }
                drawCircle(Color.White, radius = unit * 0.7f, center = c)
            }
            // Il disegno dell'otter occupa circa metà del suo riquadro: lo si
            // fa più grande dello stagno e lo si centra sul punto esatto.
            val mark = otter * 1.15f
            OtterZenMark(markSize = mark, modifier = Modifier.offset(x = pondX - mark / 2, y = pondY - mark / 2))
            Column(modifier = Modifier.align(Alignment.CenterStart).padding(start = 80.dp).width(470.dp)) {
                Text(
                    "CALM OTTER",
                    fontSize = 20.sp,
                    letterSpacing = 4.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.primary.copy(alpha = 0.7f),
                )
                Spacer(Modifier.height(18.dp))
                Text(
                    t("Metti giù\nil telefono,\ndi proposito.", "Put the\nphone down,\non purpose.", "Deja\nel móvil,\na propósito.",
                        "Posez\nle téléphone,\nexprès.", "Leg das\nHandy weg,\nmit Absicht.", "Largue\no celular,\nde propósito.",
                        "スマホを\n置こう、\n自分の意思で。", "放下手机，\n出于\n你的选择。"),
                    fontSize = 56.sp,
                    lineHeight = 62.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.primary,
                )
            }
        }
    }
}
