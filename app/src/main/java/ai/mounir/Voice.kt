package ai.mounir

import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.widget.Toast
import java.io.File
import java.util.Locale
import kotlin.concurrent.thread

class Voice(private val ctx: Context) {
    private val main = Handler(Looper.getMainLooper())
    private var ready = false
    private var id = 0
    private var after: (() -> Unit)? = null
    private var recognizer: SpeechRecognizer? = null
    private lateinit var tts: TextToSpeech
    private var player: MediaPlayer? = null

    init {
        tts = TextToSpeech(ctx) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ready = tts.setLanguage(Locale("ar")) >= TextToSpeech.LANG_AVAILABLE
            }
        }
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) { finished(utteranceId) }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) { finished(utteranceId) }
        })
    }

    private fun finished(utteranceId: String?) {
        main.post {
            if (utteranceId == id.toString()) {
                val next = after
                after = null
                next?.invoke()
            }
        }
    }

    // Speaks with the Gemini voice, and with the phone's voice if that fails
    fun speak(text: String, done: () -> Unit) {
        stop()
        val mine = id
        val prefs = ctx.getSharedPreferences("mounir", Context.MODE_PRIVATE)
        val key = prefs.getString("key", "").orEmpty()
        val voice = Gemini.VOICES.getOrElse(prefs.getInt("voice", 0)) { Gemini.VOICES[0] }.second
        val style = Gemini.DIALECTS.getOrElse(prefs.getInt("dialect", 0)) { Gemini.DIALECTS[0] }.third
        if (prefs.getBoolean("fast", true)) {
            speakPhone(text, done)
            return
        }
        thread {
            val result = runCatching {
                File(ctx.cacheDir, "say$mine.wav").apply { writeBytes(Gemini.speech(key, voice, style, text)) }
            }
            main.post {
                val file = result.getOrNull()
                if (mine != id) {
                    file?.delete()
                } else if (file == null || !play(file, mine, done)) {
                    val why = result.exceptionOrNull()?.message.orEmpty()
                    Toast.makeText(ctx, "صوت Gemini ما خدمش $why", Toast.LENGTH_LONG).show()
                    speakPhone(text, done)
                }
            }
        }
    }

    private fun play(file: File, mine: Int, done: () -> Unit): Boolean {
        val p = MediaPlayer()
        return try {
            p.setDataSource(file.absolutePath)
            p.setOnCompletionListener {
                file.delete()
                if (mine == id) done()
            }
            p.prepare()
            p.start()
            player = p
            true
        } catch (e: Exception) {
            p.release()
            file.delete()
            false
        }
    }

    private fun speakPhone(text: String, done: () -> Unit) {
        after = done
        val pick = ctx.getSharedPreferences("mounir", Context.MODE_PRIVATE).getInt("voice", 0)
        tts.setPitch(floatArrayOf(1f, 0.75f, 1.15f, 0.6f, 1.35f, 1.5f, 1.7f, 1.25f).getOrElse(pick) { 1f })
        val i = ctx.getSharedPreferences("mounir", Context.MODE_PRIVATE).getInt("dialect", 0)
        tts.setLanguage(Locale.forLanguageTag(Gemini.LOCALES.getOrElse(i) { "ar-MA" }))
        if (!ready || tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, id.toString()) != TextToSpeech.SUCCESS) {
            after = null
            done()
        }
    }

    fun listen(heard: (String) -> Unit, failed: (Int) -> Unit) {
        stop()
        if (!SpeechRecognizer.isRecognitionAvailable(ctx)) {
            failed(-1)
            return
        }
        val mine = id
        val lang = Gemini.LOCALES.getOrElse(ctx.getSharedPreferences("mounir", Context.MODE_PRIVATE).getInt("dialect", 0)) { "ar-MA" }
        val r = SpeechRecognizer.createSpeechRecognizer(ctx)
        recognizer = r
        r.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle?) {
                if (mine != id) return
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                stop()
                if (text.isNullOrBlank()) failed(SpeechRecognizer.ERROR_NO_MATCH) else heard(text)
            }
            override fun onError(error: Int) {
                if (mine != id) return
                stop()
                failed(error)
            }
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        r.startListening(
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
        )
    }

    fun stop() {
        id++
        after = null
        if (ready) tts.stop()
        player?.release()
        player = null
        recognizer?.destroy()
        recognizer = null
    }

    fun close() {
        stop()
        tts.shutdown()
    }
}
