package com.calmotter.app.screenshots

import com.calmotter.app.PhraseManager
import com.calmotter.app.ui.screens.SettingsScreen
import androidx.compose.ui.res.stringResource
import androidx.compose.material3.Surface
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.ColumnScope
import com.calmotter.app.ui.screens.PasswordVerifyCard
import com.calmotter.app.ui.screens.SoundPicker
import com.calmotter.app.sound.RelaxSound
import com.calmotter.app.FloatingBubbleContent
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
import androidx.compose.ui.test.junit4.createComposeRule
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

        /** Il telefono degli screenshot test, rimpicciolito nella cornice. */
        private val PHONE_H = 891.dp
        private val PHONE_W = 411.dp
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
    private fun storeShot(name: String, caption: String, theme: AppTheme, screen: @Composable () -> Unit) {
        RuntimeEnvironment.setQualifiers("$uiLocale-w360dp-h640dp-xxhdpi")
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
                            autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = 31.sp, stepSize = 1.sp),
                            modifier = Modifier.fillMaxWidth().height(134.dp).padding(start = 24.dp, end = 24.dp, top = 36.dp),
                        )
                        // Ancorato in alto e libero di uscire dal fondo: senza
                        // `unbounded` la colonna lo centrerebbe, coprendo la didascalia.
                        Box(
                            modifier = Modifier.fillMaxWidth().weight(1f)
                                .wrapContentHeight(Alignment.Top, unbounded = true),
                            contentAlignment = Alignment.TopCenter,
                        ) { Phone(scale = 0.72f, screenHeight = PHONE_H, screen = screen) }
                    }
                }
            }
        }
        save(name, File("../docs/store/screenshots/$lang"))
    }

    /**
     * La schermata vera, grande come un telefono, rimpicciolita dentro una
     * cornice. Alta quanto il telefono vero e non meno: la Home e la pausa
     * ancorano l'otter all'altezza dello schermo, e sotto le ~890dp lo
     * spostano (vedi OtterAnchoredScreen). Il fondo esce dall'immagine.
     */
    @Composable
    private fun Phone(scale: Float, screenHeight: Dp, screen: @Composable () -> Unit) {
        val bezel = 7.dp
        val w: Dp = PHONE_W * scale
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
                        .requiredSize(PHONE_W, screenHeight)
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

    @Test
    fun s2Home() {
        val historyManager = SessionHistoryManager.getInstance(context)
        history.forEach { historyManager.add(it) }
        storeShot(
            "02-home.png",
            t("Tocca l'otter,\nscegli quanto", "Tap the otter,\npick how long", "Toca la nutria,\nelige cuánto",
                "Touchez la loutre,\nchoisissez la durée", "Tipp auf den Otter,\nwähl die Dauer",
                "Toque na lontra,\nescolha quanto", "カワウソをタップ、\n時間を選ぶだけ", "点一下水獭，\n选好时长"),
            AppTheme.SAGE,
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

    @Test
    fun s1Block() {
        // Con la pioggia: sotto la frase compare "Pioggia · accesa".
        AllowedAppsManager.getInstance(context).setGeneralSound(RelaxSound.RAIN)
        SessionManager.getInstance(context).startSession(60)
        // La prima: dice cosa fa l'app. Nel dicembre 2026 solo l'1,8% di chi
        // vedeva l'app su Play apriva la scheda (docs/store/listing.md).
        storeShot(
            "01-pause.png",
            t("App bloccate,\nnotifiche zitte", "Apps blocked,\nnotifications quiet", "Apps bloqueadas,\nmóvil en silencio",
                "Applis bloquées,\ntéléphone muet", "Apps gesperrt,\nHandy stumm", "Apps bloqueados,\ncelular em silêncio",
                "アプリを止めて、\n通知も静かに", "应用停下，\n通知安静"),
            AppTheme.STILL_WATER,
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

    /** La scelta del suono, come nel dialogo delle Impostazioni, con la pioggia scelta. */
    @Test
    fun s3Sound() = storeShot("03-sound.png", t("Pioggia, onde\no silenzio", "Rain, waves\nor silence", "Lluvia, olas\no silencio", "Pluie, vagues\nou silence",
        "Regen, Wellen\noder Stille", "Chuva, ondas\nou silêncio", "雨、波、\nそれとも静寂", "雨声、海浪，\n或是安静"), AppTheme.DUSK_SAND) {
        DialogOver {
            Text(stringResource(R.string.relax_sound_label), style = MaterialTheme.typography.headlineSmall)
            Text(
                stringResource(R.string.relax_sound_dialog_body),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 16.dp, bottom = 12.dp),
            )
            SoundPicker(selected = RelaxSound.RAIN, allowDefault = false, onChange = {}, showLabel = false, onPreview = {})
        }
    }

    /**
     * La bolla sopra un'app consentita durante una pausa. L'app sotto è
     * uno schizzo neutro (blocchi grigi), non un'app vera: conta la bolla.
     */
    @Test
    fun s6Bubble() = storeShot("06-bubble.png", t("Il tempo che resta,\nsopra le altre app", "Time left,\nover other apps", "El tiempo que queda,\nsobre otras apps",
        "Le temps restant,\nau-dessus des applis", "Die Restzeit,\nüber anderen Apps", "O tempo que resta,\nsobre outros apps",
        "残り時間を\n他のアプリの上に", "剩余时间，\n悬浮在应用之上"), AppTheme.STILL_WATER) {
        Box(modifier = Modifier.fillMaxSize().background(Color(0xFFF3F4F6))) {
            Column(modifier = Modifier.fillMaxSize().padding(top = 48.dp, start = 20.dp, end = 20.dp)) {
                Box(Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(26.dp)).background(Color(0xFFE2E5EA)))
                Box(Modifier.padding(top = 20.dp).fillMaxWidth().height(260.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xFFDCE6DF)))
                repeat(4) {
                    Row(modifier = Modifier.padding(top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(44.dp).clip(CircleShape).background(Color(0xFFE2E5EA)))
                        Column(Modifier.padding(start = 14.dp)) {
                            Box(Modifier.width(170.dp).height(14.dp).clip(RoundedCornerShape(7.dp)).background(Color(0xFFD5D9DF)))
                            Box(Modifier.padding(top = 8.dp).width(110.dp).height(12.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xFFE2E5EA)))
                        }
                    }
                }
            }
            // Un po' più grande del vero (1,3x): Play mostra gli screenshot piccoli.
            Box(modifier = Modifier.align(Alignment.TopEnd).padding(top = 230.dp, end = 18.dp).graphicsLayer(scaleX = 1.3f, scaleY = 1.3f)) {
                FloatingBubbleContent("45 min")
            }
        }
    }

    /** "Sblocca" con le altre vie d'uscita: l'attesa di 10 minuti e l'emergenza. */
    @Test
    fun s7WayOut() {
        SessionManager.getInstance(context).startSession(60)
        storeShot("07-way-out.png", t("Un'uscita\nc'è sempre", "There's always\na way out", "Siempre hay\nuna salida", "Il y a toujours\nune sortie",
            "Es gibt immer\neinen Ausweg", "Sempre há\numa saída", "出口は\nいつでもある", "总有\n出路"), AppTheme.SAGE) {
            Box(modifier = Modifier.fillMaxSize()) {
                BlockScreen(
                    sessionManager = SessionManager.getInstance(context),
                    passwordManager = PasswordManager.getInstance(context),
                    phraseText = null,
                    onExpiredImmediately = {},
                    onExpiredNaturally = {},
                    onUnlocked = {},
                )
                Box(
                    modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.32f)).padding(horizontal = 24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    PasswordVerifyCard(
                        passwordManager = PasswordManager.getInstance(context),
                        title = stringResource(R.string.unlock),
                        confirmLabel = stringResource(R.string.unlock),
                        onDismiss = {},
                        onVerified = {},
                        message = null,
                        onSlowExit = {},
                        slowExitMinutes = 10,
                        onEmergency = {},
                    )
                }
            }
        }
    }

    /** Un dialogo come quelli dell'app, sopra la pagina velata. */
    @Composable
    private fun DialogOver(content: @Composable ColumnScope.() -> Unit) {
        Box(
            modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        ) {
            // Sotto, la pagina da cui si apre: le Impostazioni.
            SettingsScreen(
                currentTheme = AppTheme.DUSK_SAND,
                partnerName = null,
                passwordManager = PasswordManager.getInstance(context),
                phraseManager = PhraseManager.getInstance(context),
                resumeSignal = 0,
                isAccessibilityServiceEnabled = { true },
                isDndAccessGranted = { true },
                onGrantAccessibility = {},
                onGrantDnd = {},
                onPickTheme = {},
                onManageAppsVerified = {},
                onChangePassword = {},
            )
            Box(
                modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.32f)).padding(horizontal = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Column(modifier = Modifier.fillMaxWidth().padding(24.dp)) {
                        content()
                        Text(
                            stringResource(R.string.close),
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.align(Alignment.End).padding(top = 20.dp),
                        )
                    }
                }
            }
        }
    }

    @Test
    fun s4Together() = storeShot("04-together.png", t("Una pausa insieme,\ncon un tocco", "Pause together,\nwith one tap", "Una pausa juntos,\ncon un toque",
        "Une pause ensemble,\nd'un geste", "Gemeinsam pausieren,\nmit einem Tipp", "Uma pausa juntos,\ncom um toque",
        "みんなで休憩、\nワンタップで", "一起暂停，\n一碰即可"), AppTheme.DAWN_CLAY) {
        QuickTogetherReaderScreen(durationMinutes = 60, activityId = 16, message = null, onAnotherActivity = {}, onOtherWays = {}, onBack = {})
    }

    @Test
    fun s5Schedules() = storeShot("05-schedules.png", t("Pause che partono\nda sole", "Pauses that start\non their own", "Pausas que empiezan\nsolas",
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
