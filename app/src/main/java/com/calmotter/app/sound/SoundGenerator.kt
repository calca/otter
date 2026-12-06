package com.calmotter.app.sound

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Genera i campioni PCM (16 bit, mono) di un [RelaxSound]. Puro Kotlin, senza
 * Android: si prova su JVM. Tiene solo lo stato dei filtri fra un blocco e
 * l'altro, quindi il flusso non si ripete mai in modo udibile.
 */
class SoundGenerator(private val sound: RelaxSound, seed: Int = Random.nextInt()) {

    private val random = Random(seed)
    private var t = 0L // campioni generati finora

    private var brown = 0.0
    // Pioggia: rumore rosa (tre poli), due passa-basso, un passa-alto contro la
    // deriva, il livello che si sposta piano verso un bersaglio, le gocce.
    private var pink0 = 0.0
    private var pink1 = 0.0
    private var pink2 = 0.0
    private var rainLow1 = 0.0
    private var rainLow2 = 0.0
    private var rainDc = 0.0
    private var rainLevel = 0.85
    private var rainTarget = 0.85
    private var dropEnv = 0.0
    private var drop = 0.0
    private var foam = 0.0

    /** Riempie [buffer] con i prossimi campioni. */
    fun fill(buffer: ShortArray) {
        for (i in buffer.indices) {
            val v = when (sound) {
                RelaxSound.OFF -> 0.0
                RelaxSound.BROWN -> brownSample() * 0.9
                RelaxSound.RAIN -> rainSample()
                RelaxSound.WAVES -> waveSample()
                RelaxSound.DRONE -> droneSample()
            }
            buffer[i] = (v.coerceIn(-1.0, 1.0) * Short.MAX_VALUE * HEADROOM).toInt().toShort()
            t++
        }
    }

    private fun white() = random.nextDouble() * 2 - 1

    // Rumore bruno: rumore bianco integrato con perdita, poi riportato a livello.
    private fun brownSample(): Double {
        brown = (brown + 0.02 * white()) / 1.02
        return brown * 3.5
    }

    // Pioggia fitta e morbida: rumore rosa scurito da due passa-basso (niente
    // fruscio acuto, che stancava), un livello che cambia piano ogni ~3 s e
    // tante gocce piccole e smussate invece di poche secche. Variante "A,
    // morbida" fra tre provate il 2026-12-06; resta da confermare a orecchio.
    private fun rainSample(): Double {
        val w = white()
        pink0 = 0.99765 * pink0 + w * 0.0990460
        pink1 = 0.96300 * pink1 + w * 0.2965164
        pink2 = 0.57000 * pink2 + w * 1.0526913
        val pink = (pink0 + pink1 + pink2 + w * 0.1848) * 0.25
        rainLow1 += RAIN_BODY * (pink - rainLow1)
        rainLow2 += RAIN_BODY * (rainLow1 - rainLow2)
        rainDc += RAIN_DC * (rainLow2 - rainDc)
        val body = rainLow2 - rainDc
        if (t % (SAMPLE_RATE * 3L) == 0L) rainTarget = 0.7 + random.nextDouble() * 0.3
        rainLevel += RAIN_LEVEL * (rainTarget - rainLevel)
        if (random.nextDouble() < DROPS_PER_SECOND / SAMPLE_RATE) {
            dropEnv = maxOf(dropEnv, 0.3 + random.nextDouble() * 0.7)
        }
        drop += RAIN_DROP * (dropEnv * white() - drop)
        dropEnv *= 0.9975
        return (body * rainLevel + drop * 0.5) * 0.45
    }

    // Onde: rumore bruno sotto un'onda lenta, con un velo di schiuma sulla cresta.
    private fun waveSample(): Double {
        val phase = 2 * PI * t / (SAMPLE_RATE * WAVE_PERIOD_SECONDS)
        val swell = (1 + sin(phase)) / 2
        val env = 0.15 + 0.85 * swell * swell
        foam += 0.4 * (white() - foam)
        val crest = env * env * env * env
        return brownSample() * env * 0.9 + foam * crest * 0.18
    }

    // Drone: tre note basse appena scordate, con il volume che respira piano.
    private fun droneSample(): Double {
        val sec = t.toDouble() / SAMPLE_RATE
        val a = sin(2 * PI * 55.0 * sec) * (0.6 + 0.4 * sin(2 * PI * sec / 13.0))
        val b = sin(2 * PI * 82.6 * sec) * (0.6 + 0.4 * sin(2 * PI * sec / 11.0 + 1.0))
        val c = sin(2 * PI * 110.4 * sec) * (0.5 + 0.5 * sin(2 * PI * sec / 7.0 + 2.0))
        return (a * 0.5 + b * 0.3 + c * 0.2) * 0.8
    }

    companion object {
        const val SAMPLE_RATE = 22_050
        private const val WAVE_PERIOD_SECONDS = 10.0
        // Un po' sotto il massimo: nessuna saturazione, volume al sistema.
        private const val HEADROOM = 0.7

        /** Coefficiente di un filtro a un polo con taglio a [hz]. */
        private fun onePole(hz: Double) = 1 - exp(-2 * PI * hz / SAMPLE_RATE)
        private val RAIN_BODY = onePole(900.0)
        private val RAIN_DROP = onePole(2200.0)
        private val RAIN_LEVEL = onePole(0.15)
        private val RAIN_DC = onePole(30.0)
        private const val DROPS_PER_SECOND = 25.0
    }
}
