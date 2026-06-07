package com.rai.assistant

import android.Manifest
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.RectF
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.service.voice.VoiceInteractionSession
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.content.FileProvider
import com.airbnb.lottie.LottieAnimationView
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

class RAiVoiceInteractionSession(context: Context) : VoiceInteractionSession(context) {

    private var screenshotView: ImageView? = null
    private var canvasView: CircleCanvasView? = null
    private var progressBar: ProgressBar? = null
    private var capturedScreenshot: Bitmap? = null
    
    private var btnSessionMic: ImageButton? = null
    private var sessionLottie: LottieAnimationView? = null
    private var tvSessionHint: TextView? = null
    
    private var speechRecognizer: SpeechRecognizer? = null
    private var isListening = false
    private val handler = Handler(Looper.getMainLooper())

    override fun onCreateContentView(): View {
        val themedContext = ContextThemeWrapper(context, R.style.Theme_RAiAssistant)
        val inflater = LayoutInflater.from(themedContext)
        val sessionView = inflater.inflate(R.layout.session_layout, null)
        
        screenshotView = sessionView.findViewById(R.id.screenshot_view)
        canvasView = sessionView.findViewById(R.id.circle_canvas)
        progressBar = sessionView.findViewById(R.id.search_progress)
        
        btnSessionMic = sessionView.findViewById(R.id.btnSessionMic)
        sessionLottie = sessionView.findViewById(R.id.sessionLottie)
        tvSessionHint = sessionView.findViewById(R.id.tvSessionHint)

        canvasView?.setOnCircleDrawnListener { bounds ->
            performSearch(bounds)
        }
        
        btnSessionMic?.setOnClickListener {
            // Start both listening AND enable the circle canvas visibility
            if (!isListening) {
                startListeningInOverlay()
                canvasView?.visibility = View.VISIBLE
            } else {
                stopListeningInOverlay()
            }
        }

        return sessionView
    }

    private fun startListeningInOverlay() {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) return

        isListening = true
        updateMicState(true)

        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context)
        speechRecognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                tvSessionHint?.text = "Listening... You can also circle to search"
            }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                updateMicState(false)
            }
            override fun onError(error: Int) {
                isListening = false
                updateMicState(false)
                tvSessionHint?.text = "Circle to search or tap mic..."
            }
            override fun onResults(results: Bundle?) {
                isListening = false
                updateMicState(false)
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val spokenText = matches?.firstOrNull() ?: ""
                
                if (spokenText.isNotEmpty()) {
                    val intent = Intent(context, MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        putExtra("assistant_triggered", true)
                        putExtra("pending_command", spokenText)
                    }
                    context.startActivity(intent)
                    finish()
                } else {
                    tvSessionHint?.text = "Circle to search or tap mic..."
                }
            }
            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: ""
                if (partial.isNotEmpty()) tvSessionHint?.text = partial
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
        }
        speechRecognizer?.startListening(intent)
    }

    private fun stopListeningInOverlay() {
        speechRecognizer?.stopListening()
        isListening = false
        updateMicState(false)
    }

    private fun updateMicState(listening: Boolean) {
        handler.post {
            if (listening) {
                sessionLottie?.visibility = View.VISIBLE
                sessionLottie?.playAnimation()
                btnSessionMic?.alpha = 0.5f
            } else {
                sessionLottie?.pauseAnimation()
                sessionLottie?.visibility = View.GONE
                btnSessionMic?.alpha = 1.0f
            }
        }
    }

    override fun onHandleScreenshot(screenshot: Bitmap?) {
        super.onHandleScreenshot(screenshot)
        if (screenshot != null) {
            capturedScreenshot = screenshot
            screenshotView?.post {
                screenshotView?.setImageBitmap(screenshot)
            }
        }
    }

    private fun performSearch(bounds: RectF) {
        val screenshot = capturedScreenshot ?: return
        progressBar?.visibility = View.VISIBLE
        
        try {
            val left = bounds.left.toInt().coerceIn(0, screenshot.width - 1)
            val top = bounds.top.toInt().coerceIn(0, screenshot.height - 1)
            val right = bounds.right.toInt().coerceIn(left + 1, screenshot.width)
            val bottom = bounds.bottom.toInt().coerceIn(top + 1, screenshot.height)
            
            val width = right - left
            val height = bottom - top
            
            if (width <= 0 || height <= 0) return

            val croppedBitmap = Bitmap.createBitmap(screenshot, left, top, width, height)
            val imageUri = saveBitmapAndGetUri(croppedBitmap)
            
            if (imageUri != null) {
                launchGoogleLens(imageUri)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        } finally {
            progressBar?.visibility = View.GONE
            finish()
        }
    }

    private fun saveBitmapAndGetUri(bitmap: Bitmap): Uri? {
        return try {
            val imagesFolder = File(context.cacheDir, "images")
            imagesFolder.mkdirs()
            val file = File(imagesFolder, "search_image.png")
            val stream = FileOutputStream(file)
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
            stream.flush()
            stream.close()
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    private fun launchGoogleLens(imageUri: Uri) {
        val intent = Intent().apply {
            action = Intent.ACTION_SEND
            putExtra(Intent.EXTRA_STREAM, imageUri)
            type = "image/png"
            setPackage("com.google.android.googlequicksearchbox")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        
        try {
            context.startActivity(intent)
        } catch (e: Exception) {
            val webSearchIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/searchbyimage?image_url=$imageUri"))
            webSearchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(webSearchIntent)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        speechRecognizer?.destroy()
    }
}
