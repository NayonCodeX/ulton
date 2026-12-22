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

/** Handle for cancelling an in-flight AI request. Late results are dropped. */
class RequestHandle {
    @Volatile var cancelled: Boolean = false
        private set
    @Volatile internal var connection: HttpURLConnection? = null

    fun cancel() {
        cancelled = true
        try { connection?.disconnect() } catch (e: Exception) { /* best effort */ }
    }
}

class ProviderException(
    val kind: ProviderErrorKind,
    message: String,
    val retryAfterSec: Long? = null
) : Exception(message)

object AiClient {

    fun ask(
        ctx: Context,
        history: List<ChatTurn>,
        userText: String,
        callback: (reply: String?, provider: String, error: String?) -> Unit
    ): RequestHandle {
        val handle = RequestHandle()
        val appCtx = ctx.applicationContext
        val keys = providerKeys(appCtx)
        val system = buildSystem(appCtx)
        Thread {
            val startMs = System.currentTimeMillis()
            val available = ProviderLogic.BASE_ORDER.filter { !keys[it].isNullOrEmpty() }
            if (available.isEmpty()) {
                if (!handle.cancelled) post { callback(null, "", "কোনো API কী দেওয়া হয়নি, keyless মস্তিষ্কও বন্ধ") }
                return@Thread
            }
            val health = Prefs.providerHealth(appCtx)
            var order = ProviderLogic.orderProviders(available, health, startMs)
            val nonAuth = order.filter {
                !(health[it]?.isCoolingDown(startMs) == true &&
                    health[it]?.lastKind == ProviderErrorKind.AUTH)
            }
            if (nonAuth.isNotEmpty()) order = nonAuth

            val errors = mutableListOf<String>()
            for (provider in order) {
                if (handle.cancelled) return@Thread
                if (ProviderLogic.budgetLeftMs(startMs, System.currentTimeMillis()) <= 0) {
                    errors.add("সময় বাজেট শেষ — আবার চেষ্টা করুন")
                    break
                }
                var attempt = 0
                while (true) {
                    attempt++
                    try {
                        val reply = callProvider(appCtx, provider, keys[provider] ?: "", system, history, userText, handle)
                        if (handle.cancelled) return@Thread
                        Prefs.recordProviderSuccess(appCtx, provider)
                        post { if (!handle.cancelled) callback(reply, provider, null) }
                        return@Thread
                    } catch (e: ProviderException) {
                        if (handle.cancelled || e.kind == ProviderErrorKind.CANCELLED) return@Thread
                        Prefs.recordProviderFailure(appCtx, provider, e.kind, e.retryAfterSec)
                        if (attempt == 1 && ProviderLogic.isRetryable(e.kind) &&
                            ProviderLogic.budgetLeftMs(startMs, System.currentTimeMillis()) > 20_000
                        ) {
                            try { Thread.sleep(1500) } catch (ie: InterruptedException) { return@Thread }
                            if (handle.cancelled) return@Thread
                            continue
                        }
                        errors.add(ProviderLogic.userMessageBn(provider, e.kind))
                        break
                    } catch (e: Exception) {
                        if (handle.cancelled) return@Thread
                        val kind = ProviderLogic.classifyException(e.javaClass.name, e.message)
                        Prefs.recordProviderFailure(appCtx, provider, kind, null)
                        errors.add(ProviderLogic.userMessageBn(provider, kind))
                        break
                    }
                }
            }
            if (!handle.cancelled) {
                val err = if (errors.isEmpty()) "উত্তর পাওয়া যায়নি" else errors.joinToString(" | ")
                post { if (!handle.cancelled) callback(null, "", err) }
            }
        }.start()
        return handle
    }

    /** Key per provider; keyless lanes get a sentinel when enabled, "" when disabled. */
    fun providerKeys(ctx: Context): Map<String, String> {
        val cfReady = Prefs.cloudflareToken(ctx).isNotEmpty() &&
            Prefs.cloudflareAccountId(ctx).isNotEmpty()
        return mapOf(
            "Gemini" to Prefs.geminiKey(ctx),
            "Groq" to Prefs.groqKey(ctx),
            "Z.AI" to Prefs.zaiKey(ctx),
            "OpenRouter" to Prefs.openRouterKey(ctx),
            "SambaNova" to Prefs.sambaNovaKey(ctx),
            "Cloudflare" to if (cfReady) Prefs.cloudflareToken(ctx) else "",
            "Cohere" to Prefs.cohereKey(ctx),
            "NVIDIA" to Prefs.nvidiaKey(ctx),
            "Kilo" to if (Prefs.kiloEnabled(ctx)) "keyless" else "",
            "OVHcloud" to if (Prefs.ovhEnabled(ctx)) "keyless" else ""
        )
    }

    fun testProvider(
        ctx: Context,
        provider: String,
        callback: (reply: String?, error: String?) -> Unit
    ): RequestHandle {
        val handle = RequestHandle()
        val appCtx = ctx.applicationContext
        val key = providerKeys(appCtx)[provider] ?: ""
        if (key.isEmpty()) {
            post { callback(null, ProviderLogic.userMessageBn(provider, ProviderErrorKind.NO_KEY)) }
            return handle
        }
        Thread {
            try {
                val reply = callProvider(appCtx, provider, key, "সংক্ষেপে উত্তর দাও।", emptyList(), "শুধু বলো: ঠিক আছে, মাস্টার।", handle)
                if (handle.cancelled) return@Thread
                Prefs.recordProviderSuccess(appCtx, provider)
                post { if (!handle.cancelled) callback(reply, null) }
            } catch (e: ProviderException) {
                if (handle.cancelled) return@Thread
                Prefs.recordProviderFailure(appCtx, provider, e.kind, e.retryAfterSec)
                post { if (!handle.cancelled) callback(null, ProviderLogic.userMessageBn(provider, e.kind)) }
            } catch (e: Exception) {
                if (handle.cancelled) return@Thread
                val kind = ProviderLogic.classifyException(e.javaClass.name, e.message)
                Prefs.recordProviderFailure(appCtx, provider, kind, null)
                post { if (!handle.cancelled) callback(null, ProviderLogic.userMessageBn(provider, kind)) }
            }
        }.start()
        return handle
    }

    private fun callProvider(
        ctx: Context, provider: String, key: String, system: String,
        history: List<ChatTurn>, userText: String, handle: RequestHandle
    ): String = when (provider) {
        "Gemini" -> callGemini(key, system, history, userText, handle)
        "Groq" -> callOpenAiCompatible(
            "https://api.groq.com/openai/v1/chat/completions",
            "llama-3.3-70b-versatile", key, system, history, userText, handle,
            maxTokensField = "max_completion_tokens"
        )
        "Z.AI" -> callOpenAiCompatible(
            "https://api.z.ai/api/paas/v4/chat/completions",
            "glm-4.7-flash", key, system, history, userText, handle, disableThinking = true
        )
        "OpenRouter" -> callOpenAiCompatible(
            "https://openrouter.ai/api/v1/chat/completions",
            "openrouter/free", key, system, history, userText, handle
        )
        "SambaNova" -> callOpenAiCompatible(
            "https://api.sambanova.ai/v1/chat/completions",
            "Meta-Llama-3.3-70B-Instruct", key, system, history, userText, handle
        )
        "Cloudflare" -> {
            val accountId = Prefs.cloudflareAccountId(ctx)
            if (!accountId.matches(Regex("[A-Za-z0-9_-]+"))) {
                throw ProviderException(ProviderErrorKind.AUTH, "Cloudflare Account ID ঠিক নয়")
            }
            callOpenAiCompatible(
                "https://api.cloudflare.com/client/v4/accounts/$accountId/ai/v1/chat/completions",
                "@cf/meta/llama-3.3-70b-instruct-fp8-fast", key, system, history, userText, handle
            )
        }
        "Cohere" -> callCohere(key, system, history, userText, handle)
        "NVIDIA" -> callOpenAiCompatible(
            "https://integrate.api.nvidia.com/v1/chat/completions",
            "meta/llama-3.3-70b-instruct", key, system, history, userText, handle
        )
        "Kilo" -> callOpenAiCompatible(
            "https://ai-gateway.kilo.ai/api/v1/chat/completions",
            "kilo-auto/free", "", system, history, userText, handle
        )
        else -> callOpenAiCompatible( // OVHcloud anonymous lane
            "https://oai.endpoints.kepler.ai.cloud.ovh.net/v1/chat/completions",
            "Meta-Llama-3_3-70B-Instruct", "", system, history, userText, handle
        )
    }

    private fun callCohere(
        key: String, system: String, history: List<ChatTurn>, userText: String, handle: RequestHandle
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
            .put("model", "command-a-03-2025")
            .put("messages", messages)
            .put("temperature", 0.7)
            .put("max_tokens", 800)
        val json = httpPost(
            "https://api.cohere.com/v2/chat", body.toString(),
            mapOf("Authorization" to "Bearer $key"), handle
        )
        val content = json.optJSONObject("message")?.optJSONArray("content")
            ?: throw ProviderException(ProviderErrorKind.EMPTY, safeError(json))
        val sb = StringBuilder()
        for (i in 0 until content.length()) {
            val part = content.optJSONObject(i) ?: continue
            if (part.optString("type") == "text") sb.append(part.optString("text"))
        }
        val text = sb.toString().trim()
        if (text.isEmpty()) throw ProviderException(ProviderErrorKind.EMPTY, "খালি উত্তর")
        return text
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
            memory.takeLast(30).forEach { sb.append("- ").append(it.take(300)).append("\n") }
        }
        val tasks = Prefs.taskList(ctx).filter { it.startsWith("0|") }.map { it.drop(2) }
        if (tasks.isNotEmpty()) {
            sb.append("\nআজকের বাকি কাজ: ").append(tasks.joinToString(", "))
        }
        return sb.toString()
    }

    private fun callGemini(
        key: String, system: String, history: List<ChatTurn>, userText: String, handle: RequestHandle
    ): String {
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
        val json = httpPost(url, body.toString(), mapOf("x-goog-api-key" to key), handle)
        val candidates = json.optJSONArray("candidates")
            ?: throw ProviderException(ProviderErrorKind.EMPTY, safeError(json))
        if (candidates.length() == 0) {
            val blocked = json.optJSONObject("promptFeedback")?.optString("blockReason").orEmpty()
            if (blocked.isNotEmpty()) throw ProviderException(ProviderErrorKind.BLOCKED, "উত্তর ব্লক হয়েছে ($blocked)")
            throw ProviderException(ProviderErrorKind.EMPTY, "খালি উত্তর")
        }
        val parts = candidates.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")
            ?: throw ProviderException(ProviderErrorKind.EMPTY, "উত্তর পড়া যায়নি")
        val sb = StringBuilder()
        for (i in 0 until parts.length()) sb.append(parts.optJSONObject(i)?.optString("text") ?: "")
        val text = sb.toString().trim()
        if (text.isEmpty()) throw ProviderException(ProviderErrorKind.EMPTY, "খালি উত্তর")
        return text
    }

    private fun callOpenAiCompatible(
        url: String, model: String, key: String,
        system: String, history: List<ChatTurn>, userText: String, handle: RequestHandle,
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
        val headers = if (key.isEmpty()) emptyMap() else mapOf("Authorization" to "Bearer $key")
        val json = httpPost(url, body.toString(), headers, handle)
        val choices = json.optJSONArray("choices")
            ?: throw ProviderException(ProviderErrorKind.EMPTY, safeError(json))
        val text = choices.optJSONObject(0)?.optJSONObject("message")?.optString("content")?.trim() ?: ""
        if (text.isEmpty()) throw ProviderException(ProviderErrorKind.EMPTY, "খালি উত্তর")
        return text
    }

    private fun safeError(json: JSONObject): String =
        (json.optJSONObject("error")?.optString("message")?.takeIf { it.isNotEmpty() } ?: "খালি উত্তর")
            .take(200)

    private fun httpPost(
        url: String, body: String, headers: Map<String, String>, handle: RequestHandle
    ): JSONObject {
        require(url.startsWith("https://")) { "শুধু HTTPS" }
        if (handle.cancelled) throw ProviderException(ProviderErrorKind.CANCELLED, "বাতিল")
        val conn = URL(url).openConnection() as HttpURLConnection
        handle.connection = conn
        conn.requestMethod = "POST"
        conn.connectTimeout = ProviderLogic.CONNECT_TIMEOUT_MS
        conn.readTimeout = ProviderLogic.READ_TIMEOUT_MS
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json")
        headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }
        try {
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            if (handle.cancelled) throw ProviderException(ProviderErrorKind.CANCELLED, "বাতিল")
            val code = conn.responseCode
            val retryAfter = conn.getHeaderField("Retry-After")?.toLongOrNull()
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.let {
                BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r ->
                    val buf = CharArray(8192); val sb = StringBuilder()
                    while (true) {
                        if (handle.cancelled) throw ProviderException(ProviderErrorKind.CANCELLED, "বাতিল")
                        val n = r.read(buf); if (n < 0) break
                        sb.append(buf, 0, n)
                        if (sb.length > 1_000_000) {
                            throw ProviderException(ProviderErrorKind.UNKNOWN, "উত্তর অতিরিক্ত বড়")
                        }
                    }
                    sb.toString()
                }
            } ?: ""
            if (handle.cancelled) throw ProviderException(ProviderErrorKind.CANCELLED, "বাতিল")
            val json = try { JSONObject(text) } catch (e: Exception) { JSONObject() }
            if (code !in 200..299) {
                throw ProviderException(
                    ProviderLogic.classifyHttp(code),
                    safeError(json).takeIf { it != "খালি উত্তর" } ?: "HTTP $code",
                    retryAfter
                )
            }
            return json
        } catch (e: ProviderException) {
            throw e
        } catch (e: Exception) {
            if (handle.cancelled) throw ProviderException(ProviderErrorKind.CANCELLED, "বাতিল")
            throw ProviderException(ProviderLogic.classifyException(e.javaClass.name, e.message), e.message ?: "সমস্যা")
        } finally {
            handle.connection = null
            try { conn.disconnect() } catch (e: Exception) { /* ignore */ }
        }
    }
}
