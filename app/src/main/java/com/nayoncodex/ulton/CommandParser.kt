package com.nayoncodex.ulton

/**
 * Local voice/text command parser (Bangla + English). Pure logic, unit-tested.
 * Runs BEFORE any AI call: a matched command is executed on the phone,
 * anything else returns null and falls through to the AI chat.
 */
sealed class UltonCommand {
    data class OpenApp(val appKey: String, val display: String) : UltonCommand()
    data class OpenAppByName(val name: String) : UltonCommand()
    data class Torch(val on: Boolean) : UltonCommand()
    data class Volume(val action: String) : UltonCommand() // up | down | mute | unmute
    data class Brightness(val up: Boolean) : UltonCommand()
    object WifiSettings : UltonCommand()
    object BluetoothSettings : UltonCommand()
    data class Alarm(val hour: Int, val minute: Int, val label: String) : UltonCommand()
    data class Timer(val seconds: Int, val label: String) : UltonCommand()
    data class Call(val target: String) : UltonCommand()
    data class Sms(val number: String, val body: String) : UltonCommand()
    data class WebSearch(val query: String) : UltonCommand()
    data class OpenUrl(val url: String) : UltonCommand()
    object Battery : UltonCommand()
    object TimeNow : UltonCommand()
    object DateToday : UltonCommand()
    object ScreenshotUnsupported : UltonCommand()
    object DesignCycle : UltonCommand()
    data class DesignPreset(val index: Int) : UltonCommand()
    data class AccentColor(val themeIndex: Int, val colorName: String) : UltonCommand()
}

object CommandParser {

    /** Known apps: key -> aliases (English + Bangla spellings). */
    val KNOWN_APPS: Map<String, List<String>> = linkedMapOf(
        "facebook" to listOf("facebook", "ফেসবুক", "fb"),
        "messenger" to listOf("messenger", "মেসেঞ্জার"),
        "whatsapp" to listOf("whatsapp", "হোয়াটসঅ্যাপ", "ওয়াটসঅ্যাপ", "হোয়াটস অ্যাপ"),
        "youtube" to listOf("youtube", "ইউটিউব", "ইউ টিউব"),
        "instagram" to listOf("instagram", "ইনস্টাগ্রাম", "insta"),
        "tiktok" to listOf("tiktok", "টিকটক", "টিক টক"),
        "chrome" to listOf("chrome", "ক্রোম", "browser", "ব্রাউজার"),
        "camera" to listOf("camera", "ক্যামেরা"),
        "gallery" to listOf("gallery", "গ্যালারি", "photos", "ছবি"),
        "settings" to listOf("settings", "সেটিংস", "সেটিং"),
        "playstore" to listOf("play store", "playstore", "প্লে স্টোর", "প্লে ষ্টোর"),
        "gmail" to listOf("gmail", "জিমেইল", "জিমেল", "email", "ইমেইল"),
        "maps" to listOf("maps", "map", "ম্যাপস", "ম্যাপ", "মানচিত্র"),
        "calculator" to listOf("calculator", "ক্যালকুলেটর"),
        "clock" to listOf("clock", "ঘড়ি")
    )

    private val OPEN_VERBS = listOf(
        "খোলো", "খুলো", "খোল", "খুলুন", "চালু করো", "চালু করুন", "ওপেন করো",
        "open", "launch", "start", "খুলে দাও", "খুলে দে"
    )

    private fun normalize(raw: String): String {
        var s = raw.trim().lowercase()
        // Bengali digits -> ASCII
        val bn = "০১২৩৪৫৬৭৮৯"
        s = s.map { c -> val i = bn.indexOf(c); if (i >= 0) ('0' + i) else c }.joinToString("")
        s = s.replace(Regex("[।.!?]+$"), "").trim()
        return s
    }

    fun parse(rawInput: String): UltonCommand? {
        val s = normalize(rawInput)
        if (s.isEmpty()) return null

        // Screenshot — honestly unsupported for a normal app.
        if (s.contains("screenshot") || s.contains("স্ক্রিনশট")) {
            return UltonCommand.ScreenshotUnsupported
        }

        // Battery / time / date (local answers, no AI, no key needed)
        if ((s.contains("battery") || s.contains("ব্যাটারি") || s.contains("চার্জ")) &&
            (s.contains("কত") || s.contains("level") || s.contains("percent") || s.contains("%") ||
                s.contains("how") || s.length < 20)
        ) return UltonCommand.Battery
        if (s in listOf("time", "সময়", "কয়টা বাজে", "কটা বাজে", "এখন কয়টা বাজে", "what time is it") ||
            s.contains("কয়টা বাজে") || s.contains("কটা বাজে")
        ) return UltonCommand.TimeNow
        if (s in listOf("date", "তারিখ", "আজ কত তারিখ", "আজকে কত তারিখ") ||
            s.contains("কত তারিখ") || s.contains("আজ কি বার") || s.contains("আজ কী বার")
        ) return UltonCommand.DateToday

        // Design presets: cycle / named look / accent colour
        if (s.contains("ডিজাইন বদল") || s.contains("লুক বদল") || s.contains("change design") ||
            s.contains("next design") || s.contains("design বদল") || s == "ডিজাইন"
        ) return UltonCommand.DesignCycle
        val designWords = listOf(
            0 to listOf("classic", "ক্লাসিক"),
            1 to listOf("neon", "নিয়ন", "নিওন"),
            2 to listOf("minimal", "মিনিমাল", "সিম্পল লুক"),
            3 to listOf("cyber", "matrix", "সাইবার", "ম্যাট্রিক্স"),
            4 to listOf("sunset", "golden look", "সানসেট", "সূর্যাস্ত")
        )
        if (s.contains("লুক") || s.contains("look") || s.contains("ডিজাইন") || s.contains("design") ||
            s.contains("মোড") || s.contains("mode") || s.contains("করো") || s.contains("কর")
        ) {
            for ((idx, words) in designWords) {
                if (words.any { s.contains(it) }) return UltonCommand.DesignPreset(idx)
            }
        }
        if (s.contains("রঙ") || s.contains("রং") || s.contains("colour") || s.contains("color") ||
            s.contains("থিম")
        ) {
            val colors = listOf(
                0 to listOf("সায়ান", "cyan"),
                1 to listOf("বেগুনি", "purple"),
                2 to listOf("সবুজ", "green"),
                3 to listOf("লাল", "red"),
                4 to listOf("সোনালি", "gold", "golden"),
                5 to listOf("গোলাপি", "pink"),
                6 to listOf("কমলা", "orange"),
                7 to listOf("নীল", "blue")
            )
            for ((idx, words) in colors) {
                if (words.any { s.contains(it) }) {
                    return UltonCommand.AccentColor(idx, words.first())
                }
            }
        }

        // Torch / flashlight
        if (s.contains("torch") || s.contains("flashlight") || s.contains("টর্চ") || s.contains("ফ্ল্যাশলাইট")) {
            val off = s.contains("বন্ধ") || s.contains("off") || s.contains("নিভা")
            return UltonCommand.Torch(on = !off)
        }

        // Volume
        if (s.contains("volume") || s.contains("ভলিউম") || s.contains("শব্দ") || s.contains("sound")) {
            return when {
                s.contains("mute") || s.contains("বন্ধ") || s.contains("চুপ") -> UltonCommand.Volume("mute")
                s.contains("unmute") || s.contains("চালু") -> UltonCommand.Volume("unmute")
                s.contains("down") || s.contains("কমা") || s.contains("কম") || s.contains("low") ->
                    UltonCommand.Volume("down")
                else -> UltonCommand.Volume("up")
            }
        }
        if (s == "mute" || s == "মিউট") return UltonCommand.Volume("mute")

        // Brightness ("আলো" alone is too common in questions — needs a direction word)
        if (s.contains("brightness") || s.contains("ব্রাইটনেস") ||
            (s.contains("আলো") && (s.contains("বাড়া") || s.contains("কমা") || s.contains("বেশি")))
        ) {
            val down = s.contains("down") || s.contains("কমা") || s.contains("কম") || s.contains("low")
            return UltonCommand.Brightness(up = !down)
        }

        // WiFi / Bluetooth settings panels
        if (s.contains("wifi") || s.contains("wi-fi") || s.contains("ওয়াইফাই") || s.contains("ওয়াই-ফাই")) {
            if (s.contains("settings") || s.contains("সেটিং") || s.contains("খোল") || s.contains("open") ||
                s.contains("চালু") || s.contains("বন্ধ") || s.contains("on") || s.contains("off")
            ) return UltonCommand.WifiSettings
        }
        if (s.contains("bluetooth") || s.contains("ব্লুটুথ")) {
            if (s.contains("settings") || s.contains("সেটিং") || s.contains("খোল") || s.contains("open") ||
                s.contains("চালু") || s.contains("বন্ধ") || s.contains("on") || s.contains("off")
            ) return UltonCommand.BluetoothSettings
        }

        // Timer before alarm ("৫ মিনিটের টাইমার")
        if (s.contains("timer") || s.contains("টাইমার")) {
            val num = Regex("(\\d+)").find(s)?.groupValues?.get(1)?.toIntOrNull()
            if (num != null && num > 0) {
                val seconds = when {
                    s.contains("second") || s.contains("সেকেন্ড") -> num
                    s.contains("hour") || s.contains("ঘণ্টা") || s.contains("ঘন্টা") -> num * 3600
                    else -> num * 60 // minutes default
                }
                return UltonCommand.Timer(seconds, "Ulton টাইমার")
            }
        }

        // Alarm: "alarm 7:30", "সকাল 7টায় অ্যালার্ম দাও", "7:30 alarm"
        if (s.contains("alarm") || s.contains("অ্যালার্ম") || s.contains("এলার্ম")) {
            val hm = Regex("(\\d{1,2})[:.](\\d{2})").find(s)
            val hOnly = Regex("(\\d{1,2})\\s*(টা|টায়|টার|am|pm)?").find(
                s.replace(Regex("alarm|অ্যালার্ম|এলার্ম|দাও|দিন|set|করো|করুন"), " ")
            )
            var hour = hm?.groupValues?.get(1)?.toIntOrNull()
                ?: hOnly?.groupValues?.get(1)?.toIntOrNull()
            val minute = hm?.groupValues?.get(2)?.toIntOrNull() ?: 0
            if (hour != null) {
                val pm = s.contains("pm") || s.contains("বিকাল") || s.contains("বিকেল") ||
                    s.contains("সন্ধ্যা") || s.contains("দুপুর") || s.contains("রাত")
                if (pm && hour in 1..11) hour += 12
                if (s.contains("am") && hour == 12) hour = 0
                if (hour in 0..23 && minute in 0..59) {
                    return UltonCommand.Alarm(hour, minute, "Ulton অ্যালার্ম")
                }
            }
        }

        // SMS: number + body, e.g. "sms 01712345678 hello", "01712345678 নম্বরে মেসেজ পাঠাও আসছি"
        if (s.contains("sms") || s.contains("মেসেজ পাঠাও") || s.contains("মেসেজ পাঠা") ||
            s.contains("message পাঠাও") || s.contains("send message")
        ) {
            val numMatch = Regex("(\\+?\\d[\\d\\s-]{5,}\\d)").find(s)
            if (numMatch != null) {
                val number = numMatch.value.replace(Regex("[\\s-]"), "")
                var body = s.removeRange(numMatch.range)
                body = body.replace(
                    Regex("sms|মেসেজ পাঠাও|মেসেজ পাঠা|message পাঠাও|send message|নম্বরে|নাম্বারে|to|লিখো|লেখো"),
                    " "
                ).replace(Regex("\\s+"), " ").trim()
                return UltonCommand.Sms(number, body)
            }
        }

        // Call: "call 017...", "017... কল করো", "call mom" / "মাকে কল করো"
        val callVerbs = listOf("call", "কল করো", "কল কর", "কল দাও", "ফোন করো", "ফোন দাও", "dial")
        if (callVerbs.any { s.contains(it) }) {
            val numMatch = Regex("(\\+?\\d[\\d\\s-]{5,}\\d)").find(s)
            if (numMatch != null) {
                return UltonCommand.Call(numMatch.value.replace(Regex("[\\s-]"), ""))
            }
            var target = s
            callVerbs.forEach { target = target.replace(it, " ") }
            target = target.replace(Regex("কে|এর কাছে|please|প্লিজ"), " ")
                .replace(Regex("\\s+"), " ").trim()
            if (target.isNotEmpty() && target.length <= 40) return UltonCommand.Call(target)
        }

        // Explicit URL
        val urlMatch = Regex("(https?://\\S+|www\\.\\S+)").find(s)
        if (urlMatch != null) {
            var url = urlMatch.value.trimEnd('.', ',', ')')
            if (url.startsWith("www.")) url = "https://" + url.removePrefix("www.")
            return UltonCommand.OpenUrl(url)
        }

        // Web search: "search X", "google X", "X খুঁজো", "X সার্চ করো"
        val searchPrefixes = listOf("search ", "google ", "সার্চ করো ", "খুঁজো ")
        for (p in searchPrefixes) {
            if (s.startsWith(p)) {
                val q = s.removePrefix(p).trim()
                if (q.isNotEmpty()) return UltonCommand.WebSearch(q)
            }
        }
        for (suffix in listOf(" খুঁজো", " খুজো", " সার্চ করো", " সার্চ কর", " search করো")) {
            if (s.endsWith(suffix)) {
                val q = s.removeSuffix(suffix).trim()
                if (q.isNotEmpty()) return UltonCommand.WebSearch(q)
            }
        }

        // Open known app: bare name, or name + open verb, or open verb + name
        for ((key, aliases) in KNOWN_APPS) {
            for (alias in aliases) {
                if (s == alias) return UltonCommand.OpenApp(key, alias)
                for (verb in OPEN_VERBS) {
                    if (s == "$alias $verb" || s == "$verb $alias" ||
                        s == "$alias $verb please" || s == "please $verb $alias"
                    ) return UltonCommand.OpenApp(key, alias)
                }
            }
        }
        // Generic: "<name> খোলো" / "open <name>" -> installed-app lookup by label
        for (verb in OPEN_VERBS) {
            if (s.endsWith(" $verb")) {
                val name = s.removeSuffix(" $verb").trim()
                if (name.isNotEmpty() && name.length <= 40 && !name.contains(" ")) {
                    return UltonCommand.OpenAppByName(name)
                }
                if (name.isNotEmpty() && name.length <= 40) {
                    return UltonCommand.OpenAppByName(name)
                }
            }
            if (s.startsWith("$verb ")) {
                val name = s.removePrefix("$verb ").trim()
                if (name.isNotEmpty() && name.length <= 40) {
                    return UltonCommand.OpenAppByName(name)
                }
            }
        }

        return null
    }
}
