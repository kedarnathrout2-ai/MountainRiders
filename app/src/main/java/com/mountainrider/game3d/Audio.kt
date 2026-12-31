package com.mountainrider.game3d

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.floor
import kotlin.math.min

/**
 * Synthesised bike sound on a daemon thread. An engine pulse train follows a simulated rev
 * counter (per bike: twin, inline-four or single), with gear shifts, burble on throttle lift,
 * tyre roll on tarmac or gravel, wind, rain and brake hiss, nitro whoosh, horn, and short
 * event sounds (coin, fuel, crash). Nothing is downloaded. Any failure just silences it.
 */
class Audio(private val kind: Int) {

    companion object {
        const val EV_COIN = 1
        const val EV_FUEL = 2
        const val EV_CRASH = 4
        const val EV_NITRO = 8
        const val SR = 22050
        private const val TAB_N = 4096
        private val TAB = DoubleArray(TAB_N) { Math.sin(2.0 * Math.PI * it / TAB_N) }
        private val GEAR_LO = floatArrayOf(0f, 0f, 25f, 50f, 80f, 115f)
        private val GEAR_HI = floatArrayOf(25f, 25f, 50f, 80f, 115f, 150f)

        /** Sine from a phase in cycles (any value). */
        fun tab(x: Double): Double {
            val f = x - floor(x)
            return TAB[(f * TAB_N).toInt() and (TAB_N - 1)]
        }
    }

    private val idle = when (kind) {
        1 -> 1300.0
        2 -> 1400.0
        else -> 1000.0
    }
    private val redline = when (kind) {
        1 -> 13000.0
        else -> 8000.0
    }
    /** Engine pulses per crank revolution: twin 1, inline-four 2, single 0.5. */
    private val pulses = when (kind) {
        1 -> 2.0
        2 -> 0.5
        else -> 1.0
    }
    /** How much of the upper harmonics is mixed in (sports is bright, dirt is dull). */
    private val bright = when (kind) {
        1 -> 1.0
        2 -> 0.45
        else -> 0.7
    }

    @Volatile
    var speedKmh = 0f

    @Volatile
    var throttle = 0f

    @Volatile
    var horn = false

    @Volatile
    var quiet = false

    @Volatile
    var gear = 1

    @Volatile
    var offroad = false

    @Volatile
    var boost = false

    @Volatile
    var braking = false

    @Volatile
    var wet = false

    @Volatile
    private var running = false
    private var thread: Thread? = null
    private val events = AtomicInteger(0)

    fun update(
        kmh: Float,
        thr: Float,
        hornOn: Boolean,
        silent: Boolean,
        gearNow: Int,
        rough: Boolean,
        nitroOn: Boolean,
        brake: Boolean,
        rain: Boolean
    ) {
        speedKmh = kmh
        throttle = thr
        horn = hornOn
        quiet = silent
        gear = gearNow
        offroad = rough
        boost = nitroOn
        braking = brake
        wet = rain
    }

    /** Queues a short sound. Safe to call from the GL thread. */
    fun event(code: Int) {
        events.getAndUpdate { it or code }
    }

    fun start() {
        if (running) return
        running = true
        val t = Thread({ loop() }, "mr3d-audio")
        t.isDaemon = true
        thread = t
        t.start()
    }

    fun stop() {
        running = false
    }

    private fun targetRpm(kmh: Double, g: Int, thr: Double, nitro: Boolean): Double {
        val gi = g.coerceIn(1, 5)
        val lo = GEAR_LO[gi].toDouble()
        val hi = GEAR_HI[gi].toDouble()
        val frac = ((kmh - lo) / (hi - lo)).coerceIn(0.0, 1.0)
        var t = idle + (redline - idle) * (0.12 + 0.78 * frac)
        t += thr * (redline - idle) * 0.06
        if (kmh < 3.0) t += thr * (redline - idle) * 0.25
        if (nitro) t *= 1.08
        return t.coerceIn(idle, redline)
    }

    private fun loop() {
        try {
            val buf = ShortArray(512)
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(SR)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .build()
                )
                .setBufferSizeInBytes(buf.size * 2 * 8)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
            track.play()

            var rpm = idle
            var ph = 0.0
            var lastGear = 1
            var shiftT = 0.0
            var lastThr = 0.0
            var burble = 0
            var popEnv = 0.0
            var rumblePh = 0.0
            var squealPh = 0.0
            var lpWind = 0.0
            var lpRoad = 0.0
            var lastNoise = 0.0
            var hornPh = 0.0
            var hornPh2 = 0.0
            var seed = 12345
            var coinLeft = 0
            var coinPh = 0.0
            var fuelLeft = 0
            var fuelPh = 0.0
            var crashLeft = 0
            var crashPh = 0.0
            var nitroLeft = 0
            val coinN = (0.22 * SR).toInt()
            val fuelN = (0.5 * SR).toInt()
            val crashN = (0.9 * SR).toInt()
            val nitroN = (0.5 * SR).toInt()
            val blockSec = buf.size.toDouble() / SR

            while (running) {
                val kmh = speedKmh.toDouble()
                val thr = throttle.toDouble()
                val g = gear
                val off = offroad
                val nitro = boost
                val brk = braking
                val wetRoad = wet
                val volume = if (quiet) 0.0 else 1.0
                val hornOn = horn

                // Events queued since the last block
                val ev = events.getAndSet(0)
                if ((ev and EV_COIN) != 0) coinLeft = coinN
                if ((ev and EV_FUEL) != 0) fuelLeft = fuelN
                if ((ev and EV_CRASH) != 0) crashLeft = crashN
                if ((ev and EV_NITRO) != 0) nitroLeft = nitroN

                // Engine speed follows road speed in the current gear
                rpm += (targetRpm(kmh, g, thr, nitro) - rpm) * 0.25
                if (g != lastGear) {
                    lastGear = g
                    shiftT = 0.25
                }
                if (shiftT > 0.0) shiftT -= blockSec
                val dip = if (shiftT > 0.0) 0.82 else 1.0
                val rpmNow = rpm * dip
                val fEng = rpmNow / 60.0 * pulses
                // Lifting off the throttle at revs gives a burble
                if (thr < lastThr - 0.02 && rpm > idle * 1.8) burble = (0.4 * SR).toInt()
                lastThr = thr

                val engGain = (0.3 + 0.45 * thr) * (0.55 + 0.45 * min(1.0, rpmNow / redline)) * (if (nitro) 1.25 else 1.0)
                val roadGain = min(1.0, kmh / 110.0) * (if (off) 0.34 else 0.09)
                val windGain = min(1.0, kmh / 150.0) * 0.1
                val rumbleRate = kmh / 3.6 * 0.45

                for (i in buf.indices) {
                    ph += fEng / SR
                    if (ph >= 1.0) ph -= floor(ph)
                    val eng = 0.55 * tab(ph) +
                        0.22 * bright * tab(2.0 * ph) +
                        0.10 * bright * tab(3.0 * ph) +
                        (if (kind == 1) 0.10 * (2.0 * ph - 1.0) else 0.0)

                    seed = seed * 1103515245 + 12345
                    val n1 = ((seed ushr 16) and 0x7fff) / 16384.0 - 1.0
                    lpWind += (n1 - lpWind) * 0.04
                    lpRoad += (n1 - lpRoad) * (if (off) 0.2 else 0.07)
                    val hiss = n1 - lastNoise
                    lastNoise = n1

                    // Burble pops while the throttle is lifted
                    if (burble > 0) {
                        burble--
                        if (((seed ushr 8) and 255) < 5) popEnv = 1.0
                    }
                    popEnv *= 0.9
                    val pop = popEnv * n1 * 0.35

                    rumblePh += rumbleRate / SR
                    val rumble = if (off) 0.6 + 0.4 * tab(rumblePh) else 1.0
                    val road = lpRoad * roadGain * rumble
                    val wind = lpWind * windGain
                    val rain = if (wetRoad) hiss * 0.12 * min(1.0, kmh / 60.0) else 0.0
                    squealPh += 2800.0 / SR
                    val brake = if (brk && kmh > 8.0) (hiss * 0.05 + 0.02 * tab(squealPh)) * min(1.0, kmh / 40.0) else 0.0
                    val nos = if (nitro) hiss * 0.08 else 0.0

                    var hs = 0.0
                    if (hornOn) {
                        hornPh += 480.0 / SR
                        if (hornPh >= 1.0) hornPh -= floor(hornPh)
                        hornPh2 += 400.0 / SR
                        if (hornPh2 >= 1.0) hornPh2 -= floor(hornPh2)
                        hs = (if (hornPh < 0.5) 0.2 else -0.2) + (if (hornPh2 < 0.5) 0.15 else -0.15)
                    }

                    var evs = 0.0
                    if (coinLeft > 0) {
                        val env = coinLeft.toDouble() / coinN
                        coinPh += 1800.0 / SR
                        evs += (0.25 * tab(coinPh) + 0.1 * tab(2.0 * coinPh)) * env
                        coinLeft--
                    }
                    if (fuelLeft > 0) {
                        val env = fuelLeft.toDouble() / fuelN
                        val f = if (fuelLeft > fuelN / 2) 660.0 else 990.0
                        fuelPh += f / SR
                        evs += 0.2 * tab(fuelPh) * env
                        fuelLeft--
                    }
                    if (crashLeft > 0) {
                        val env = crashLeft.toDouble() / crashN
                        crashPh += 55.0 / SR
                        evs += (0.5 * tab(crashPh) + 0.5 * n1) * env
                        crashLeft--
                    }
                    if (nitroLeft > 0) {
                        evs += hiss * 0.15 * (nitroLeft.toDouble() / nitroN)
                        nitroLeft--
                    }

                    val mixed = (eng * engGain + pop + road + wind + rain + brake + nos + hs + evs) * volume
                    buf[i] = (mixed * 11000.0).coerceIn(-32000.0, 32000.0).toInt().toShort()
                }
                track.write(buf, 0, buf.size)
            }
            track.stop()
            track.release()
        } catch (e: Throwable) {
            running = false
        }
    }
}
