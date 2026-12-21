package com.nayoncodex.ulton

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

data class ChatTurn(val fromUser: Boolean, val text: String)

object AiClient {

    /** Reply on main thread. provider = "Gemini"/"Groq"/"" ; error != null when failed. */
    fun ask(
        ctx: Context,
        history: List<ChatTurn>,
        userText: String,
        callback: (reply: String?, provider: String, error: String?) -> Unit
    ) {
        val geminiKey = Prefs.geminiKey(ctx)
        val groqKey = Prefs.groqKey(ctx)
        val zaiKey = Prefs.zaiKey(ctx)
        val system = buildSystem(ctx)
        Thread {
            var lastError: String? = null
            if (geminiKey.isNotEmpty()) {
                try {
                    val reply = callGemini(geminiKey, system, history, userText)
                    post { callback(reply, "Gemini", null) }
                    return@Thread
                } catch (e: Exception) {
                    lastError = "Gemini: ${e.message}"
                }
            }
            if (groqKey.isNotEmpty()) {
                try {
                    val reply = callOpenAiCompatible(
                        "https://api.groq.com/openai/v1/chat/completions",
                        "llama-3.3-70b-versatile", groqKey, system, history, userText, maxTokensField = "max_completion_tokens"
                    )
                    post { callback(reply, "Groq", null) }
                    return@Thread
                } catch (e: Exception) {
                    lastError = (lastError?.plus(" | ") ?: "") + "Groq: ${e.message}"
                }
            }
            if (zaiKey.isNotEmpty()) {
                try {
                    val reply = callOpenAiCompatible(
                        "https://api.z.ai/api/paas/v4/chat/completions",
                        "glm-4.7-flash", zaiKey, system, history, userText, disableThinking = true
                    )
                    post { callback(reply, "Z.AI", null) }
                    return@Thread
                } catch (e: Exception) {
                    lastError = (lastError?.plus(" | ") ?: "") + "Z.AI: ${e.message}"
                }
            }
            val err = lastError ?: "কোনো API কী দেওয়া হয়নি"
            post { callback(null, "", err) }
        }.start()
    }

    private fun post(block: () -> Unit) = Handler(Looper.getMainLooper()).post(block)

    private fun buildSystem(ctx: Context): String {
        val sb = StringBuilder(Prefs.personality(ctx))
        sb.append("\nতোমার নাম ").append(Prefs.assistantName(ctx))
            .append("। ব্যবহারকারীকে '").append(Prefs.userTitle(ctx)).append("' বলে ডাকো।")
        sb.append("\nউত্তর সংক্ষিপ্ত ও স্পষ্ট রাখো (সাধারণত ১-৪ বাক্য), কারণ উত্তর গলায়ও শোনানো হবে।")
        val memory = Prefs.memoryList(ctx)
        if (memory.isNotEmpty()) {
            sb.append("\nমাস্টার সম্পর্কে মনে রাখা তথ্য:\n")
            memory.takeLast(30).forEach { sb.append("- ").append(it).append("\n") }
        }
        val tasks = Prefs.taskList(ctx).filter { it.startsWith("0|") }.map { it.drop(2) }
        if (tasks.isNotEmpty()) {
            sb.append("\nআজকের বাকি কাজ: ").append(tasks.joinToString(", "))
        }
        return sb.toString()
    }

    private fun callGemini(key: String, system: String, history: List<ChatTurn>, userText: String): String {
        val contents = JSONArray()
        history.takeLast(10).forEach { turn ->
            contents.put(
                JSONObject()
                    .put("role", if (turn.fromUser) "user" else "model")
                    .put("parts", JSONArray().put(JSONObject().put("text", turn.text)))
            )
        }
        contents.put(
            JSONObject().put("role", "user")
                .put("parts", JSONArray().put(JSONObject().put("text", userText)))
        )
        val body = JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
            .put("contents", contents)
            .put("generationConfig", JSONObject().put("temperature", 0.7).put("maxOutputTokens", 800))
        val url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash-lite:generateContent"
        val json = httpPost(url, body.toString(), mapOf("x-goog-api-key" to key))
        val candidates = json.optJSONArray("candidates")
            ?: throw Exception(safeError(json))
        if (candidates.length() == 0) {
            val blocked = json.optJSONObject("promptFeedback")?.optString("blockReason").orEmpty()
            throw Exception(if (blocked.isNotEmpty()) "উত্তর ব্লক হয়েছে ($blocked)" else "খালি উত্তর")
        }
        val parts = candidates.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")
            ?: throw Exception("উত্তর পড়া যায়নি")
        val sb = StringBuilder()
        for (i in 0 until parts.length()) sb.append(parts.optJSONObject(i)?.optString("text") ?: "")
        val text = sb.toString().trim()
        if (text.isEmpty()) throw Exception("খালি উত্তর")
        return text
    }

    private fun callOpenAiCompatible(
        url: String, model: String, key: String,
        system: String, history: List<ChatTurn>, userText: String,
        disableThinking: Boolean = false,
        maxTokensField: String = "max_tokens"
    ): String {
        val messages = JSONArray()
        messages.put(JSONObject().put("role", "system").put("content", system))
        history.takeLast(10).forEach { turn ->
            messages.put(
                JSONObject()
                    .put("role", if (turn.fromUser) "user" else "assistant")
                    .put("content", turn.text)
            )
        }
        messages.put(JSONObject().put("role", "user").put("content", userText))
        val body = JSONObject()
            .put("model", model)
            .put("messages", messages)
            .put("temperature", 0.7)
            .put(maxTokensField, 800)
        if (disableThinking) {
            body.put("thinking", JSONObject().put("type", "disabled"))
        }
        val json = httpPost(url, body.toString(), mapOf("Authorization" to "Bearer $key"))
        val choices = json.optJSONArray("choices")
            ?: throw Exception(safeError(json))
        val text = choices.optJSONObject(0)?.optJSONObject("message")?.optString("content")?.trim() ?: ""
        if (text.isEmpty()) throw Exception("খালি উত্তর")
        return text
    }

    private fun safeError(json: JSONObject): String =
        (json.optJSONObject("error")?.optString("message")?.takeIf { it.isNotEmpty() } ?: "খালি উত্তর")
            .take(200)

    private fun httpPost(url: String, body: String, headers: Map<String, String>): JSONObject {
        require(url.startsWith("https://")) { "শুধু HTTPS" }
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.connectTimeout = 20000
        conn.readTimeout = 60000
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json")
        headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }
        conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.let {
                BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r ->
                    val buf = CharArray(8192); val sb = StringBuilder()
                    while (true) {
                        val n = r.read(buf); if (n < 0) break
                        sb.append(buf, 0, n)
                        if (sb.length > 1_000_000) throw Exception("উত্তর অতিরিক্ত বড়")
                    }
                    sb.toString()
                }
            } ?: ""
            val json = try { JSONObject(text) } catch (e: Exception) { JSONObject() }
            if (code !in 200..299) throw Exception(safeError(json).takeIf { it != "খালি উত্তর" } ?: "HTTP $code")
            return json
        } finally {
            conn.disconnect()
        }
    }
}
