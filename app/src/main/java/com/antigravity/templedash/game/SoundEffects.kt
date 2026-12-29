package com.antigravity.templedash.game

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

class SoundEffects {
    private val executor = Executors.newSingleThreadExecutor()
    private val sampleRate = 22050

    @Volatile
    var muted: Boolean = false

    private val coinPcm = synthesizeSweep(startHz = 980.0, endHz = 1580.0, durationMs = 95, gain = 0.24)
    private val jumpPcm = synthesizeSweep(startHz = 220.0, endHz = 520.0, durationMs = 110, gain = 0.18)
    private val slidePcm = synthesizeSweep(startHz = 340.0, endHz = 130.0, durationMs = 120, gain = 0.16)
    private val lanePcm = synthesizeSweep(startHz = 300.0, endHz = 390.0, durationMs = 45, gain = 0.11)
    private val powerUpPcm = synthesizeChord(listOf(523.25, 659.25, 783.99, 1046.5), durationMs = 240, gain = 0.22)
    private val smashPcm = synthesizeNoiseBurst(durationMs = 160, freqHz = 140.0, gain = 0.28)
    private val crashPcm = synthesizeNoiseBurst(durationMs = 280, freqHz = 90.0, gain = 0.34)

    fun playCoin() = play(coinPcm)
    fun playJump() = play(jumpPcm)
    fun playSlide() = play(slidePcm)
    fun playLane() = play(lanePcm)
    fun playPowerUp() = play(powerUpPcm)
    fun playSmash() = play(smashPcm)
    fun playCrash() = play(crashPcm)

    fun release() {
        executor.shutdownNow()
    }

    private fun play(pcm: ShortArray) {
        if (muted) return
        executor.execute {
            runCatching {
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(sampleRate)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(pcm.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()

                track.write(pcm, 0, pcm.size)
                track.play()
                val sleepMs = (pcm.size * 1000L / sampleRate) + 40L
                Thread.sleep(sleepMs)
                track.stop()
                track.release()
            }
        }
    }

    private fun synthesizeSweep(
        startHz: Double,
        endHz: Double,
        durationMs: Int,
        gain: Double
    ): ShortArray {
        val count = (sampleRate * durationMs) / 1000
        val out = ShortArray(count)
        var phase = 0.0
        for (i in 0 until count) {
            val t = i.toDouble() / count
            val freq = startHz + (endHz - startHz) * t
            phase += 2.0 * PI * freq / sampleRate
            val env = exp(-t * 4.2) * (1.0 - exp(-t * 40.0))
            out[i] = (sin(phase) * env * gain * Short.MAX_VALUE).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }
        return out
    }

    private fun synthesizeChord(
        freqs: List<Double>,
        durationMs: Int,
        gain: Double
    ): ShortArray {
        val count = (sampleRate * durationMs) / 1000
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / count
            val sec = i.toDouble() / sampleRate
            var mix = 0.0
            for (idx in freqs.indices) {
                val delay = idx * 0.04
                if (sec >= delay) {
                    val localT = (sec - delay) / (durationMs / 1000.0)
                    mix += sin(2.0 * PI * freqs[idx] * sec) * exp(-localT * 3.5)
                }
            }
            out[i] = ((mix / freqs.size) * gain * Short.MAX_VALUE).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }
        return out
    }

    private fun synthesizeNoiseBurst(
        durationMs: Int,
        freqHz: Double,
        gain: Double
    ): ShortArray {
        val count = (sampleRate * durationMs) / 1000
        val out = ShortArray(count)
        var seed = 1337
        for (i in 0 until count) {
            val t = i.toDouble() / count
            val sec = i.toDouble() / sampleRate
            seed = seed * 1103515245 + 12345
            val noise = ((seed shr 16) and 0x7FFF) / 16384.0 - 1.0
            val tone = sin(2.0 * PI * freqHz * (1.0 - t * 0.45) * sec)
            val env = exp(-t * 5.0)
            out[i] = ((noise * 0.45 + tone * 0.55) * env * gain * Short.MAX_VALUE).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }
        return out
    }
}
