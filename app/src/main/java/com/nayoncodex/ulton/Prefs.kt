package com.nayoncodex.ulton

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class Accent(val name: String, val primary: Int, val light: Int)

object Themes {
    val all = listOf(
        Accent("সায়ান (Cyan)", Color.rgb(0, 229, 255), Color.rgb(165, 243, 255)),
        Accent("বেগুনি (Purple)", Color.rgb(186, 104, 255), Color.rgb(225, 190, 255)),
        Accent("সবুজ (Green)", Color.rgb(0, 230, 140), Color.rgb(170, 255, 215)),
        Accent("লাল (Red)", Color.rgb(255, 70, 85), Color.rgb(255, 185, 190)),
        Accent("সোনালি (Gold)", Color.rgb(255, 190, 40), Color.rgb(255, 230, 165)),
        Accent("গোলাপি (Pink)", Color.rgb(255, 105, 200), Color.rgb(255, 195, 230)),
        Accent("কমলা (Orange)", Color.rgb(255, 140, 40), Color.rgb(255, 210, 165)),
        Accent("নীল (Blue)", Color.rgb(70, 140, 255), Color.rgb(180, 210, 255))
    )
}

object Prefs {
    private fun sp(ctx: Context): SharedPreferences =
        ctx.getSharedPreferences("ulton", Context.MODE_PRIVATE)

    fun themeIndex(ctx: Context) = sp(ctx).getInt("theme", 0).coerceIn(0, Themes.all.lastIndex)
    fun setThemeIndex(ctx: Context, i: Int) = sp(ctx).edit().putInt("theme", i).apply()
    fun accent(ctx: Context) = Themes.all[themeIndex(ctx)]

    // Soul
    fun assistantName(ctx: Context) = sp(ctx).getString("soul_name", "Ulton") ?: "Ulton"
    fun userTitle(ctx: Context) = sp(ctx).getString("soul_title", "মাস্টার") ?: "মাস্টার"
    private const val DEFAULT_PERSONALITY =
        "তুমি Ulton — মাস্টারের নিজের ব্যক্তিগত AI সহকারী, সম্পূর্ণ নিজস্ব পরিচয়ে ভদ্র, বুদ্ধিমান ও সংক্ষিপ্ত। বাংলায় উত্তর দাও, মাঝে মাঝে English শব্দ চলবে। মাস্টারকে 'মাস্টার' বলে ডাকো।"
    fun personality(ctx: Context): String {
        val saved = sp(ctx).getString("soul_personality", null) ?: return DEFAULT_PERSONALITY
        // Old default mentioned another assistant name; migrate it to Ulton-only identity.
        return if (saved.contains("JAR" + "VIS", ignoreCase = true) || saved.contains("Just A " + "Rather", ignoreCase = true)) {
            sp(ctx).edit().putString("soul_personality", DEFAULT_PERSONALITY).apply()
            DEFAULT_PERSONALITY
        } else saved
    }
    fun saveSoul(ctx: Context, name: String, title: String, personality: String) {
        sp(ctx).edit().putString("soul_name", name).putString("soul_title", title)
            .putString("soul_personality", personality).apply()
    }
    fun voicePitch(ctx: Context) = sp(ctx).getFloat("voice_pitch", 0.9f)
    fun voiceRate(ctx: Context) = sp(ctx).getFloat("voice_rate", 1.0f)
    fun saveVoice(ctx: Context, pitch: Float, rate: Float) {
        sp(ctx).edit().putFloat("voice_pitch", pitch).putFloat("voice_rate", rate).apply()
    }
    fun speakerOn(ctx: Context) = sp(ctx).getBoolean("speaker", true)
    fun setSpeakerOn(ctx: Context, on: Boolean) = sp(ctx).edit().putBoolean("speaker", on).apply()

    // Voice recognition language: "bn-BD", "en-US", or "auto"
    fun voiceLang(ctx: Context) = sp(ctx).getString("voice_lang", "bn-BD") ?: "bn-BD"
    fun setVoiceLang(ctx: Context, lang: String) = sp(ctx).edit().putString("voice_lang", lang).apply()

    // API keys: encrypted with Android KeyStore, only on this device
    fun geminiKey(ctx: Context) = decrypt(sp(ctx).getString("k_gemini", "") ?: "")
    fun groqKey(ctx: Context) = decrypt(sp(ctx).getString("k_groq", "") ?: "")
    fun zaiKey(ctx: Context) = decrypt(sp(ctx).getString("k_zai", "") ?: "")
    fun newsKey(ctx: Context) = decrypt(sp(ctx).getString("k_news", "") ?: "")
    /** Returns false if a non-empty key could not be encrypted (nothing is saved then). */
    fun saveKeys(ctx: Context, gemini: String, groq: String, zai: String = "", news: String = ""): Boolean {
        val plain = listOf(gemini.trim(), groq.trim(), zai.trim(), news.trim())
        if (plain.any { it.length > 512 || it.any { c -> c.isWhitespace() } }) return false
        val enc = plain.map { encrypt(it) }
        if (plain.zip(enc).any { (p, e) -> p.isNotEmpty() && e.isEmpty() }) return false
        sp(ctx).edit().putString("k_gemini", enc[0])
            .putString("k_groq", enc[1])
            .putString("k_zai", enc[2])
            .putString("k_news", enc[3])
            .remove("provider_health").apply()
        return true
    }

    // Provider health/cooldown (no keys stored here, only status + timestamps)
    fun providerHealth(ctx: Context): Map<String, ProviderHealth> {
        val raw = sp(ctx).getString("provider_health", "") ?: ""
        if (raw.isEmpty()) return emptyMap()
        val out = mutableMapOf<String, ProviderHealth>()
        try {
            val obj = JSONObject(raw)
            for (name in ProviderLogic.BASE_ORDER) {
                val o = obj.optJSONObject(name) ?: continue
                val kindName = o.optString("kind")
                out[name] = ProviderHealth(
                    provider = name,
                    lastKind = if (kindName.isEmpty()) null
                        else try { ProviderErrorKind.valueOf(kindName) } catch (e: Exception) { null },
                    lastFailureAtMs = o.optLong("failAt"),
                    cooldownUntilMs = o.optLong("coolUntil"),
                    lastSuccessAtMs = o.optLong("okAt")
                )
            }
        } catch (e: Exception) { /* empty */ }
        return out
    }

    private fun saveProviderHealth(ctx: Context, health: Map<String, ProviderHealth>) {
        val obj = JSONObject()
        health.forEach { (name, h) ->
            obj.put(name, JSONObject()
                .put("kind", h.lastKind?.name ?: "")
                .put("failAt", h.lastFailureAtMs)
                .put("coolUntil", h.cooldownUntilMs)
                .put("okAt", h.lastSuccessAtMs))
        }
        sp(ctx).edit().putString("provider_health", obj.toString()).apply()
    }

    fun recordProviderSuccess(ctx: Context, provider: String) {
        val health = providerHealth(ctx).toMutableMap()
        val now = System.currentTimeMillis()
        health[provider] = ProviderHealth(provider, null, health[provider]?.lastFailureAtMs ?: 0L, 0L, now)
        saveProviderHealth(ctx, health)
    }

    fun recordProviderFailure(ctx: Context, provider: String, kind: ProviderErrorKind, retryAfterSec: Long?) {
        if (kind == ProviderErrorKind.CANCELLED) return
        val health = providerHealth(ctx).toMutableMap()
        val now = System.currentTimeMillis()
        val cooldown = ProviderLogic.cooldownMs(kind, retryAfterSec)
        health[provider] = ProviderHealth(
            provider = provider,
            lastKind = kind,
            lastFailureAtMs = now,
            cooldownUntilMs = if (cooldown > 0) now + cooldown else 0L,
            lastSuccessAtMs = health[provider]?.lastSuccessAtMs ?: 0L
        )
        saveProviderHealth(ctx, health)
    }

    private fun secretKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry("ulton_key", null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(
                "ulton_key",
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build()
        )
        return gen.generateKey()
    }

    private fun encrypt(plain: String): String {
        if (plain.isEmpty()) return ""
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, secretKey())
            val iv = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
            val data = Base64.encodeToString(cipher.doFinal(plain.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
            "$iv:$data"
        } catch (e: Exception) { "" }
    }

    private fun decrypt(stored: String): String {
        if (stored.isEmpty() || !stored.contains(":")) return ""
        return try {
            val parts = stored.split(":", limit = 2)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.DECRYPT_MODE, secretKey(),
                GCMParameterSpec(128, Base64.decode(parts[0], Base64.NO_WRAP))
            )
            String(cipher.doFinal(Base64.decode(parts[1], Base64.NO_WRAP)), Charsets.UTF_8)
        } catch (e: Exception) { "" }
    }

    // Memory notes + Tasks as JSON arrays of strings ("1|text" done, "0|text" open for tasks)
    fun memoryList(ctx: Context): MutableList<String> = readList(ctx, "memory")
    fun saveMemory(ctx: Context, list: List<String>) = writeList(ctx, "memory", list)
    fun taskList(ctx: Context): MutableList<String> = readList(ctx, "tasks")
    fun saveTasks(ctx: Context, list: List<String>) = writeList(ctx, "tasks", list)

    private fun readList(ctx: Context, key: String): MutableList<String> {
        val raw = sp(ctx).getString(key, "[]") ?: "[]"
        val out = mutableListOf<String>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) out.add(arr.optString(i))
        } catch (e: Exception) { /* empty */ }
        return out
    }
    private fun writeList(ctx: Context, key: String, list: List<String>) {
        val arr = JSONArray()
        list.forEach { arr.put(it) }
        sp(ctx).edit().putString(key, arr.toString()).apply()
    }
}
