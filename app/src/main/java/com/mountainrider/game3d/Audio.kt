package com.mountainrider.game3d

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.sin

/** Synthesised engine, horn and wind on a daemon thread. Any failure just silences it. */
class Audio {
    @Volatile
    private var running = false
    private var thread: Thread? = null

    @Volatile
    var speedKmh = 0f

    @Volatile
    var throttle = 0f

    @Volatile
    var horn = false

    @Volatile
    var quiet = false

    fun update(kmh: Float, thr: Float, hornOn: Boolean, silent: Boolean) {
        speedKmh = kmh
        throttle = thr
        horn = hornOn
        quiet = silent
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

    private fun loop() {
        try {
            val sr = 22050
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
                        .setSampleRate(sr)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .build()
                )
                .setBufferSizeInBytes(buf.size * 2 * 4)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
            track.play()
            var ph1 = 0.0
            var ph2 = 0.0
            var hornPh = 0.0
            var lp = 0.0
            var seed = 12345
            val twoPi = 6.283185307
            while (running) {
                val kmh = speedKmh
                val thr = throttle
                val hornOn = horn
                val volume = if (quiet) 0.0 else 1.0
                val engFreq = 38.0 + kmh * 0.9 + thr * 12.0
                val windAmp = (kmh / 150.0).coerceIn(0.0, 1.0) * 0.12
                for (i in buf.indices) {
                    ph1 += engFreq / sr
                    if (ph1 >= 1.0) ph1 -= 1.0
                    ph2 += engFreq * 2.0 / sr
                    if (ph2 >= 1.0) ph2 -= 1.0
                    val eng = 0.28 * sin(twoPi * ph1) + 0.12 * sin(twoPi * 2.0 * ph1) + 0.06 * (if (ph2 < 0.5) 1.0 else -1.0)
                    seed = seed * 1103515245 + 12345
                    val noise = ((seed ushr 16) and 0x7fff) / 16384.0 - 1.0
                    lp += (noise - lp) * 0.05
                    var hs = 0.0
                    if (hornOn) {
                        hornPh += 480.0 / sr
                        if (hornPh >= 1.0) hornPh -= 1.0
                        hs = if (hornPh < 0.5) 0.25 else -0.25
                    }
                    val mixed = (eng * (0.35 + 0.4 * thr) + lp * windAmp + hs) * volume
                    buf[i] = (mixed * 12000.0).coerceIn(-32000.0, 32000.0).toInt().toShort()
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
