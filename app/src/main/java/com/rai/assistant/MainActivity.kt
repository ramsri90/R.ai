package com.rai.assistant

import android.Manifest
import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.*
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.ViewAnimationUtils
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import android.graphics.Bitmap
import android.provider.MediaStore
import android.widget.EditText
import androidx.appcompat.app.AlertDialog
import com.rai.assistant.databinding.ActivityMainBinding
import com.google.android.material.color.DynamicColors
import java.util.Locale
import kotlin.math.hypot

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private lateinit var binding: ActivityMainBinding
    private lateinit var tts: TextToSpeech
    private var speechRecognizer: SpeechRecognizer? = null
    private lateinit var recognizerIntent: Intent
    private lateinit var commandHandler: CommandHandler
    private lateinit var audioManager: AudioManager
    private lateinit var chatAdapter: ChatAdapter

    private var isListening = false
    private var ttsReady = false

    private val handler = Handler(Looper.getMainLooper())
    private val PERMISSION_REQUEST_CODE = 100
    private val CAMERA_REQUEST_CODE = 101
    private var pendingVisionQuery = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        DynamicColors.applyToActivitiesIfAvailable(this.application)
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        tts = TextToSpeech(this, this)
        commandHandler = CommandHandler(this)
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager

        setupRecyclerView()
        setupUI()
        setupSpeechRecognizer()
        requestPermissions()
        
        setupLockScreenVisibility()
        handleIntent(intent)
    }

    private fun setupRecyclerView() {
        chatAdapter = ChatAdapter(mutableListOf())
        binding.rvConversation.apply {
            layoutManager = LinearLayoutManager(this@MainActivity).apply {
                stackFromEnd = true
            }
            adapter = chatAdapter
        }
        loadChatHistory()
    }

    private fun setupSpeechRecognizer() {
        if (SpeechRecognizer.isRecognitionAvailable(this)) {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
            speechRecognizer?.setRecognitionListener(createRecognitionListener())
            
            recognizerIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            }
        }
    }

    private fun setupUI() {
        binding.btnMic.setOnClickListener {
            vibrate(50)
            if (!isListening) {
                startListening()
            } else {
                stopListening()
            }
        }

        binding.btnMic.setOnLongClickListener {
            vibrate(100)
            showSearchOverlay()
            true
        }

        binding.btnSend.setOnClickListener {
            val text = binding.etChat.text.toString().trim()
            if (text.isNotEmpty()) {
                vibrate(30)
                binding.etChat.setText("")
                appendConversation("You", text)
                processCommand(text)
            }
        }

        binding.etChat.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                if (s.isNullOrEmpty()) {
                    binding.btnMic.visibility = View.VISIBLE
                    binding.btnSend.visibility = View.GONE
                } else {
                    binding.btnMic.visibility = View.GONE
                    binding.btnSend.visibility = View.VISIBLE
                }
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        binding.etChat.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                binding.btnSend.performClick()
                true
            } else false
        }

        binding.btnClear.setOnClickListener {
            vibrate(30)
            chatAdapter.clear()
            saveChatHistory()
        }

        binding.btnSettings.setOnClickListener {
            vibrate(30)
            showSettingsDialog()
        }
    }



    private fun showSearchOverlay() {
        val cx = binding.bottomBar.x.toInt() + binding.bottomBar.width / 2
        val cy = binding.bottomBar.y.toInt() + binding.bottomBar.height / 2
        val finalRadius = hypot(binding.root.width.toDouble(), binding.root.height.toDouble()).toFloat()

        binding.searchOverlay.visibility = View.VISIBLE
        val anim = ViewAnimationUtils.createCircularReveal(binding.searchOverlay, cx, cy, 0f, finalRadius)
        anim.duration = 600
        anim.start()

        handler.postDelayed({
            if (binding.searchOverlay.visibility == View.VISIBLE) {
                val hideAnim = ViewAnimationUtils.createCircularReveal(binding.searchOverlay, cx, cy, finalRadius, 0f)
                hideAnim.duration = 600
                hideAnim.addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        binding.searchOverlay.visibility = View.GONE
                    }
                })
                hideAnim.start()
            }
        }, 2000)
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent?.let { handleIntent(it) }
    }

    private fun handleIntent(intent: Intent) {
        val pendingCommand = intent.getStringExtra("pending_command")
        if (pendingCommand != null) {
            appendConversation("You", pendingCommand)
            processCommand(pendingCommand)
            return
        }

        if (intent.getBooleanExtra("assistant_triggered", false) || 
            intent.action == Intent.ACTION_ASSIST || 
            intent.action == Intent.ACTION_VOICE_COMMAND) {
            
            vibrate(100)
            handler.postDelayed({
                speak("Yes? I'm listening.") {
                    startListening()
                }
            }, 300)
        }
    }

    private fun requestPermissions() {
        val permissions = mutableListOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        }

        val notGranted = permissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (notGranted.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, notGranted.toTypedArray(), PERMISSION_REQUEST_CODE)
        }
    }

    private fun setupLockScreenVisibility() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            val keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
            keyguardManager.requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                        WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                        WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            )
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts.language = Locale.US
            ttsReady = true
            updateStatus("Ready")
            setMaleVoice()
        }
    }

    private fun setMaleVoice() {
        try {
            val voices = tts.voices
            if (!voices.isNullOrEmpty()) {
                val maleVoice = voices.find { voice ->
                    val name = voice.name.lowercase()
                    voice.locale.language == "en" && 
                    (name.contains("male") || name.contains("-m-") || name.contains("guy"))
                }
                if (maleVoice != null) {
                    tts.voice = maleVoice
                    tts.setPitch(0.85f)
                } else {
                    tts.setPitch(0.75f)
                }
            } else {
                tts.setPitch(0.75f)
            }
        } catch (e: Exception) {
            tts.setPitch(0.75f)
        }
    }

    fun speak(text: String, onComplete: (() -> Unit)? = null) {
        if (ttsReady) {
            val speakableText = text.replace(Regex("[\\uD83C-\\uDBFF\\uDC00-\\uDFFF]+"), "").trim()
            val listener = object : android.speech.tts.UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) {
                    handler.post { onComplete?.invoke() }
                }
                override fun onError(utteranceId: String?) {}
            }
            tts.setOnUtteranceProgressListener(listener)
            if (speakableText.isNotEmpty()) {
                tts.speak(speakableText, TextToSpeech.QUEUE_FLUSH, null, "rai_${System.currentTimeMillis()}")
            } else onComplete?.invoke()
        }
        appendConversation("R.Ai", text)
    }

    fun startListening() {
        if (speechRecognizer == null) setupSpeechRecognizer()
        if (speechRecognizer == null) {
            speak("Speech recognition is not available.")
            return
        }
        playCustomSound()
        isListening = true
        updateMicState(true)
        speechRecognizer?.startListening(recognizerIntent)
    }

    private fun createRecognitionListener() = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) { updateStatus("Listening...") }
        override fun onBeginningOfSpeech() { updateStatus("Hearing you...") }
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {
            updateStatus("Processing...")
            updateMicState(false)
        }
        override fun onError(error: Int) {
            isListening = false
            updateMicState(false)
            updateStatus("Ready")
        }
        override fun onResults(results: Bundle?) {
            isListening = false
            updateMicState(false)
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val spokenText = matches?.firstOrNull()?.lowercase(Locale.getDefault()) ?: ""
            if (spokenText.isNotEmpty()) {
                appendConversation("You", spokenText)
                processCommand(spokenText)
            }
        }
        override fun onPartialResults(partialResults: Bundle?) {
            val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: ""
            if (partial.isNotEmpty()) updateStatus("\"$partial\"")
        }
        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    private fun playCustomSound() {
        try {
            val resId = resources.getIdentifier("assistant_on", "raw", packageName)
            if (resId != 0) {
                val mp = MediaPlayer.create(this, resId)
                mp.start()
                mp.setOnCompletionListener { it.release() }
            } else audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1.0f)
        } catch (e: Exception) { audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1.0f) }
    }

    fun processCommand(command: String) {
        updateStatus("R.Ai is thinking...")
        commandHandler.handle(command)
    }

    private fun stopListening() {
        speechRecognizer?.stopListening()
        isListening = false
        updateMicState(false)
        updateStatus("Ready")
    }

    private fun updateMicState(listening: Boolean) {
        runOnUiThread {
            if (listening) {
                binding.lottieVisualizer.visibility = View.VISIBLE
                binding.lottieVisualizer.playAnimation()
                binding.btnMic.alpha = 0.5f
            } else {
                binding.lottieVisualizer.pauseAnimation()
                binding.lottieVisualizer.visibility = View.GONE
                binding.btnMic.alpha = 1.0f
            }
        }
    }

    fun updateStatus(msg: String) {
        runOnUiThread { binding.tvStatus.text = msg }
    }

    fun appendConversation(speaker: String, text: String) {
        if (text.isBlank()) return
        runOnUiThread {
            chatAdapter.addMessage(ChatMessage(text, speaker == "You"))
            binding.rvConversation.smoothScrollToPosition(chatAdapter.itemCount - 1)
            saveChatHistory()
        }
    }

    private fun vibrate(duration: Long) {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vibratorManager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vibratorManager.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        vibrator.vibrate(VibrationEffect.createOneShot(duration, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    private fun saveChatHistory() {
        val prefs = getSharedPreferences("rai_assistant_prefs", Context.MODE_PRIVATE)
        val messages = chatAdapter.getMessages()
        val messagesSet = messages.map { msg -> "${if (msg.isUser) "U" else "A"}|${msg.text}" }.toSet()
        prefs.edit().putStringSet("chat_history", messagesSet).apply()
    }

    private fun loadChatHistory() {
        val prefs = getSharedPreferences("rai_assistant_prefs", Context.MODE_PRIVATE)
        val history = prefs.getStringSet("chat_history", null)
        history?.forEach { str ->
            val parts = str.split("|", limit = 2)
            if (parts.size == 2) chatAdapter.addMessage(ChatMessage(parts[1], parts[0] == "U"))
        }
    }

    fun takePhotoForAI(query: String) {
        pendingVisionQuery = query
        val takePictureIntent = Intent(MediaStore.ACTION_IMAGE_CAPTURE)
        try {
            startActivityForResult(takePictureIntent, CAMERA_REQUEST_CODE)
        } catch (e: Exception) {
            speak("I couldn't open the camera. Please check permissions.")
        }
    }

    private fun showSettingsDialog() {
        val prefs = getSharedPreferences("rai_assistant_prefs", Context.MODE_PRIVATE)
        val currentKey = prefs.getString("gemini_api_key", "") ?: ""
        
        val input = EditText(this).apply {
            hint = "Enter Gemini API Key"
            setText(currentKey)
            setPadding(50, 40, 50, 40)
        }

        AlertDialog.Builder(this)
            .setTitle("R.Ai Settings")
            .setMessage("Paste your Gemini API Key from Google AI Studio:")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                val newKey = input.text.toString().trim()
                prefs.edit().putString("gemini_api_key", newKey).apply()
                commandHandler.updateApiKey(newKey)
                speak("Settings saved. R.Ai is ready!")
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == CAMERA_REQUEST_CODE && resultCode == RESULT_OK) {
            val imageBitmap = data?.extras?.get("data") as? Bitmap
            if (imageBitmap != null) {
                commandHandler.analyzeImage(imageBitmap, pendingVisionQuery)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        speechRecognizer?.destroy()
        if (::tts.isInitialized) { tts.stop(); tts.shutdown() }
    }
}
