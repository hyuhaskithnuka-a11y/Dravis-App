package com.dravis.assistant

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.RecognitionListener
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Locale

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private lateinit var tts: TextToSpeech
    private lateinit var speechRecognizer: SpeechRecognizer
    private lateinit var statusText: TextView
    private lateinit var scanOverlay: Blue3DScanView
    private lateinit var brain: DravisBrain

    private val apiKey = "AQ.Ab8RN6LF4ejHmZqHPsAPAEtA5O_-5oH7zJvTVh-dFFBZD6n18w"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tts = TextToSpeech(this, this)
        brain = DravisBrain(this, apiKey)
        statusText = findViewById(R.id.statusText)
        scanOverlay = findViewById(R.id.blueScanView)

        findViewById<Button>(R.id.btnListen).setOnClickListener { startListening() }

        requestPermissionsIfNeeded()
        setupSpeechRecognizer()
    }

    private fun requestPermissionsIfNeeded() {
        val perms = arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
        val missing = perms.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, missing.toTypedArray(), 101)
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts.language = Locale.US
            speak("At your service sir")
        }
    }

    private fun speak(text: String) {
        runOnUiThread { statusText.text = text }
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "dravis_utt")
    }

    private fun setupSpeechRecognizer() {
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
        speechRecognizer.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle?) {
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val heard = matches?.firstOrNull().orEmpty()
                handleCommand(heard)
            }
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onError(error: Int) {}
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
    }

    private fun startListening() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US")
        }
        speechRecognizer.startListening(intent)
    }

    private fun handleCommand(cmd: String) {
        val lower = cmd.lowercase()
        when {
            lower == "dravis in there" || lower == "dravis" -> {
                speak("At your service sir")
            }
            lower.contains("scan this scene") || lower == "scan" || lower == "capture" -> {
                scanOverlay.triggerBlue3DScan()
                speak("Scanning scene into blue 3D wireframe, sir")
            }
            lower.startsWith("remember ") -> {
                val fact = cmd.substringAfter("remember ", "").trim()
                brain.saveFact(fact)
                speak("Saved to memory, sir")
            }
            lower.contains("open whatsapp") -> {
                val opened = DravisScreenService.instance?.openAppByPackage("com.whatsapp") == true
                speak(if (opened) "Opening WhatsApp, sir" else "Please enable Dravis Accessibility service, sir")
            }
            else -> {
                val screenText = DravisScreenService.latestScreenText
                CoroutineScope(Dispatchers.Main).launch {
                    val reply = brain.askDravis(cmd, screenText)
                    speak(reply)
                }
            }
        }
    }

    override fun onDestroy() {
        speechRecognizer.destroy()
        tts.shutdown()
        super.onDestroy()
    }
}

class Blue3DScanView(context: android.content.Context, attrs: android.util.AttributeSet?) : View(context, attrs) {
    private var active = false
    private var phase = 0f
    private val bluePaint = Paint().apply {
        color = Color.parseColor("#00BFFF")
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
        isAntiAlias = true
    }

    fun triggerBlue3DScan() {
        active = true
        phase = 0f
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!active) return
        val cols = 12
        val rows = 18
        val cellW = width.toFloat() / cols
        val cellH = height.toFloat() / rows
        for (r in 0..rows) {
            for (c in 0..cols) {
                val x = c * cellW
                val y = r * cellH + (Math.sin((c + phase).toDouble()) * 14).toFloat()
                if (c < cols) canvas.drawLine(x, y, (c + 1) * cellW, y, bluePaint)
                if (r < rows) canvas.drawLine(x, y, x, (r + 1) * cellH, bluePaint)
            }
        }
        phase += 0.25f
        postInvalidateDelayed(30)
    }
}
