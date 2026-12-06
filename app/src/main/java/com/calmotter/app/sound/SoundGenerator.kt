package com.calmotter.app.sound

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Genera i campioni PCM (16 bit, mono) di un [RelaxSound]. Puro Kotlin, senza
 * Android: si prova su JVM. Tiene solo lo stato dei filtri fra un blocco e
 * l'altro, quindi il flusso non si ripete mai in modo udibile.
 *
 * Rifatti il 2026-12-06 dopo la prova della 1.1.0-rc1 ("non sono da relax"):
 * niente fruscio acuto, niente ritmi meccanici, movimento lento e
 * irregolare, livelli allineati (rms ~0.13). Prototipi ascoltati prima in
 * WAV; i valori sono quelli.
 */
class SoundGenerator(private val sound: RelaxSound, seed: Int = Random.nextInt()) {

    private val random = Random(seed)
    private var t = 0L // campioni generati finora

    private fun white() = random.nextDouble() * 2 - 1

    /** Riempie [buffer] con i prossimi campioni. */
    fun fill(buffer: ShortArray) {
        for (i in buffer.indices) {
            val v = when (sound) {
                RelaxSound.OFF -> 0.0
                RelaxSound.BROWN -> deepSample() * 0.72
                RelaxSound.RAIN -> rainSample() * 0.17
                RelaxSound.WAVES -> waveSample() * 0.3
                RelaxSound.DRONE -> droneSample() * 0.27
            }
            buffer[i] = (v.coerceIn(-1.0, 1.0) * Short.MAX_VALUE * HEADROOM).toInt().toShort()
            t++
        }
    }

    // --- Pioggia: rumore rosa scuro (due poli a 500 Hz), un brontolio lontano
    // sotto, poche gocce ovattate. Il livello si sposta piano ogni ~4 s.
    private val rainPink = Pink()
    private val rainLow1 = OnePole(500.0)
    private val rainLow2 = OnePole(500.0)
    private val rainDc = OnePole(25.0)
    private val rumble1 = OnePole(90.0)
    private val rumble2 = OnePole(90.0)
    private val dropLow = OnePole(1200.0)
    private val rainLevel = Drift(0.75, 1.0, everySeconds = 4.0, smoothHz = 0.12)
    private var dropEnv = 0.0

    private fun rainSample(): Double {
        val x = rainLow2(rainLow1(rainPink()))
        val body = x - rainDc(x)
        val rumble = rumble2(rumble1(rainPink())) * 2.2
        if (random.nextDouble() < DROPS_PER_SECOND / SAMPLE_RATE) {
            dropEnv = maxOf(dropEnv, 0.2 + random.nextDouble() * 0.4)
        }
        val drop = dropLow(dropEnv * white())
        dropEnv *= 0.9965
        return body * rainLevel() * 2.6 + rumble + drop * 0.35
    }

    // --- Onde: ogni onda ha la sua durata (9-15 s) e la sua altezza; sale in
    // un terzo del tempo e si ritira negli altri due. Il filtro si apre un
    // poco sulla cresta (la risacca), senza schiuma bianca.
    private val wavePink = Pink()
    private val waveDc = OnePole(20.0)
    private var waveStart = 0L
    private var waveLength = (SAMPLE_RATE * 12.0).toLong()
    private var waveHeight = 0.8
    private var waveLow1 = 0.0
    private var waveLow2 = 0.0

    private fun waveSample(): Double {
        var pos = (t - waveStart).toDouble() / waveLength
        if (pos >= 1) {
            waveStart = t
            waveLength = (SAMPLE_RATE * (9 + random.nextDouble() * 6)).toLong()
            waveHeight = 0.55 + random.nextDouble() * 0.45
            pos = 0.0
        }
        val e = if (pos < WAVE_RISE) {
            sin(pos / WAVE_RISE * PI / 2).let { it * it }
        } else {
            cos((pos - WAVE_RISE) / (1 - WAVE_RISE) * PI / 2).let { it * it }
        }
        val env = 0.12 + 0.88 * e * waveHeight
        val a = onePole(250 + 900 * e * waveHeight)
        waveLow1 += a * (wavePink() - waveLow1)
        waveLow2 += a * (waveLow1 - waveLow2)
        val y = waveLow2 - waveDc(waveLow2)
        return y * env * 3.2
    }

    // --- Rumore profondo (BROWN): rumore marrone più scuro, con un respiro
    // lentissimo del volume, come vento lontano.
    private var brown = 0.0
    private val deepLow = OnePole(350.0)
    private val deepDc = OnePole(15.0)
    private val deepLevel = Drift(0.7, 1.0, everySeconds = 6.0, smoothHz = 0.08)

    private fun deepSample(): Double {
        brown = (brown + 0.02 * white()) / 1.02
        val x = deepLow(brown)
        return (x - deepDc(x)) * 4.5 * deepLevel()
    }

    // --- Drone: un accordo caldo di La maggiore (La, Mi, La, Do#), ogni nota
    // doppia e appena scordata (battimenti lenti), un'armonica smorzata, il
    // volume di ogni nota che respira con un suo tempo. Sotto, un velo
    // d'aria (rumore rosa molto scuro).
    private val airPink = Pink()
    private val air1 = OnePole(300.0)
    private val air2 = OnePole(300.0)

    private fun droneSample(): Double {
        val sec = t.toDouble() / SAMPLE_RATE
        var v = 0.0
        for (i in DRONE_NOTES.indices) {
            val f = DRONE_NOTES[i]
            val amp = 0.55 + 0.45 * sin(2 * PI * DRONE_BREATH_HZ[i] * sec + DRONE_BREATH_PHASE[i])
            val tone = sin(2 * PI * f * sec) + sin(2 * PI * f * 1.003 * sec) + 0.18 * sin(2 * PI * 2 * f * sec)
            v += tone * DRONE_WEIGHTS[i] * amp
        }
        return v * 0.33 + air2(air1(airPink())) * 1.5
    }

    // --- Mattoni ---------------------------------------------------------------

    /** Rumore rosa economico (tre poli, Kellet). */
    private inner class Pink {
        private var b0 = 0.0
        private var b1 = 0.0
        private var b2 = 0.0
        operator fun invoke(): Double {
            val w = white()
            b0 = 0.99765 * b0 + w * 0.0990460
            b1 = 0.96300 * b1 + w * 0.2965164
            b2 = 0.57000 * b2 + w * 1.0526913
            return (b0 + b1 + b2 + w * 0.1848) * 0.25
        }
    }

    /** Passa-basso a un polo; `x - lp(x)` lo usa come passa-alto. */
    private class OnePole(hz: Double) {
        private val a = onePole(hz)
        private var y = 0.0
        operator fun invoke(x: Double): Double {
            y += a * (x - y)
            return y
        }
    }

    /** Un valore fra [lo] e [hi] che cambia bersaglio ogni [everySeconds] e ci scivola piano. */
    private inner class Drift(private val lo: Double, private val hi: Double, everySeconds: Double, smoothHz: Double) {
        private val every = (SAMPLE_RATE * everySeconds).toLong()
        private val a = onePole(smoothHz)
        private var target = (lo + hi) / 2
        private var y = target
        private var n = 0L
        operator fun invoke(): Double {
            if (n % every == 0L) target = lo + random.nextDouble() * (hi - lo)
            n++
            y += a * (target - y)
            return y
        }
    }

    companion object {
        const val SAMPLE_RATE = 22_050
        // Un po' sotto il massimo: nessuna saturazione, volume al sistema.
        private const val HEADROOM = 0.7

        private const val DROPS_PER_SECOND = 9.0
        private const val WAVE_RISE = 0.35
        private val DRONE_NOTES = doubleArrayOf(110.0, 164.81, 220.0, 277.18)
        private val DRONE_WEIGHTS = doubleArrayOf(0.42, 0.26, 0.2, 0.12)
        private val DRONE_BREATH_HZ = doubleArrayOf(1 / 17.0, 1 / 13.0, 1 / 19.0, 1 / 23.0)
        private val DRONE_BREATH_PHASE = doubleArrayOf(0.0, 1.3, 2.1, 0.7)

        /** Coefficiente di un filtro a un polo con taglio a [hz]. */
        private fun onePole(hz: Double) = 1 - exp(-2 * PI * abs(hz) / SAMPLE_RATE)
    }
}
