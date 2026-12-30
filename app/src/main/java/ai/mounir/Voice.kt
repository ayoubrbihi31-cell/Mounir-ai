package ai.mounir

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

class Voice(private val ctx: Context) {
    private val main = Handler(Looper.getMainLooper())
    private var ready = false
    private var id = 0
    private var after: (() -> Unit)? = null
    private var recognizer: SpeechRecognizer? = null
    private lateinit var tts: TextToSpeech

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

    // Returns false when the phone has no Arabic voice
    fun speak(text: String, done: () -> Unit): Boolean {
        stop()
        if (!ready) return false
        after = done
        return tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, id.toString()) == TextToSpeech.SUCCESS
    }

    fun listen(heard: (String) -> Unit, failed: (Int) -> Unit) {
        stop()
        if (!SpeechRecognizer.isRecognitionAvailable(ctx)) {
            failed(-1)
            return
        }
        val mine = id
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
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-MA")
        )
    }

    fun stop() {
        id++
        after = null
        if (ready) tts.stop()
        recognizer?.destroy()
        recognizer = null
    }

    fun close() {
        stop()
        tts.shutdown()
    }
}
