package com.pelmeni.sim

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

class SoundFx {
    var muted = false
    private val exec = Executors.newFixedThreadPool(3)
    private val rate = 22050

    fun click() = tone(520f, 260f, 0.045f, 0.25f)
    fun bubble() = tone(260f + Random.nextFloat() * 240f, 580f, 0.055f, 0.14f)
    fun salt() = noise(0.08f, 0.18f, true)
    fun stir() = noise(0.06f, 0.12f, false)
    fun boilOver() = noise(0.32f, 0.30f, true)

    fun splash() {
        noise(0.18f, 0.24f, false)
        tone(170f, 65f, 0.15f, 0.30f)
    }

    fun win() {
        tone(523f, 523f, 0.10f, 0.25f)
        tone(659f, 659f, 0.10f, 0.25f, 100L)
        tone(784f, 784f, 0.22f, 0.28f, 200L)
    }

    fun fail() {
        tone(280f, 200f, 0.15f, 0.25f)
        tone(190f, 120f, 0.24f, 0.25f, 150L)
    }

    private fun tone(f0: Float, f1: Float, dur: Float, vol: Float, delayMs: Long = 0L) {
        if (muted) return
        exec.execute {
            if (delayMs > 0) Thread.sleep(delayMs)
            val n = (rate * dur).toInt().coerceAtLeast(1)
            val buf = ShortArray(n)
            var phase = 0.0
            for (i in 0 until n) {
                val t = i.toFloat() / n
                phase += 2.0 * PI * (f0 + (f1 - f0) * t) / rate
                val v = sin(phase) * exp(-3.5 * t) * vol * Short.MAX_VALUE
                buf[i] = v.toInt().coerceIn(-32767, 32767).toShort()
            }
            play(buf)
        }
    }

    private fun noise(dur: Float, vol: Float, hp: Boolean) {
        if (muted) return
        exec.execute {
            val n = (rate * dur).toInt().coerceAtLeast(1)
            val buf = ShortArray(n)
            var prev = 0f
            for (i in 0 until n) {
                val t = i.toFloat() / n
                val raw = Random.nextFloat() * 2f - 1f
                val s = if (hp) raw - prev * 0.7f else prev * 0.75f + raw * 0.25f
                prev = raw
                val v = s * exp(-4.0 * t).toFloat() * vol * Short.MAX_VALUE
                buf[i] = v.toInt().coerceIn(-32767, 32767).toShort()
            }
            play(buf)
        }
    }

    private fun play(buf: ShortArray) {
        try {
            val tr = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(rate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(buf.size * 2)
                .build()
            tr.write(buf, 0, buf.size)
            tr.play()
            Thread.sleep((buf.size * 1000L / rate) + 25L)
            tr.stop()
            tr.release()
        } catch (_: Exception) {}
    }

    fun release() = exec.shutdownNow()
}
