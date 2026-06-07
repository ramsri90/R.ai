# 🎙️ R.Ai — Personal AI Assistant for Android

A fully functional Android AI assistant app that wakes on "Hey R.Ai" and handles
a wide range of commands including calls, music, search, weather, volume control, and more.

---

## 📁 Project Structure

```
RAiAssistant/
├── app/
│   ├── build.gradle
│   ├── proguard-rules.pro
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── java/com.rai.assistant/
│       │   ├── MainActivity.kt          ← Core UI + Speech Recognition
│       │   ├── CommandHandler.kt        ← All command logic
│       │   ├── WakeWordService.kt       ← Background foreground service
│       │   └── BootReceiver.kt          ← Auto-start on device boot
│       └── res/
│           ├── layout/activity_main.xml ← Full UI layout
│           ├── values/colors.xml        ← Neon dark color palette
│           ├── values/themes.xml        ← App theme
│           ├── values/strings.xml       ← String resources
│           └── drawable/               ← Glow/neon UI assets
├── build.gradle
├── settings.gradle
└── gradle.properties
```

---

## 🚀 Setup Instructions

### 1. Open in Android Studio
- Open Android Studio → **Open an Existing Project**
- Select the `RAiAssistant` folder

### 2. Sync Gradle
- Wait for Gradle sync to complete
- Required dependencies are auto-downloaded (OkHttp, Material, Lottie)

### 3. (Optional) Add Weather API Key
- Get a **free** API key from https://openweathermap.org/api
- Open `CommandHandler.kt` and replace:
  ```kotlin
  private val WEATHER_API_KEY = "YOUR_OPENWEATHERMAP_API_KEY"
  ```
  with your actual key.
- Without the key, weather commands will open Google search as fallback.

### 4. Build & Run
- Connect an Android device (API 26+) or use an emulator
- Click **Run ▶**
- Grant all requested permissions when prompted

---

## 🎙️ Supported Commands

### ⏰ Time & Date
| Say | Action |
|-----|--------|
| "What's the time" | Speaks current time |
| "What's today's date" | Speaks full date |

### 🌤️ Weather
| Say | Action |
|-----|--------|
| "Weather" | Weather for your city |
| "Weather in Mumbai" | Weather for specific city |
| "What's the temperature" | Current temperature |

### 📞 Calls
| Say | Action |
|-----|--------|
| "Call Rahul" | Looks up contact and calls |
| "Ring mom" | Calls contact named mom |
| "Call" | Opens dialer |

### 🎵 Music
| Say | Action |
|-----|--------|
| "Play music" | Opens music player |
| "Play Bollywood songs" | Searches YouTube Music |
| "Pause music" | Sends pause media key |
| "Next song" | Skips to next track |
| "Previous song" | Goes back |

### 🔊 Volume
| Say | Action |
|-----|--------|
| "Volume up / Increase volume" | Raises media volume |
| "Volume down / Reduce volume" | Lowers media volume |
| "Mute" | Mutes media stream |
| "Unmute" | Unmutes |
| "Max volume" | Sets to maximum |

### 📱 Open Apps
| Say | Action |
|-----|--------|
| "Open WhatsApp" | Launches WhatsApp |
| "Open YouTube" | Launches YouTube |
| "Open Instagram" | Launches Instagram |
| "Open Chrome" | Launches Chrome |
| "Open Calculator" | Opens calculator |
| "Open Settings" | Opens system settings |
| *(any app name)* | Opens or searches Play Store |

### 🔍 Search
| Say | Action |
|-----|--------|
| "Search React hooks" | Google search |
| "Google Python tutorial" | Google search |
| "YouTube lo-fi music" | YouTube search |
| "Search YouTube cricket" | YouTube search |

### 🗺️ Navigation
| Say | Action |
|-----|--------|
| "Navigate to Vizag beach" | Opens Google Maps navigation |
| "Directions to airport" | Maps directions |
| "Take me to GVPCE" | Maps navigation |

### ⏱️ Alarm & Timer
| Say | Action |
|-----|--------|
| "Set alarm for 7 AM" | Creates alarm |
| "Wake me at 6:30" | Creates alarm |
| "Set timer for 10 minutes" | Sets countdown timer |

### ⚙️ System
| Say | Action |
|-----|--------|
| "Turn on WiFi" | Opens WiFi settings |
| "Turn on Bluetooth" | Opens Bluetooth settings |
| "Brightness" | Opens display settings |
| "Open camera" | Launches camera |
| "Check battery" | Reports battery % |

### 💬 Messages
| Say | Action |
|-----|--------|
| "Send message to Priya" | Opens messaging app |
| "Text mom" | Opens SMS |

---

## 🛡️ Permissions Required

| Permission | Purpose |
|-----------|---------|
| `RECORD_AUDIO` | Voice recognition |
| `CALL_PHONE` | Making phone calls |
| `READ_CONTACTS` | Looking up contacts by name |
| `INTERNET` | Weather API, web search |
| `ACCESS_FINE_LOCATION` | Location-based weather |
| `FOREGROUND_SERVICE` | Background wake word service |
| `MODIFY_AUDIO_SETTINGS` | Volume control |
| `RECEIVE_BOOT_COMPLETED` | Auto-start on reboot |

---

## 🎨 UI Features
- **Dark neon theme** with cyan glow accents
- **Animated mic button** that pulses while listening
- **Conversation history** scrollable chat display
- **Quick action chips** for common commands
- **Wake word toggle** switch for hands-free mode
- Real-time status updates

---

## 🔧 Technical Details

| Component | Technology |
|-----------|-----------|
| Language | Kotlin |
| Min SDK | API 26 (Android 8.0) |
| Target SDK | API 34 (Android 14) |
| Speech Recognition | Android `SpeechRecognizer` API |
| Text to Speech | Android `TextToSpeech` API |
| Background Service | Foreground Service with notification |
| Networking | OkHttp3 |
| UI | Material Components + Custom drawables |

---

## 📝 Notes

- Wake word detection uses Android's built-in speech recognizer (no offline model needed)
- All processing is on-device except weather (requires internet)
- The app works without weather API — falls back to Google search
- For production: consider using a proper wake word engine like Porcupine for true always-on detection

---

*Rebranded to R.Ai · 2026*
