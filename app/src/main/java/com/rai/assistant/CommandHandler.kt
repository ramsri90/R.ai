package com.rai.assistant

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.provider.Telephony
import okhttp3.*
import org.json.JSONObject
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.*

class CommandHandler(private val activity: MainActivity) {

    private val context: Context get() = activity
    private val handler = Handler(Looper.getMainLooper())
    private val httpClient = OkHttpClient()
    private val geminiHelper: GeminiHelper

    init {
        val prefs = context.getSharedPreferences("rai_assistant_prefs", Context.MODE_PRIVATE)
        val savedKey = prefs.getString("gemini_api_key", "YOUR_GEMINI_API_KEY") ?: "YOUR_GEMINI_API_KEY"
        geminiHelper = GeminiHelper(savedKey)
    }

    private val WEATHER_API_KEY = "YOUR_OPENWEATHERMAP_API_KEY"
    private val NEWS_API_KEY = "YOUR_NEWSAPI_KEY"

    fun handle(command: String) {
        val originalCommand = command
        val cmd = command.lowercase(Locale.getDefault())
            .replace(Regex("[^a-z0-9\\s]"), "")
            .trim()
        
        val visionKeywords = listOf("see", "look", "what", "describe", "analyze", "vision", "camera")
        val isVisionQuery = visionKeywords.any { cmd.contains(it) } && (cmd.contains("this") || cmd.contains("me") || cmd.contains("front"))

        if (isVisionQuery) {
            activity.speak("Let me see... Opening camera. 📸")
            activity.takePhotoForAI(cmd)
            return
        }

        when {
            // ── Greetings ───────────────────────────────────────────────────
            cmd.contains("good morning") -> {
                activity.speak("Good morning! ☀️ Hope you have a wonderful day ahead!")
                return
            }
            cmd.contains("good afternoon") -> {
                activity.speak("Good afternoon! 🌤️ How is your day going?")
                return
            }
            cmd.contains("good evening") -> {
                activity.speak("Good evening! 🌆 How was your day?")
                return
            }
            cmd.contains("good night") -> {
                activity.speak("Good night! 😴 Sweet dreams!")
                return
            }
            cmd == "hi" || cmd == "hello" || cmd == "hey" || 
            cmd.startsWith("hi ") || cmd.startsWith("hello ") || cmd.startsWith("hey ") ||
            cmd == "hi rai" || cmd == "hello rai" -> {
                activity.speak(greet() + " 😊")
                return
            }

            // ── System Control (Volume, Brightness, Flashlight) ────────────
            cmd.contains("volume") || cmd.contains("audio") || cmd.contains("sound") ->
                handleVolumeControl(cmd)

            cmd.contains("brightness") || cmd.contains("light level") ->
                handleBrightness(cmd)

            cmd.contains("flashlight") || cmd.contains("torch") ->
                handleFlashlight(cmd)

            // ── Connectivity Control (WiFi, Bluetooth, Data, Airplane) ──────
            cmd.contains("wifi") ->
                handleWifi(cmd)

            cmd.contains("bluetooth") ->
                handleBluetooth()

            cmd.contains("mobile data") || cmd.contains("cellular data") || cmd.contains("data connection") ->
                handleMobileData()

            cmd.contains("airplane mode") ->
                handleAirplaneMode()

            cmd.contains("silent") || cmd.contains("vibrate") || cmd.contains("ring") || 
            cmd.contains("normal mode") || cmd.contains("dnd") || cmd.contains("do not disturb") ->
                handleRingerMode(cmd)

            // ── News ──────────────────────────────────────────────────────
            cmd.contains("news") || cmd.contains("headlines") ->
                fetchNews()

            // ── Time & Date ──
            cmd == "time" || cmd.contains("what is the time") || cmd.contains("tell me the time") || cmd.contains("current time") -> 
                tellTime()
                
            cmd.contains("date") || (cmd.contains("today") && cmd.contains("day")) -> 
                tellDate()

            // ── Weather ─────────────────────────────────────────────────────
            cmd.contains("weather") || cmd.contains("temperature") || cmd.contains("forecast") ->
                fetchWeather(extractLocation(cmd))

            // ── Phone & SMS ─────────────────────────────────────────────────
            cmd.startsWith("call") || cmd.contains("call ") -> handleCall(cmd)
            cmd.contains("read") && (cmd.contains("sms") || cmd.contains("message")) ->
                readLastSms()

            // ── Music / YouTube ─────────────────────────────────────────────
            cmd.startsWith("play ") || cmd.contains("play on youtube") || cmd.contains("search youtube") ->
                handlePlayCommand(cmd)

            cmd.contains("pause music") || cmd.contains("stop music") || cmd.contains("media pause") -> 
                controlMedia("pause")

            // ── Open Apps & Camera ──────────────────────────────────────────
            cmd.contains("take") && (cmd.contains("selfie") || cmd.contains("photo") || cmd.contains("picture")) ->
                takeSelfie()
            cmd.startsWith("open ") || cmd.contains("launch ") -> openApp(cmd)

            // ── Navigation ───────────────────────────────────────────────────
            cmd.contains("navigate to") || cmd.contains("directions to") || cmd.contains("take me to") ->
                navigate(extractDestination(cmd))



            // ── Standard System Commands ──────────────────────────────────────────
            cmd.contains("set alarm") || cmd.contains("wake me") -> setAlarm(cmd)
            cmd.contains("reminder") || cmd.contains("remind me") -> setReminder(cmd)
            cmd.contains("set timer") -> setTimer(cmd)

            // ── Translation ─────────────────────────────────────────────────
            cmd.contains("translate") || cmd.contains("how do you say") ->
                handleTranslation(cmd)

            // ── Search & Facts (Gold rate, General knowledge) ──────────────
            cmd.startsWith("search") || cmd.startsWith("google") || cmd.contains("search for") || 
            cmd.startsWith("what is") || cmd.startsWith("who is") || cmd.startsWith("tell me about") ||
            cmd.contains("gold") || cmd.contains("silver") || cmd.contains("price") || cmd.contains("rate") ||
            cmd.contains("capital of") || cmd.contains("who discovered") || cmd.contains("how many") ->
                backgroundSearch(originalCommand)

            // ── Math & Conversions ──────────────────────────────────────────
            cmd.contains("plus") || cmd.contains("minus") || cmd.contains("times") || 
            cmd.contains("divided by") || cmd.contains("+") || cmd.contains("-") || 
            cmd.contains("*") || cmd.contains("/") || cmd.contains("convert") ->
                handleMathAndConversion(cmd)

            // ── Utilities ─────────────────────────────────────────────────────
            cmd.contains("battery") -> checkBattery()
            cmd.contains("joke") -> tellJoke()
            
            cmd.contains("who are you") || cmd.contains("your name") ->
                activity.speak("I'm R.Ai, your personal AI assistant! Powered by advanced intelligence to help you with anything. 🤖")

            cmd.isEmpty() -> activity.speak("I didn't hear anything. Please try again. 🎤")

            else -> askGemini(originalCommand)
        }
    }

    private fun askGemini(query: String) {
        activity.updateStatus("R.Ai is thinking...")
        geminiHelper.generateResponse(query) { response ->
            handler.post {
                if (response != null) {
                    activity.speak(response)
                } else {
                    backgroundSearch(query)
                }
            }
        }
    }

    private fun handleBluetooth() {
        activity.speak("Opening Bluetooth settings 🦷")
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Intent("android.settings.panel.action.BLUETOOTH")
        } else {
            Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    private fun handleMobileData() {
        activity.speak("Opening mobile data settings 📶")
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Intent("android.settings.panel.action.INTERNET_CONNECTIVITY")
        } else {
            Intent(Settings.ACTION_DATA_ROAMING_SETTINGS)
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    private fun handleWifi(cmd: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            activity.speak("Opening WiFi settings 🌐")
            val intent = Intent("android.settings.panel.action.WIFI")
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } else {
            val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            @Suppress("DEPRECATION")
            wifiManager.isWifiEnabled = !(cmd.contains("off"))
            activity.speak("Toggling WiFi")
        }
    }

    private fun handleAirplaneMode() {
        activity.speak("Opening airplane mode settings ✈️")
        val intent = Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    private fun fetchNews() {
        activity.updateStatus("Fetching latest news...")
        if (NEWS_API_KEY == "YOUR_NEWSAPI_KEY") {
            activity.speak("Fetching news from the web. 📰")
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://news.google.com"))
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
            context.startActivity(intent)
        } else {
            val url = "https://newsapi.org/v2/top-headlines?country=in&apiKey=$NEWS_API_KEY"
            httpClient.newCall(Request.Builder().url(url).build()).enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    handler.post { activity.speak("I couldn't fetch the news right now.") }
                }
                override fun onResponse(call: Call, response: Response) {
                    val body = response.body?.string() ?: ""
                    try {
                        val json = JSONObject(body)
                        val articles = json.optJSONArray("articles")
                        handler.post {
                            if (articles != null && articles.length() > 0) {
                                val first = articles.getJSONObject(0).getString("title")
                                activity.speak("Here is the top headline: $first 🗞️")
                            } else {
                                activity.speak("I couldn't find any news.")
                            }
                        }
                    } catch (e: Exception) {
                        handler.post { activity.speak("I couldn't parse the news right now.") }
                    }
                }
            })
        }
    }

    private fun handleBrightness(cmd: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.System.canWrite(context)) {
            activity.speak("I need permission to change brightness. Opening settings.")
            val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply { 
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            return
        }
        
        val value = Regex("(\\d+)").find(cmd)?.groupValues?.get(1)?.toIntOrNull() ?: 50
        val brightness = (value * 255) / 100
        try {
            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, brightness)
            activity.speak("Setting brightness to $value percent 💡")
        } catch (e: Exception) {
            activity.speak("Failed to set brightness.")
        }
    }

    private fun handleMathAndConversion(cmd: String) {
        val numbers = Regex("(\\d+)").findAll(cmd).map { it.value.toDouble() }.toList()
        if (numbers.size >= 2) {
            val res = when {
                cmd.contains("plus") || cmd.contains("+") -> numbers[0] + numbers[1]
                cmd.contains("minus") || cmd.contains("-") -> numbers[0] - numbers[1]
                cmd.contains("times") || cmd.contains("*") || cmd.contains("multiplied") -> numbers[0] * numbers[1]
                cmd.contains("divided") || cmd.contains("/") -> if (numbers[1] != 0.0) numbers[0] / numbers[1] else null
                else -> null
            }
            if (res != null) {
                activity.speak("The answer is ${if (res % 1 == 0.0) res.toInt() else res} 🔢")
                return
            }
        }
        backgroundSearch(cmd)
    }

    private fun setReminder(cmd: String) {
        val note = cmd.replace(Regex(".*remind me to ", RegexOption.IGNORE_CASE), "").trim()
        activity.speak("Setting a reminder for $note 📝")
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_MESSAGE, note)
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            val calendar = Calendar.getInstance().apply { add(Calendar.HOUR, 1) }
            putExtra(AlarmClock.EXTRA_HOUR, calendar.get(Calendar.HOUR_OF_DAY))
            putExtra(AlarmClock.EXTRA_MINUTES, calendar.get(Calendar.MINUTE))
        }
        context.startActivity(intent)
    }

    private fun handleTranslation(cmd: String) {
        activity.speak("Sure, let me check the translation. 🌍")
        backgroundSearch(cmd)
    }

    private fun takeSelfie() {
        activity.speak("Opening camera. Smile! 📸")
        val intent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
        context.startActivity(intent)
    }

    private fun readLastSms() {
        try {
            val cursor = context.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                arrayOf(Telephony.Sms.BODY, Telephony.Sms.ADDRESS),
                null, null, Telephony.Sms.DATE + " DESC LIMIT 1"
            )
            
            cursor?.use {
                if (it.moveToFirst()) {
                    val body = it.getString(0)
                    val sender = it.getString(1)
                    activity.speak("Your last message is from $sender. It says: $body 📩")
                } else {
                    activity.speak("I couldn't find any messages.")
                }
            } ?: activity.speak("I don't have permission to read your messages.")
        } catch (e: Exception) {
            activity.speak("I couldn't read your messages.")
        }
    }

    private fun backgroundSearch(query: String) {
        val cleanQuery = query.replace(Regex("^(search for|search|google|tell me about|what is|who is|what are|how many|why is)\\s*", RegexOption.IGNORE_CASE), "").trim()
        
        if (cleanQuery.isEmpty()) {
            activity.speak("What would you like to know? 🤔")
            return
        }

        if (cleanQuery.lowercase().contains("prime minister") && 
           (cleanQuery.lowercase().contains("india") || !cleanQuery.lowercase().contains(" of "))) {
            activity.speak("The current Prime Minister of India is Narendra Modi. 🇮🇳")
            return
        }

        if (cleanQuery.lowercase().contains("gold") && (cleanQuery.lowercase().contains("rate") || cleanQuery.lowercase().contains("price"))) {
            activity.speak("Let me check the latest gold rate for you. 🪙")
            fallbackToBrowser(query)
            return
        }

        activity.updateStatus("Searching...")
        
        val wikiUrl = "https://en.wikipedia.org/api/rest_v1/page/summary/${Uri.encode(cleanQuery.replace(" ", "_"))}"
        httpClient.newCall(Request.Builder().url(wikiUrl).build()).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) { tryDuckDuckGo(cleanQuery, query) }
            override fun onResponse(call: Call, response: Response) {
                val body = response.body?.string() ?: ""
                try {
                    val json = JSONObject(body)
                    val extract = json.optString("extract", "")
                    handler.post {
                        if (extract.isNotEmpty() && !extract.contains("may refer to", ignoreCase = true)) {
                            activity.speak(if (extract.length > 400) extract.substring(0, 397) + "..." else extract)
                        } else { tryDuckDuckGo(cleanQuery, query) }
                    }
                } catch (e: Exception) {
                    tryDuckDuckGo(cleanQuery, query)
                }
            }
        })
    }

    private fun tryDuckDuckGo(cleanQuery: String, originalQuery: String) {
        val ddgUrl = "https://api.duckduckgo.com/?q=${Uri.encode(cleanQuery)}&format=json&no_html=1&skip_disambig=1"
        httpClient.newCall(Request.Builder().url(ddgUrl).build()).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) { handler.post { fallbackToBrowser(originalQuery) } }
            override fun onResponse(call: Call, response: Response) {
                val body = response.body?.string() ?: ""
                try {
                    val json = JSONObject(body)
                    var answer = json.optString("AbstractText", "")
                    if (answer.isEmpty()) answer = json.optString("Answer", "")
                    handler.post {
                        if (answer.isNotEmpty()) {
                            activity.speak(if (answer.length > 300) answer.substring(0, 297) + "..." else answer)
                        } else { fallbackToBrowser(originalQuery) }
                    }
                } catch (e: Exception) {
                    handler.post { fallbackToBrowser(originalQuery) }
                }
            }
        })
    }

    private fun fallbackToBrowser(query: String) {
        activity.speak("Searching on web... 🔍")
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=${Uri.encode(query)}"))
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    private fun handleVolumeControl(cmd: String) {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val percent = Regex("(\\d+)").find(cmd)?.groupValues?.get(1)?.toIntOrNull()
        


        when {
            percent != null -> {
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, (maxVolume * (percent / 100.0)).toInt(), AudioManager.FLAG_SHOW_UI)
                activity.speak("Setting volume to $percent percent 🔊")
            }
            cmd.contains("increase") || cmd.contains("up") -> {
                audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                activity.speak("Increasing volume")
            }
            cmd.contains("decrease") || cmd.contains("down") -> {
                audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                activity.speak("Reducing volume")
            }
            cmd.contains("mute") -> {
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, 0, AudioManager.FLAG_SHOW_UI)
                activity.speak("Volume muted 🔇")
            }
        }
    }

    private fun handleRingerMode(cmd: String) {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !notificationManager.isNotificationPolicyAccessGranted) {
            activity.speak("I need permission for Do Not Disturb.")
            val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            return
        }


        when {
            cmd.contains("silent") -> { audioManager.ringerMode = AudioManager.RINGER_MODE_SILENT; activity.speak("Phone set to silent 🔇") }
            cmd.contains("vibrate") -> { audioManager.ringerMode = AudioManager.RINGER_MODE_VIBRATE; activity.speak("Phone set to vibrate 📳") }
            cmd.contains("ring") -> { audioManager.ringerMode = AudioManager.RINGER_MODE_NORMAL; activity.speak("Phone set to normal 🔔") }
        }
    }

    private fun handleFlashlight(cmd: String) {
        val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        try {
            val cameraId = cameraManager.cameraIdList[0]
            val state = !(cmd.contains("off") || cmd.contains("stop"))
            cameraManager.setTorchMode(cameraId, state)
            activity.speak("Turning flashlight ${if (state) "on" else "off"} 🔦")
        } catch (e: Exception) { activity.speak("Flashlight control failed.") }
    }

    private fun handlePlayCommand(command: String) {
        val query = command.replace(Regex("^(play|search youtube)\\s*", RegexOption.IGNORE_CASE), "").trim()
        if (query.isEmpty()) { activity.speak("What should I play?"); return }
        activity.speak("Playing $query 🎵")
        val intent = Intent(Intent.ACTION_SEARCH).apply {
            setPackage("com.google.android.youtube")
            putExtra("query", query)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        try { context.startActivity(intent) } catch (e: Exception) {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=${Uri.encode(query)}")))
        }
    }

    private fun openApp(command: String) {
        val appName = command.replace(Regex("^(open|launch)\\s+", RegexOption.IGNORE_CASE), "").trim()
        activity.speak("Opening $appName 🚀")
        val pm = context.packageManager
        val foundApp = pm.getInstalledApplications(0).firstOrNull { 
            val label = pm.getApplicationLabel(it).toString().lowercase()
            label == appName || label.contains(appName)
        }
        if (foundApp != null) {
            val intent = pm.getLaunchIntentForPackage(foundApp.packageName)
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
            } else activity.speak("Can't launch it.")
        } else {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=$appName"))
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    private fun tellTime() {
        activity.speak("It's " + SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date()) + " 🕒")
    }

    private fun tellDate() {
        activity.speak("Today is " + SimpleDateFormat("EEEE, MMMM d", Locale.getDefault()).format(Date()) + " 📅")
    }

    private fun fetchWeather(city: String) {
        backgroundSearch("weather in ${if (city.isEmpty()) "Visakhapatnam" else city}")
    }

    private fun handleCall(command: String) {
        val name = command.replace(Regex("^(call|ring)\\s+", RegexOption.IGNORE_CASE), "").trim()
        if (name.isEmpty()) { 
            val intent = Intent(Intent.ACTION_DIAL)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            return 
        }
        val number = lookupContact(name)
        if (number != null) {
            activity.speak("Calling $name 📞")
            val intent = Intent(Intent.ACTION_CALL, Uri.parse("tel:$number")).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK }
            try { context.startActivity(intent) } catch (e: Exception) { 
                val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number"))
                dialIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(dialIntent) 
            }
        } else { 
            activity.speak("Contact not found.")
            val intent = Intent(Intent.ACTION_DIAL)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent) 
        }
    }

    private fun lookupContact(name: String): String? {
        val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val selection = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?"
        context.contentResolver.query(uri, arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER), selection, arrayOf("%$name%"), null)?.use {
            if (it.moveToFirst()) return it.getString(0)
        }
        return null
    }

    private fun controlMedia(action: String) {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val keyCode = android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        audioManager.dispatchMediaKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, keyCode))
        audioManager.dispatchMediaKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, keyCode))
        activity.speak("Done ✅")
    }

    private fun navigate(dest: String) {
        activity.speak("Navigating to $dest 📍")
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=${Uri.encode(dest)}")).apply { setPackage("com.google.android.apps.maps") }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try { context.startActivity(intent) } catch(e: Exception) { fallbackToBrowser("directions to $dest") }
    }

    private fun setAlarm(cmd: String) {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    private fun setTimer(cmd: String) {
        val intent = Intent(AlarmClock.ACTION_SET_TIMER)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    private fun checkBattery() {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as android.os.BatteryManager
        activity.speak("Battery is at ${bm.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY)} percent 🔋")
    }

    private fun tellJoke() {
        activity.speak(listOf("Why do programmers prefer dark mode? Because light attracts bugs! 😂", "Why did the smartphone go to school? To improve its cell-f esteem! 🤣").random())
    }

    private fun extractLocation(cmd: String) = cmd.replace(Regex("weather|temperature|forecast|in|at|for", RegexOption.IGNORE_CASE), "").trim()
    private fun extractDestination(cmd: String) = cmd.replace(Regex("navigate to|directions to|take me to", RegexOption.IGNORE_CASE), "").trim()
    
    private fun greet() = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
        in 0..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        else -> "Good evening"
    } + "! I'm R.Ai. How can I help?"
    fun updateApiKey(newKey: String) {
        geminiHelper.updateApiKey(newKey)
    }

    fun analyzeImage(bitmap: Bitmap, query: String) {
        activity.updateStatus("R.Ai is analyzing the image...")
        val prompt = if (query.contains("describe") || query.contains("see")) {
            "Describe exactly what you see in this image."
        } else {
            "Analyze this image and answer the user's query: $query"
        }

        geminiHelper.generateVisualResponse(prompt, bitmap) { response ->
            handler.post {
                if (response != null) {
                    activity.appendConversation("R.Ai", response)
                    activity.speak(response)
                    activity.updateStatus("Ready")
                } else {
                    activity.speak("I'm sorry, I couldn't analyze the image. Please try again.")
                    activity.updateStatus("Error")
                }
            }
        }
    }
}
