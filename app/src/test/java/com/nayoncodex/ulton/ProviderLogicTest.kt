package com.nayoncodex.ulton

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderLogicTest {

    @Test fun classifyHttp() {
        assertEquals(ProviderErrorKind.AUTH, ProviderLogic.classifyHttp(401))
        assertEquals(ProviderErrorKind.AUTH, ProviderLogic.classifyHttp(403))
        assertEquals(ProviderErrorKind.RATE_LIMIT, ProviderLogic.classifyHttp(429))
        assertEquals(ProviderErrorKind.SERVER, ProviderLogic.classifyHttp(500))
        assertEquals(ProviderErrorKind.SERVER, ProviderLogic.classifyHttp(503))
        assertEquals(ProviderErrorKind.TIMEOUT, ProviderLogic.classifyHttp(408))
        assertEquals(ProviderErrorKind.UNKNOWN, ProviderLogic.classifyHttp(400))
    }

    @Test fun classifyException() {
        assertEquals(
            ProviderErrorKind.TIMEOUT,
            ProviderLogic.classifyException("java.net.SocketTimeoutException", "Read timed out")
        )
        assertEquals(
            ProviderErrorKind.NETWORK,
            ProviderLogic.classifyException("java.net.UnknownHostException", "Unable to resolve host")
        )
        assertEquals(
            ProviderErrorKind.BLOCKED,
            ProviderLogic.classifyException("java.lang.Exception", "উত্তর ব্লক হয়েছে")
        )
        assertEquals(
            ProviderErrorKind.EMPTY,
            ProviderLogic.classifyException("java.lang.Exception", "খালি উত্তর")
        )
        assertEquals(
            ProviderErrorKind.UNKNOWN,
            ProviderLogic.classifyException("java.lang.Exception", "weird")
        )
    }

    @Test fun cooldowns() {
        assertEquals(60_000L, ProviderLogic.cooldownMs(ProviderErrorKind.RATE_LIMIT))
        assertEquals(120_000L, ProviderLogic.cooldownMs(ProviderErrorKind.RATE_LIMIT, 120))
        assertEquals(600_000L, ProviderLogic.cooldownMs(ProviderErrorKind.RATE_LIMIT, 99999))
        assertEquals(20_000L, ProviderLogic.cooldownMs(ProviderErrorKind.SERVER))
        assertEquals(0L, ProviderLogic.cooldownMs(ProviderErrorKind.EMPTY))
        assertTrue(ProviderLogic.cooldownMs(ProviderErrorKind.AUTH) > 86_400_000L)
    }

    @Test fun fallbackOrderSkipsCooling() {
        val now = 1_000_000L
        val health = mapOf(
            "Gemini" to ProviderHealth("Gemini", ProviderErrorKind.RATE_LIMIT, now, now + 60_000),
            "Groq" to ProviderHealth("Groq", null, 0, 0, now)
        )
        val order = ProviderLogic.orderProviders(listOf("Gemini", "Groq", "Z.AI"), health, now)
        assertEquals(listOf("Groq", "Z.AI", "Gemini"), order)
    }

    @Test fun fallbackOrderAllCoolingStillTries() {
        val now = 1_000_000L
        val health = ProviderLogic.BASE_ORDER.associateWith {
            ProviderHealth(it, ProviderErrorKind.SERVER, now, now + 20_000)
        }
        val order = ProviderLogic.orderProviders(ProviderLogic.BASE_ORDER, health, now)
        assertEquals(ProviderLogic.BASE_ORDER, order)
    }

    @Test fun budget() {
        assertEquals(75_000L, ProviderLogic.budgetLeftMs(0, 0))
        assertEquals(0L, ProviderLogic.budgetLeftMs(0, 75_000))
        assertTrue(ProviderLogic.budgetLeftMs(0, 90_000) < 0)
    }

    @Test fun retryableOnlyTransient() {
        assertTrue(ProviderLogic.isRetryable(ProviderErrorKind.NETWORK))
        assertTrue(ProviderLogic.isRetryable(ProviderErrorKind.SERVER))
        assertEquals(false, ProviderLogic.isRetryable(ProviderErrorKind.AUTH))
        assertEquals(false, ProviderLogic.isRetryable(ProviderErrorKind.RATE_LIMIT))
    }

    @Test fun tenBrainsOrder() {
        assertEquals(10, ProviderLogic.BASE_ORDER.size)
        assertEquals(
            listOf("Gemini", "Groq", "Z.AI", "OpenRouter", "SambaNova", "Cloudflare", "Cohere", "NVIDIA", "Kilo", "OVHcloud"),
            ProviderLogic.BASE_ORDER
        )
        assertTrue(ProviderLogic.KEYLESS.containsAll(listOf("Kilo", "OVHcloud")))
        val now = 1_000_000L
        val health = mapOf(
            "Kilo" to ProviderHealth("Kilo", ProviderErrorKind.RATE_LIMIT, now, now + 60_000)
        )
        val order = ProviderLogic.orderProviders(listOf("Kilo", "OVHcloud", "NVIDIA"), health, now)
        assertEquals(listOf("NVIDIA", "OVHcloud", "Kilo"), order)
    }

    @Test fun statusLine() {
        val now = 1_000_000L
        val line = ProviderLogic.statusLineBn(
            health = mapOf("Gemini" to ProviderHealth("Gemini", null, 0, 0, now)),
            hasKey = mapOf("Gemini" to true, "Groq" to false, "Z.AI" to true),
            nowMs = now
        )
        assertTrue(line.contains("Gemini ✓"))
        assertTrue(line.contains("Groq: কী নেই"))
        assertTrue(line.contains("Z.AI: প্রস্তুত"))
        assertTrue(line.contains("OpenRouter: কী নেই"))
        assertTrue(line.contains("Kilo: কী নেই"))
    }
}
