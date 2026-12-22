package com.nayoncodex.ulton

import android.app.Activity
import android.app.AlertDialog
import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import java.util.Calendar

/**
 * Executes a parsed local command on the phone. Sensitive actions
 * (call, SMS, brightness permission) confirm/guide first. The result
 * string is shown in chat and spoken. No covert actions, ever.
 */
object Commands {

    private var torchOn = false

    private val PACKAGES = mapOf(
        "facebook" to listOf("com.facebook.katana", "com.facebook.lite"),
        "messenger" to listOf("com.facebook.orca"),
        "whatsapp" to listOf("com.whatsapp", "com.whatsapp.w4b"),
        "youtube" to listOf("com.google.android.youtube"),
        "instagram" to listOf("com.instagram.android"),
        "tiktok" to listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill"),
        "chrome" to listOf("com.android.chrome"),
        "gmail" to listOf("com.google.android.gm"),
        "maps" to listOf("com.google.android.apps.maps"),
        "playstore" to listOf("com.android.vending")
    )

    /** Returns true if the command was handled locally. Callback gets the result message. */
    fun execute(activity: Activity, cmd: UltonCommand, onDone: (String) -> Unit) {
        val title = Prefs.userTitle(activity)
        when (cmd) {
            is UltonCommand.ScreenshotUnsupported -> onDone(
                "দুঃখিত $title, সাধারণ অ্যাপের পক্ষে অন্য স্ক্রিনের স্ক্রিনশট নেওয়া Android-এ সম্ভব নয়। " +
                    "ফোনের Power + Volume Down চাপলেই স্ক্রিনশট হবে।"
            )
            is UltonCommand.Battery -> {
                val intent = activity.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
                val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
                val pct = if (level >= 0 && scale > 0) level * 100 / scale else -1
                val charging = (intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1) ==
                    BatteryManager.BATTERY_STATUS_CHARGING
                onDone(
                    if (pct >= 0) "ব্যাটারি $pct% আছে, $title${if (charging) " — চার্জ হচ্ছে" else ""}।"
                    else "ব্যাটারির তথ্য পাওয়া যায়নি, $title।"
                )
            }
            is UltonCommand.TimeNow -> {
                val cal = Calendar.getInstance()
                var h = cal.get(Calendar.HOUR); if (h == 0) h = 12
                val ampm = if (cal.get(Calendar.AM_PM) == Calendar.AM) "AM" else "PM"
                onDone("এখন $h:${String.format("%02d", cal.get(Calendar.MINUTE))} $ampm, $title।")
            }
            is UltonCommand.DateToday -> {
                val cal = Calendar.getInstance()
                val days = arrayOf("রবিবার", "সোমবার", "মঙ্গলবার", "বুধবার", "বৃহস্পতিবার", "শুক্রবার", "শনিবার")
                val months = arrayOf(
                    "জানুয়ারি", "ফেব্রুয়ারি", "মার্চ", "এপ্রিল", "মে", "জুন",
                    "জুলাই", "আগস্ট", "সেপ্টেম্বর", "অক্টোবর", "নভেম্বর", "ডিসেম্বর"
                )
                onDone(
                    "আজ ${days[cal.get(Calendar.DAY_OF_WEEK) - 1]}, " +
                        "${cal.get(Calendar.DAY_OF_MONTH)} ${months[cal.get(Calendar.MONTH)]} " +
                        "${cal.get(Calendar.YEAR)}, $title।"
                )
            }
            is UltonCommand.Torch -> onDone(setTorch(activity, cmd.on))
            is UltonCommand.Volume -> onDone(setVolume(activity, cmd.action))
            is UltonCommand.Brightness -> setBrightness(activity, cmd.up, onDone)
            is UltonCommand.WifiSettings -> {
                val ok = tryStart(activity, Intent(Settings.Panel.ACTION_WIFI)) ||
                    tryStart(activity, Intent(Settings.ACTION_WIFI_SETTINGS))
                onDone(
                    if (ok) "WiFi সেটিংস খুললাম, $title। Android-এর নিয়মে চালু/বন্ধটা ওখান থেকেই করতে হবে।"
                    else "WiFi সেটিংস খোলা যায়নি, $title।"
                )
            }
            is UltonCommand.BluetoothSettings -> {
                val ok = tryStart(activity, Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                onDone(
                    if (ok) "Bluetooth সেটিংস খুললাম, $title। চালু/বন্ধটা ওখান থেকেই করতে হবে।"
                    else "Bluetooth সেটিংস খোলা যায়নি, $title।"
                )
            }
            is UltonCommand.Alarm -> {
                val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                    putExtra(AlarmClock.EXTRA_HOUR, cmd.hour)
                    putExtra(AlarmClock.EXTRA_MINUTES, cmd.minute)
                    putExtra(AlarmClock.EXTRA_MESSAGE, cmd.label)
                    putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                }
                val ok = tryStart(activity, intent)
                val h12 = if (cmd.hour % 12 == 0) 12 else cmd.hour % 12
                val ampm = if (cmd.hour < 12) "AM" else "PM"
                onDone(
                    if (ok) "অ্যালার্ম বসালাম $h12:${String.format("%02d", cmd.minute)} $ampm, $title — ঘড়ি অ্যাপে দেখে নিন।"
                    else "অ্যালার্ম বসানো যায়নি, $title — ঘড়ি অ্যাপ পাওয়া যায়নি।"
                )
            }
            is UltonCommand.Timer -> {
                val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                    putExtra(AlarmClock.EXTRA_LENGTH, cmd.seconds)
                    putExtra(AlarmClock.EXTRA_MESSAGE, cmd.label)
                    putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                }
                val ok = tryStart(activity, intent)
                val mins = cmd.seconds / 60
                onDone(
                    if (ok) "টাইমার চালু করলাম (${if (mins > 0) "$mins মিনিট" else "${cmd.seconds} সেকেন্ড"}), $title।"
                    else "টাইমার চালু করা যায়নি, $title।"
                )
            }
            is UltonCommand.Call -> confirmCall(activity, cmd.target, onDone)
            is UltonCommand.Sms -> confirmSms(activity, cmd.number, cmd.body, onDone)
            is UltonCommand.WebSearch -> {
                val intent = Intent(Intent.ACTION_WEB_SEARCH).apply {
                    putExtra(SearchManager.QUERY, cmd.query)
                }
                val ok = tryStart(activity, intent) || tryStart(
                    activity,
                    Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse("https://www.google.com/search?q=" + Uri.encode(cmd.query))
                    )
                )
                onDone(if (ok) "\"${cmd.query}\" খুঁজছি, $title।" else "সার্চ খোলা যায়নি, $title।")
            }
            is UltonCommand.OpenUrl -> {
                val ok = cmd.url.startsWith("https://") &&
                    tryStart(activity, Intent(Intent.ACTION_VIEW, Uri.parse(cmd.url)))
                onDone(if (ok) "লিংক খুললাম, $title।" else "লিংক খোলা যায়নি, $title।")
            }
            is UltonCommand.OpenApp -> onDone(openKnownApp(activity, cmd.appKey, cmd.display))
            is UltonCommand.OpenAppByName -> onDone(openAppByName(activity, cmd.name))
            is UltonCommand.DesignCycle -> {
                val next = (Prefs.designIndex(activity) + 1) % Designs.all.size
                Prefs.setDesignIndex(activity, next)
                onDone("ডিজাইন বদলে দিলাম, $title — এখন ${Designs.all[next].name} লুক।")
            }
            is UltonCommand.DesignPreset -> {
                Prefs.setDesignIndex(activity, cmd.index)
                onDone("${Designs.all[cmd.index].name} লুক চালু করলাম, $title।")
            }
            is UltonCommand.AccentColor -> {
                Prefs.setThemeIndex(activity, cmd.themeIndex)
                onDone("রঙ ${cmd.colorName} করে দিলাম, $title।")
            }
        }
    }

    private fun tryStart(activity: Activity, intent: Intent): Boolean = try {
        activity.startActivity(intent); true
    } catch (e: Exception) { false }

    private fun setTorch(activity: Activity, on: Boolean): String {
        val title = Prefs.userTitle(activity)
        return try {
            val cm = activity.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val id = cm.cameraIdList.firstOrNull { camId ->
                cm.getCameraCharacteristics(camId)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return "এই ফোনে টর্চ (ফ্ল্যাশ) পাওয়া যায়নি, $title।"
            cm.setTorchMode(id, on)
            torchOn = on
            if (on) "টর্চ জ্বালালাম, $title।" else "টর্চ নিভালাম, $title।"
        } catch (e: Exception) {
            "টর্চ ${if (on) "জ্বালানো" else "নিভানো"} যায়নি, $title।"
        }
    }

    private fun setVolume(activity: Activity, action: String): String {
        val title = Prefs.userTitle(activity)
        return try {
            val am = activity.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            when (action) {
                "up" -> am.adjustStreamVolume(
                    AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE,
                    AudioManager.FLAG_SHOW_UI
                )
                "down" -> am.adjustStreamVolume(
                    AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER,
                    AudioManager.FLAG_SHOW_UI
                )
                "mute" -> am.adjustStreamVolume(
                    AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE,
                    AudioManager.FLAG_SHOW_UI
                )
                else -> am.adjustStreamVolume(
                    AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE,
                    AudioManager.FLAG_SHOW_UI
                )
            }
            val pct = am.getStreamVolume(AudioManager.STREAM_MUSIC) * 100 /
                maxOf(1, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC))
            when (action) {
                "up" -> "ভলিউম বাড়ালাম, $title — এখন $pct%।"
                "down" -> "ভলিউম কমালাম, $title — এখন $pct%।"
                "mute" -> "মিউট করলাম, $title।"
                else -> "মিউট খুললাম, $title — ভলিউম $pct%।"
            }
        } catch (e: Exception) {
            "ভলিউম বদলানো যায়নি, $title।"
        }
    }

    private fun setBrightness(activity: Activity, up: Boolean, onDone: (String) -> Unit) {
        val title = Prefs.userTitle(activity)
        if (!Settings.System.canWrite(activity)) {
            AlertDialog.Builder(activity)
                .setTitle("ব্রাইটনেস বদলাতে অনুমতি লাগবে")
                .setMessage(
                    "$title, স্ক্রিনের আলো বদলাতে Android-এ আলাদা অনুমতি লাগে। " +
                        "\"অনুমতি দিন\" চাপলে সেটিংস খুলবে — Ulton-কে অনুমতি দিয়ে ফিরে এসে আবার বলুন।"
                )
                .setPositiveButton("অনুমতি দিন") { _, _ ->
                    tryStart(
                        activity,
                        Intent(
                            Settings.ACTION_MANAGE_WRITE_SETTINGS,
                            Uri.parse("package:" + activity.packageName)
                        )
                    )
                    onDone("অনুমতির সেটিংস খুললাম, $title। অনুমতি দিয়ে আবার বলুন।")
                }
                .setNegativeButton("বাতিল") { _, _ -> onDone("ঠিক আছে, $title — ব্রাইটনেস বদলাইনি।") }
                .show()
            return
        }
        try {
            val current = Settings.System.getInt(
                activity.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128
            )
            val next = (current + if (up) 51 else -51).coerceIn(10, 255)
            Settings.System.putInt(
                activity.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
            )
            Settings.System.putInt(
                activity.contentResolver, Settings.System.SCREEN_BRIGHTNESS, next
            )
            onDone("ব্রাইটনেস ${if (up) "বাড়ালাম" else "কমালাম"}, $title — এখন ${next * 100 / 255}%।")
        } catch (e: Exception) {
            onDone("ব্রাইটনেস বদলানো যায়নি, $title।")
        }
    }

    private fun confirmCall(activity: Activity, target: String, onDone: (String) -> Unit) {
        val title = Prefs.userTitle(activity)
        val isNumber = target.all { it.isDigit() || it == '+' } && target.count { it.isDigit() } >= 5
        AlertDialog.Builder(activity)
            .setTitle("কল করবেন?")
            .setMessage(
                if (isNumber) "$title, $target নম্বরে ডায়ালার খুলবো? শেষ কল বাটনটা আপনাকেই চাপতে হবে।"
                else "$title, \"$target\"-এর নম্বর আমি কন্টাক্ট থেকে পড়তে পারি না (অনুমতি নেই)। ডায়ালার খুলে দিচ্ছি — নাম লিখে কল করুন।"
            )
            .setPositiveButton("ডায়ালার খুলুন") { _, _ ->
                val intent = if (isNumber) {
                    Intent(Intent.ACTION_DIAL, Uri.parse("tel:$target"))
                } else {
                    Intent(Intent.ACTION_DIAL)
                }
                val ok = tryStart(activity, intent)
                onDone(if (ok) "ডায়ালার খুললাম, $title।" else "ডায়ালার খোলা যায়নি, $title।")
            }
            .setNegativeButton("বাতিল") { _, _ -> onDone("ঠিক আছে, $title — কল করিনি।") }
            .show()
    }

    private fun confirmSms(activity: Activity, number: String, body: String, onDone: (String) -> Unit) {
        val title = Prefs.userTitle(activity)
        AlertDialog.Builder(activity)
            .setTitle("SMS পাঠাবেন?")
            .setMessage(
                "$title, $number নম্বরে মেসেজ অ্যাপ খুলবো" +
                    (if (body.isNotEmpty()) " এই লেখাসহ: \"$body\"" else "") +
                    "। পাঠানোর বাটনটা আপনাকেই চাপতে হবে।"
            )
            .setPositiveButton("মেসেজ অ্যাপ খুলুন") { _, _ ->
                val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$number")).apply {
                    if (body.isNotEmpty()) putExtra("sms_body", body)
                }
                val ok = tryStart(activity, intent)
                onDone(if (ok) "মেসেজ অ্যাপ খুললাম, $title।" else "মেসেজ অ্যাপ খোলা যায়নি, $title।")
            }
            .setNegativeButton("বাতিল") { _, _ -> onDone("ঠিক আছে, $title — SMS পাঠাইনি।") }
            .show()
    }

    private fun openKnownApp(activity: Activity, key: String, display: String): String {
        val title = Prefs.userTitle(activity)
        when (key) {
            "camera" -> {
                val ok = tryStart(activity, Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
                return if (ok) "ক্যামেরা খুললাম, $title।" else "ক্যামেরা খোলা যায়নি, $title।"
            }
            "gallery" -> {
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "image/*")
                }
                val ok = tryStart(activity, intent)
                return if (ok) "গ্যালারি খুললাম, $title।" else "গ্যালারি খোলা যায়নি, $title।"
            }
            "settings" -> {
                val ok = tryStart(activity, Intent(Settings.ACTION_SETTINGS))
                return if (ok) "সেটিংস খুললাম, $title।" else "সেটিংস খোলা যায়নি, $title।"
            }
            "calculator" -> {
                val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALCULATOR)
                val ok = tryStart(activity, intent) ||
                    openAppByName(activity, "calculator").startsWith("খুললাম")
                return if (ok) "ক্যালকুলেটর খুললাম, $title।" else "ক্যালকুলেটর খোলা যায়নি, $title।"
            }
            "clock" -> {
                val ok = tryStart(activity, Intent(AlarmClock.ACTION_SHOW_ALARMS))
                return if (ok) "ঘড়ি খুললাম, $title।" else "ঘড়ি খোলা যায়নি, $title।"
            }
        }
        val packages = PACKAGES[key].orEmpty()
        for (pkg in packages) {
            val launch = activity.packageManager.getLaunchIntentForPackage(pkg)
            if (launch != null && tryStart(activity, launch)) {
                return "${display.replaceFirstChar { it.uppercase() }} খুললাম, $title।"
            }
        }
        return "$display অ্যাপটা এই ফোনে পাওয়া যায়নি, $title — ইনস্টল আছে কিনা দেখুন।"
    }

    /**
     * Generic installed-app lookup by label. Uses a MAIN/LAUNCHER <queries>
     * declaration (no QUERY_ALL_PACKAGES), so only launcher apps are visible.
     */
    private fun openAppByName(activity: Activity, name: String): String {
        val title = Prefs.userTitle(activity)
        val pm = activity.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = try {
            pm.queryIntentActivities(intent, 0)
        } catch (e: Exception) {
            emptyList()
        }
        val wanted = name.trim().lowercase()
        val match = apps.firstOrNull {
            it.loadLabel(pm).toString().lowercase() == wanted
        } ?: apps.firstOrNull {
            it.loadLabel(pm).toString().lowercase().contains(wanted)
        }
        if (match != null) {
            val launch = pm.getLaunchIntentForPackage(match.activityInfo.packageName)
            if (launch != null && tryStart(activity, launch)) {
                return "খুললাম ${match.loadLabel(pm)}, $title।"
            }
        }
        return "\"$name\" নামে কোনো অ্যাপ খুঁজে পেলাম না, $title। " +
            "নামটা ঠিকমতো বলুন, অথবা Facebook/YouTube/WhatsApp-এর মতো পরিচিত নাম বলুন।"
    }
}
