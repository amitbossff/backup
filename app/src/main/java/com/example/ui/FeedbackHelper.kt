package com.example.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.view.HapticFeedbackConstants
import android.view.View
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Provides independent, low-latency synthesized tap sounds and haptic feedback
 * so users can toggle sound and vibration separately in Settings.
 */
class FeedbackHelper(context: Context) {
  private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

  private val selectSamples: ShortArray = buildToneSamples(
    startFreqHz = 820.0,
    endFreqHz = 1220.0,
    durationMs = 26,
    volume = 0.28,
  )

  private val copySamples: ShortArray = buildDoubleChimeSamples()

  private val tapSamples: ShortArray = buildToneSamples(
    startFreqHz = 680.0,
    endFreqHz = 560.0,
    durationMs = 16,
    volume = 0.18,
  )

  @Volatile
  private var soundEnabled: Boolean = true

  @Volatile
  private var hapticsEnabled: Boolean = true

  fun setSoundEnabled(isEnabled: Boolean) {
    soundEnabled = isEnabled
  }

  fun setHapticsEnabled(isEnabled: Boolean) {
    hapticsEnabled = isEnabled
  }

  fun playSelect(view: View? = null) {
    if (hapticsEnabled) {
      playHaptic(view, HapticFeedbackConstants.CLOCK_TICK)
    }
    if (soundEnabled) {
      playPcmAsync(selectSamples)
    }
  }

  fun playCopy(view: View? = null) {
    if (hapticsEnabled) {
      playHaptic(view, HapticFeedbackConstants.LONG_PRESS)
    }
    if (soundEnabled) {
      playPcmAsync(copySamples)
    }
  }

  fun playTap(view: View? = null) {
    if (hapticsEnabled) {
      playHaptic(view, HapticFeedbackConstants.CLOCK_TICK)
    }
    if (soundEnabled) {
      playPcmAsync(tapSamples)
    }
  }

  private fun playHaptic(view: View?, constant: Int) {
    if (view == null) return
    runCatching {
      view.performHapticFeedback(constant, HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING)
    }
  }

  private fun playPcmAsync(samples: ShortArray) {
    val ringerMode = audioManager?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL
    if (ringerMode == AudioManager.RINGER_MODE_SILENT) return

    Thread {
      var track: AudioTrack? = null
      try {
        val byteSize = samples.size * 2
        val attributes = AudioAttributes.Builder()
          .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
          .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
          .build()
        val format = AudioFormat.Builder()
          .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
          .setSampleRate(SAMPLE_RATE)
          .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
          .build()
        track = AudioTrack.Builder()
          .setAudioAttributes(attributes)
          .setAudioFormat(format)
          .setBufferSizeInBytes(byteSize)
          .setTransferMode(AudioTrack.MODE_STATIC)
          .build()
        track.write(samples, 0, samples.size)
        track.play()
        val durationMs = (samples.size * 1000L) / SAMPLE_RATE
        Thread.sleep(durationMs + 45L)
      } catch (_: Exception) {
      } finally {
        runCatching {
          track?.stop()
          track?.release()
        }
      }
    }.apply {
      isDaemon = true
      name = "teleweb-sfx"
      start()
    }
  }

  companion object {
    private const val SAMPLE_RATE = 22_050

    private fun buildToneSamples(
      startFreqHz: Double,
      endFreqHz: Double,
      durationMs: Int,
      volume: Double,
    ): ShortArray {
      val count = (SAMPLE_RATE * durationMs) / 1000
      val out = ShortArray(count)
      var phase = 0.0
      for (i in 0 until count) {
        val t = i.toDouble() / count.toDouble()
        val freq = startFreqHz + (endFreqHz - startFreqHz) * t
        phase += 2.0 * PI * freq / SAMPLE_RATE
        val attack = if (t < 0.08) t / 0.08 else 1.0
        val decay = exp(-4.8 * t)
        val sample = sin(phase) * attack * decay * volume * Short.MAX_VALUE
        out[i] = sample.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
      }
      return out
    }

    private fun buildDoubleChimeSamples(): ShortArray {
      val first = buildToneSamples(740.0, 740.0, 42, 0.24)
      val gap = ShortArray((SAMPLE_RATE * 18) / 1000)
      val second = buildToneSamples(1110.0, 1180.0, 62, 0.26)
      return ShortArray(first.size + gap.size + second.size).also { dest ->
        first.copyInto(dest, 0)
        gap.copyInto(dest, first.size)
        second.copyInto(dest, first.size + gap.size)
      }
    }
  }
}
