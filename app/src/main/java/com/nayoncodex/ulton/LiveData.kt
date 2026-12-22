package com.nayoncodex.ulton

import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.roundToInt

data class WeatherInfo(val tempC: Int, val feelsC: Int, val humidity: Int, val windKmh: Int, val code: Int) {
    fun describeBn(): String = when (code) {
        0 -> "পরিষ্কার আকাশ"
        1 -> "প্রায় পরিষ্কার"
        2 -> "আংশিক মেঘলা"
        3 -> "মেঘলা"
        45, 48 -> "কুয়াশা"
        51, 53, 55 -> "গুঁড়ি গুঁড়ি বৃষ্টি"
        56, 57 -> "বরফ-বৃষ্টি"
        61 -> "হালকা বৃষ্টি"
        63 -> "বৃষ্টি"
        65 -> "ভারী বৃষ্টি"
        66, 67 -> "বরফ-বৃষ্টি"
        71, 73, 75, 77 -> "তুষার"
        80, 81, 82 -> "বৃষ্টির ঝাপটা"
        85, 86 -> "তুষার ঝাপটা"
        95 -> "বজ্রঝড়"
        96, 99 -> "শিলাবৃষ্টিসহ বজ্রঝড়"
        else -> "আবহাওয়া"
    }
}

data class Headline(val title: String, val link: String, val source: String)

object LiveData {
    private fun post(block: () -> Unit) = Handler(Looper.getMainLooper()).post(block)

    private fun httpGet(url: String): JSONObject {
        require(url.startsWith("https://")) { "শুধু HTTPS" }
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = "GET"
        conn.connectTimeout = ProviderLogic.CONNECT_TIMEOUT_MS
        conn.readTimeout = 20000
        try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.let {
                BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r ->
                    val buf = CharArray(8192); val sb = StringBuilder()
                    while (true) {
                        val n = r.read(buf); if (n < 0) break
                        sb.append(buf, 0, n)
                        if (sb.length > 1_000_000) throw Exception("তথ্য অতিরিক্ত বড়")
                    }
                    sb.toString()
                }
            } ?: ""
            val json = try { JSONObject(text) } catch (e: Exception) { JSONObject() }
            if (code !in 200..299) {
                val msg = (json.optJSONObject("results")?.optString("message")
                    ?: json.optString("message").takeIf { it.isNotEmpty() }
                    ?: "HTTP $code").take(200)
                throw Exception(ProviderLogic.userMessageBn("সার্ভিস", ProviderLogic.classifyHttp(code)))
            }
            return json
        } finally {
            conn.disconnect()
        }
    }

    /** Open-Meteo, no API key needed. Callback on main thread. */
    fun fetchWeather(latIn: Double, lonIn: Double, callback: (WeatherInfo?, String?) -> Unit) {
        val lat = latIn.coerceIn(-90.0, 90.0)
        val lon = lonIn.coerceIn(-180.0, 180.0)
        Thread {
            try {
                val url = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                    "&current=temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,wind_speed_10m" +
                    "&timezone=auto"
                val current = httpGet(url).optJSONObject("current")
                    ?: throw Exception("আবহাওয়ার তথ্য পাওয়া যায়নি")
                val info = WeatherInfo(
                    tempC = current.optDouble("temperature_2m").roundToInt(),
                    feelsC = current.optDouble("apparent_temperature").roundToInt(),
                    humidity = current.optInt("relative_humidity_2m"),
                    windKmh = current.optDouble("wind_speed_10m").roundToInt(),
                    code = current.optInt("weather_code")
                )
                post { callback(info, null) }
            } catch (e: Exception) {
                post { callback(null, e.message ?: "অজানা সমস্যা") }
            }
        }.start()
    }

    /** NewsData.io latest Bangladesh headlines. Free tier may be delayed. */
    fun fetchHeadlines(apiKey: String, callback: (List<Headline>?, String?) -> Unit) {
        Thread {
            try {
                val key = URLEncoder.encode(apiKey, "UTF-8")
                val url = "https://newsdata.io/api/1/latest?apikey=$key&country=bd&language=bn,en"
                val json = httpGet(url)
                if (json.optString("status") != "success") {
                    throw Exception(json.optJSONObject("results")?.optString("message") ?: "খবর পাওয়া যায়নি")
                }
                val results = json.optJSONArray("results") ?: throw Exception("খবর পাওয়া যায়নি")
                val out = mutableListOf<Headline>()
                for (i in 0 until results.length()) {
                    val item = results.optJSONObject(i) ?: continue
                    val title = item.optString("title").trim()
                    val link = item.optString("link").trim()
                    if (title.isNotEmpty() && (link.isEmpty() || link.startsWith("https://"))) {
                        out.add(Headline(title, link, item.optString("source_id")))
                    }
                    if (out.size >= 10) break
                }
                if (out.isEmpty()) throw Exception("এখন কোনো শিরোনাম পাওয়া যায়নি")
                post { callback(out, null) }
            } catch (e: Exception) {
                post { callback(null, e.message ?: "অজানা সমস্যা") }
            }
        }.start()
    }
}
