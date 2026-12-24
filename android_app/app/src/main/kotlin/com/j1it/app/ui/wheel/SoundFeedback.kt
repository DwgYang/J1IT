package com.j1it.app.ui.wheel

import android.media.AudioManager
import android.media.ToneGenerator

/**
 * Lightweight 8-bit style audio cues using Android's built-in ToneGenerator (zero asset bloat).
 */
object SoundFeedback {
  fun playSpinStart(enabled: Boolean) {
    if (!enabled) return
    playTone(ToneGenerator.TONE_PROP_BEEP, 70)
  }

  fun playWinPopup(enabled: Boolean) {
    if (!enabled) return
    playTone(ToneGenerator.TONE_PROP_ACK, 140)
  }

  fun playCelebrate(enabled: Boolean) {
    if (!enabled) return
    playTone(ToneGenerator.TONE_PROP_BEEP2, 180)
  }

  fun playDisappointed(enabled: Boolean) {
    if (!enabled) return
    playTone(ToneGenerator.TONE_PROP_NACK, 160)
  }

  private fun playTone(tone: Int, durationMs: Int) {
    runCatching {
      val gen = ToneGenerator(AudioManager.STREAM_MUSIC, 65)
      gen.startTone(tone, durationMs)
    }
  }
}
