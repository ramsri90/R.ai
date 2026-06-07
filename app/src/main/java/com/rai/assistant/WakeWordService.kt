package com.rai.assistant

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import java.util.Locale

class WakeWordService : Service() {

    private var speechRecognizer: SpeechRecognizer? = null
    private var isListening = false
    private lateinit var audioManager: AudioManager
    private lateinit var powerManager: PowerManager
    private var wakeLock: PowerManager.WakeLock? = null
    private val handler = Handler(Looper.getMainLooper())

    companion object {
        const val CHANNEL_ID = "rai_wake_word_channel"
        const val NOTIFICATION_ID = 1001
        const val ACTION_STOP = "com.rai.assistant.STOP_SERVICE"
        const val ACTION_START_LISTENING = "com.rai.assistant.START_LISTENING"
        var isAssistantRunning = false
    }

    override fun onCreate() {
        super.onCreate()
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        
        // Keep CPU running even when screen is off
        wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "RAiAssistant:WakeWordLock")
        wakeLock?.acquire()

        createNotificationChannel()
        startListening()
    }

    private fun startListening() {
        if (isAssistantRunning) {
            isListening = false
            return
        }
        
        if (isListening) return

        handler.post {
            try {
                if (speechRecognizer == null) {
                    speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
                    speechRecognizer?.setRecognitionListener(WakeWordListener())
                }

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    // Some devices need this for background recognition
                    putExtra("android.speech.extra.DICTATION_MODE", true)
                }

                speechRecognizer?.startListening(intent)
                isListening = true
                
            } catch (e: Exception) {
                isListening = false
                handler.postDelayed({ startListening() }, 3000)
            }
        }
    }

    inner class WakeWordListener : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        
        override fun onEndOfSpeech() {
            // Restart if no results came
            handler.postDelayed({
                if (!isAssistantRunning && !isListening) {
                    startListening()
                }
            }, 500)
        }
        
        override fun onError(error: Int) {
            isListening = false
            val retryDelay = if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) 5000L else 1500L
            if (!isAssistantRunning) {
                handler.postDelayed({ startListening() }, retryDelay)
            }
        }

        override fun onResults(results: Bundle?) {
            isListening = false
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val text = matches?.firstOrNull()?.lowercase() ?: ""

            if (text.contains("hey rai") || text.contains("hey shri") || text.contains("rai")) {
                triggerAssistant()
            } else {
                startListening()
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()?.lowercase() ?: ""
            if (partial.contains("hey rai") || partial.contains("hey shri")) {
                triggerAssistant()
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    private fun triggerAssistant() {
        vibrate()
        isListening = false
        speechRecognizer?.stopListening()
        
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra("assistant_triggered", true)
        }
        startActivity(intent)
    }

    private fun vibrate() {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vibratorManager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vibratorManager.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        
        vibrator.vibrate(VibrationEffect.createOneShot(150, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        
        startForeground(NOTIFICATION_ID, buildNotification())
        
        if (intent?.action == ACTION_START_LISTENING) {
            startListening()
        }
        
        return START_STICKY
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stopIntent = PendingIntent.getService(this, 1, Intent(this, WakeWordService::class.java).apply { action = ACTION_STOP }, PendingIntent.FLAG_IMMUTABLE)

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("RAi Assistant is Ready")
            .setContentText("Say \"Hey RAi\" to start")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setColor(ContextCompat.getColor(this, R.color.neon_red))
            .setContentIntent(openIntent)
            .addAction(android.R.drawable.ic_delete, "Stop Assistant", stopIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(Notification.CATEGORY_SERVICE)
            .build()
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(CHANNEL_ID, "RAi Assistant Active", NotificationManager.IMPORTANCE_HIGH)
        channel.description = "Keeps the assistant listening for your voice"
        channel.setShowBadge(false)
        channel.lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        isListening = false
        speechRecognizer?.destroy()
        if (wakeLock?.isHeld == true) {
            wakeLock?.release()
        }
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}
