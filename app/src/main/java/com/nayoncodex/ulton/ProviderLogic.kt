package com.nayoncodex.ulton

/** Pure provider logic (no Android imports) so it can be unit-tested on the JVM. */

enum class ProviderErrorKind { AUTH, RATE_LIMIT, NETWORK, TIMEOUT, SERVER, BLOCKED, EMPTY, NO_KEY, CANCELLED, UNKNOWN }

data class ProviderHealth(
    val provider: String,
    val lastKind: ProviderErrorKind? = null,
    val lastFailureAtMs: Long = 0L,
    val cooldownUntilMs: Long = 0L,
    val lastSuccessAtMs: Long = 0L
) {
    fun isCoolingDown(nowMs: Long): Boolean = cooldownUntilMs > nowMs
}

object ProviderLogic {
    val BASE_ORDER = listOf("Gemini", "Groq", "Z.AI", "OpenRouter", "SambaNova", "Cloudflare", "Cohere", "NVIDIA", "Kilo", "OVHcloud")
    /** Providers usable without any API key (anonymous lane, can be disabled in Settings). */
    val KEYLESS = setOf("Kilo", "OVHcloud")
    const val TOTAL_BUDGET_MS = 75_000L
    const val CONNECT_TIMEOUT_MS = 10_000
    const val READ_TIMEOUT_MS = 30_000

    fun classifyHttp(code: Int): ProviderErrorKind = when {
        code == 401 || code == 403 -> ProviderErrorKind.AUTH
        code == 429 -> ProviderErrorKind.RATE_LIMIT
        code in 500..599 -> ProviderErrorKind.SERVER
        code == 408 -> ProviderErrorKind.TIMEOUT
        code in 400..499 -> ProviderErrorKind.UNKNOWN
        else -> ProviderErrorKind.UNKNOWN
    }

    /** Classify by exception class name + message so it stays JVM-testable. */
    fun classifyException(className: String, message: String?): ProviderErrorKind {
        val name = className.substringAfterLast('.')
        val msg = (message ?: "").lowercase()
        return when {
            name == "SocketTimeoutException" || msg.contains("timed out") || msg.contains("timeout") ->
                ProviderErrorKind.TIMEOUT
            name == "UnknownHostException" || name == "ConnectException" ||
                name == "SocketException" || name == "SSLException" ||
                msg.contains("unable to resolve host") || msg.contains("network is unreachable") ->
                ProviderErrorKind.NETWORK
            msg.contains("ব্লক") || msg.contains("blocked") || msg.contains("safety") ->
                ProviderErrorKind.BLOCKED
            msg.contains("খালি") || msg.contains("empty") -> ProviderErrorKind.EMPTY
            else -> ProviderErrorKind.UNKNOWN
        }
    }

    fun cooldownMs(kind: ProviderErrorKind, retryAfterSec: Long? = null): Long = when (kind) {
        ProviderErrorKind.AUTH -> Long.MAX_VALUE / 4 // until key changes (health cleared on key save)
        ProviderErrorKind.RATE_LIMIT ->
            if (retryAfterSec != null && retryAfterSec > 0) retryAfterSec.coerceAtMost(600) * 1000L else 60_000L
        ProviderErrorKind.SERVER, ProviderErrorKind.NETWORK, ProviderErrorKind.TIMEOUT -> 20_000L
        else -> 0L
    }

    fun isRetryable(kind: ProviderErrorKind): Boolean =
        kind == ProviderErrorKind.NETWORK || kind == ProviderErrorKind.SERVER

    /** Healthy providers first (base order kept), cooling-down ones last (still tried if all cool). */
    fun orderProviders(available: List<String>, health: Map<String, ProviderHealth>, nowMs: Long): List<String> {
        val sorted = available.sortedBy { BASE_ORDER.indexOf(it).let { i -> if (i < 0) 99 else i } }
        val healthy = sorted.filter { health[it]?.isCoolingDown(nowMs) != true }
        val cooling = sorted.filter { health[it]?.isCoolingDown(nowMs) == true }
        return healthy + cooling
    }

    fun budgetLeftMs(startMs: Long, nowMs: Long): Long = TOTAL_BUDGET_MS - (nowMs - startMs)

    fun userMessageBn(provider: String, kind: ProviderErrorKind): String = when (kind) {
        ProviderErrorKind.AUTH -> "$provider: API কী ভুল বা অনুমতি নেই — Settings-এ কী ঠিক করুন"
        ProviderErrorKind.RATE_LIMIT -> "$provider: লিমিট শেষ (rate limit) — কিছুক্ষণ পরে আবার চেষ্টা হবে"
        ProviderErrorKind.NETWORK -> "$provider: ইন্টারনেট সংযোগ পাওয়া যায়নি"
        ProviderErrorKind.TIMEOUT -> "$provider: উত্তর আসতে বেশি দেরি হয়েছে (timeout)"
        ProviderErrorKind.SERVER -> "$provider: সার্ভারে সমস্যা হচ্ছে"
        ProviderErrorKind.BLOCKED -> "$provider: উত্তর ব্লক হয়েছে"
        ProviderErrorKind.EMPTY -> "$provider: খালি উত্তর এসেছে"
        ProviderErrorKind.NO_KEY -> "$provider: API কী দেওয়া হয়নি"
        ProviderErrorKind.CANCELLED -> "বাতিল করা হয়েছে"
        ProviderErrorKind.UNKNOWN -> "$provider: অজানা সমস্যা হয়েছে"
    }

    fun statusLineBn(health: Map<String, ProviderHealth>, hasKey: Map<String, Boolean>, nowMs: Long): String {
        return BASE_ORDER.joinToString(" · ") { p ->
            when {
                hasKey[p] != true -> "$p: কী নেই"
                health[p]?.isCoolingDown(nowMs) == true -> {
                    val remainSec = ((health[p]!!.cooldownUntilMs - nowMs) / 1000).coerceAtLeast(1)
                    if (health[p]!!.lastKind == ProviderErrorKind.AUTH) "$p: কী ঠিক করুন"
                    else "$p: অপেক্ষা ${remainSec}s"
                }
                health[p]?.lastSuccessAtMs?.let { it > 0 } == true -> "$p ✓"
                else -> "$p: প্রস্তুত"
            }
        }
    }
}
