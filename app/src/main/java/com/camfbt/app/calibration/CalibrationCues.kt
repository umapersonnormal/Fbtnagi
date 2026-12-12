package com.camfbt.app.calibration

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import com.camfbt.app.diagnostics.AppLog
import java.util.Locale

/**
 * Avisos para quem NÃO está olhando a tela durante a calibração: voz (TextToSpeech do celular),
 * bipe e vibração. Tudo local; a voz usa o motor de fala instalado no aparelho.
 */
class CalibrationCues(context: Context) {

    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private val tone: ToneGenerator? = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 90) }.getOrNull()

    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    /** Prepara a voz (demora um pouco na primeira vez). */
    fun prepareVoice() {
        if (tts != null) return
        tts = TextToSpeech(appContext) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            if (ttsReady) {
                val locale = appContext.resources.configuration.locales[0] ?: Locale.getDefault()
                tts?.language = locale
            } else {
                AppLog.w(TAG, "Voz indisponível neste celular (status $status); usando só bipe e vibração")
            }
        }
    }

    fun speak(text: String) {
        if (ttsReady) tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "camfbt-cal")
    }

    /** Bipe curto (contagem) ou longo (fim). */
    fun beep(long: Boolean = false) {
        tone?.startTone(if (long) ToneGenerator.TONE_PROP_ACK else ToneGenerator.TONE_PROP_BEEP, if (long) 400 else 120)
    }

    fun vibrate(ms: Long) {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    fun release() {
        tts?.shutdown()
        tts = null
        ttsReady = false
        tone?.release()
    }

    private companion object {
        const val TAG = "Calibração"
    }
}
