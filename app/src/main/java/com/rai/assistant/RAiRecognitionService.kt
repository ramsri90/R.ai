package com.rai.assistant

import android.content.Intent
import android.speech.RecognitionService

class RAiRecognitionService : RecognitionService() {
    override fun onStartListening(recognizerIntent: Intent?, listener: Callback?) {
        // Implementation for starting listening
    }

    override fun onCancel(listener: Callback?) {
        // Implementation for canceling listening
    }

    override fun onStopListening(listener: Callback?) {
        // Implementation for stopping listening
    }
}
