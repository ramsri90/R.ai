package com.rai.assistant

import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import android.graphics.Bitmap
import java.io.ByteArrayOutputStream
import android.util.Base64
import java.io.IOException

class GeminiHelper(private var apiKey: String) {

    private val client = OkHttpClient()
    private val JSON = "application/json; charset=utf-8".toMediaType()
    private val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models/gemini-1.5-flash:generateContent"

    fun updateApiKey(newKey: String) {
        apiKey = newKey
    }

    fun generateResponse(prompt: String, callback: (String?) -> Unit) {
        generateGeminiRequest(prompt, null, callback)
    }

    fun generateVisualResponse(prompt: String, bitmap: Bitmap, callback: (String?) -> Unit) {
        val base64Image = encodeImageToBase64(bitmap)
        generateGeminiRequest(prompt, base64Image, callback)
    }

    private fun generateGeminiRequest(prompt: String, base64Image: String?, callback: (String?) -> Unit) {
        if (apiKey == "YOUR_GEMINI_API_KEY") {
            callback(null)
            return
        }

        val requestBody = JSONObject().apply {
            put("contents", JSONArray().apply {
                put(JSONObject().apply {
                    put("parts", JSONArray().apply {
                        // Text part
                        put(JSONObject().apply {
                            put("text", "You are R.Ai, a helpful AI assistant. $prompt")
                        })
                        // Optional Image part
                        if (base64Image != null) {
                            put(JSONObject().apply {
                                put("inline_data", JSONObject().apply {
                                    put("mime_type", "image/jpeg")
                                    put("data", base64Image)
                                })
                            })
                        }
                    })
                })
            })
        }

        val url = "$BASE_URL?key=$apiKey"
        val request = Request.Builder()
            .url(url)
            .post(requestBody.toString().toRequestBody(JSON))
            .build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                callback(null)
            }

            override fun onResponse(call: Call, response: Response) {
                val body = response.body?.string()
                if (response.isSuccessful && body != null) {
                    try {
                        val json = JSONObject(body)
                        val text = json.getJSONArray("candidates")
                            .getJSONObject(0)
                            .getJSONObject("content")
                            .getJSONArray("parts")
                            .getJSONObject(0)
                            .getString("text")
                        callback(text)
                    } catch (e: Exception) {
                        callback(null)
                    }
                } else {
                    callback(null)
                }
            }
        })
    }

    private fun encodeImageToBase64(bitmap: Bitmap): String {
        val outputStream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 70, outputStream)
        val byteArray = outputStream.toByteArray()
        return Base64.encodeToString(byteArray, Base64.NO_WRAP)
    }
}
