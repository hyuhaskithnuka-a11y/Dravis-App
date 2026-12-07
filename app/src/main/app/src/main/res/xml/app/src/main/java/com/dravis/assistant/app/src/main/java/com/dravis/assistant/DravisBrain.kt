package com.dravis.assistant

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

class DravisBrain(private val context: Context, private val apiKey: String) {

    private val prefs = context.getSharedPreferences("dravis_memory", Context.MODE_PRIVATE)

    fun saveFact(fact: String) {
        val current = getMemory()
        val updated = if (current.isBlank()) fact else "$current; $fact"
        prefs.edit().putString("user_facts", updated).apply()
    }

    fun getMemory(): String = prefs.getString("user_facts", "") ?: ""

    suspend fun askDravis(userMessage: String, screenContext: String): String = withContext(Dispatchers.IO) {
        val lower = userMessage.lowercase()
        if (lower.contains("generate image") || lower.contains("draw") ||
            lower.contains("make video") || lower.contains("generate video")) {
            return@withContext "I do not generate images or videos, sir."
        }

        val systemInstruction = """
            You are Dravis, a loyal, concise voice assistant.
            Rules:
            - Never generate images or videos.
            - Use Google Search when current/live web information is needed.
            - Remember user facts: ${getMemory()}
            - Current screen text: $screenContext
        """.trimIndent()

        val body = JSONObject().apply {
            put("systemInstruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", systemInstruction)))
            })
            put("contents", JSONArray().put(
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", userMessage)))
            ))
            put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject())))
        }

        val url = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=$apiKey")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            setRequestProperty("Content-Type", "application/json")
            doOutput = true
        }

        OutputStreamWriter(conn.outputStream).use { it.write(body.toString()) }
        val responseText = conn.inputStream.bufferedReader().use { it.readText() }
        val json = JSONObject(responseText)
        val candidates = json.optJSONArray("candidates") ?: return@withContext "No response, sir."
        val parts = candidates.getJSONObject(0).getJSONObject("content").getJSONArray("parts")
        return@withContext parts.getJSONObject(0).optString("text", "Done, sir.")
    }
}
