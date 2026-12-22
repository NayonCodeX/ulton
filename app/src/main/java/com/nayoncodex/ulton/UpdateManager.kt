package com.nayoncodex.ulton

import android.app.Activity
import android.app.AlertDialog
import android.app.ProgressDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Auto-update: checks version.json on GitHub, downloads the new APK with
 * progress, then opens the Android install prompt. Android's rule: the
 * final "Install" tap is always the user's — no silent install.
 */
object UpdateManager {

    private const val PREFS = "ulton_update"
    private const val MAX_APK_BYTES = 100L * 1024 * 1024

    fun currentVersionCode(ctx: Context): Int = try {
        val info = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        if (Build.VERSION.SDK_INT >= 28) info.longVersionCode.toInt()
        else @Suppress("DEPRECATION") info.versionCode
    } catch (e: Exception) {
        0
    }

    fun currentVersionName(ctx: Context): String = try {
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "?"
    } catch (e: Exception) {
        "?"
    }

    /**
     * manual=true (Settings button): always reports the result honestly.
     * manual=false (app launch): silent unless a newer version exists,
     * and at most once every 6 hours.
     */
    fun check(activity: Activity, manual: Boolean) {
        val prefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (!manual && now - prefs.getLong("last_check", 0L) < 6 * 60 * 60 * 1000L) return
        if (manual) toast(activity, "আপডেট চেক করছি…")
        Thread {
            var info: UpdateInfo? = null
            var error: String? = null
            try {
                val conn = URL(UpdateLogic.VERSION_URL).openConnection() as HttpURLConnection
                conn.connectTimeout = 10_000
                conn.readTimeout = 15_000
                conn.setRequestProperty("User-Agent", "Ulton-Android")
                if (conn.responseCode == 200) {
                    val text = conn.inputStream.bufferedReader().use { it.readText() }
                    info = UpdateLogic.parse(text)
                    if (info == null) error = "আপডেটের তথ্য পড়া যায়নি"
                } else {
                    error = "সার্ভার উত্তর দিলো না (${conn.responseCode})"
                }
                conn.disconnect()
            } catch (e: Exception) {
                error = "ইন্টারনেটে পৌঁছানো যায়নি"
            }
            prefs.edit().putLong("last_check", System.currentTimeMillis()).apply()
            activity.runOnUiThread {
                if (activity.isFinishing || activity.isDestroyed) return@runOnUiThread
                val remote = info
                when {
                    remote == null -> if (manual) {
                        dialog(
                            activity, "আপডেট চেক হয়নি",
                            "দুঃখিত, আপডেট চেক করা যায়নি। ($error)\nইন্টারনেট ঠিক আছে কিনা দেখে আবার চেষ্টা করুন।"
                        )
                    }
                    UpdateLogic.isNewer(remote, currentVersionCode(activity)) ->
                        showUpdateDialog(activity, remote)
                    manual -> dialog(
                        activity, "✅ আপডেট নেই",
                        "Ulton v${currentVersionName(activity)} — এটাই সবশেষ ভার্সন, মাস্টার।"
                    )
                }
            }
        }.start()
    }

    private fun showUpdateDialog(activity: Activity, info: UpdateInfo) {
        val pending = pendingFile(activity, info)
        val message = buildString {
            append("নতুন ভার্সন v${info.versionName} এসেছে, মাস্টার।\n")
            if (info.notes.isNotEmpty()) append("\n${info.notes}\n")
            append("\nডাউনলোডের পর Android ইনস্টল স্ক্রিন খুলবে — শেষ \"Install\" ট্যাপটা আপনারই লাগবে (Android-এর নিয়ম)।")
            if (pending != null) append("\n\nআগের ডাউনলোড করা ফাইল আছে — সরাসরি ইনস্টল করা যাবে।")
        }
        AlertDialog.Builder(activity)
            .setTitle("🆕 Ulton আপডেট v${info.versionName}")
            .setMessage(message)
            .setPositiveButton(if (pending != null) "ইনস্টল করুন" else "ডাউনলোড করুন") { _, _ ->
                if (pending != null) install(activity, pending)
                else download(activity, info)
            }
            .setNegativeButton("পরে", null)
            .show()
    }

    private fun updatesDir(ctx: Context): File = File(ctx.cacheDir, "updates").apply { mkdirs() }

    private fun pendingFile(ctx: Context, info: UpdateInfo): File? {
        val f = File(updatesDir(ctx), "ulton-v${info.versionName}.apk")
        return if (f.isFile && f.length() > 100_000) f else null
    }

    private fun download(activity: Activity, info: UpdateInfo) {
        if (info.apkUrl.isEmpty() || !info.apkUrl.startsWith("https://")) {
            dialog(activity, "আপডেট হয়নি", "আপডেট ফাইলের লিংক পাওয়া যায়নি, মাস্টার।")
            return
        }
        @Suppress("DEPRECATION")
        val progress = ProgressDialog(activity).apply {
            setTitle("Ulton v${info.versionName} ডাউনলোড হচ্ছে…")
            setProgressStyle(ProgressDialog.STYLE_HORIZONTAL)
            max = 100
            setCancelable(false)
            show()
        }
        Thread {
            var failure: String? = null
            var outFile: File? = null
            try {
                val conn = URL(info.apkUrl).openConnection() as HttpURLConnection
                conn.connectTimeout = 15_000
                conn.readTimeout = 30_000
                conn.instanceFollowRedirects = true
                conn.setRequestProperty("User-Agent", "Ulton-Android")
                if (conn.responseCode !in 200..299) {
                    failure = "সার্ভার উত্তর দিলো না (${conn.responseCode})"
                } else {
                    val total = conn.contentLengthLong
                    val target = File(updatesDir(activity), "ulton-v${info.versionName}.apk")
                    val tmp = File(updatesDir(activity), "ulton-v${info.versionName}.part")
                    var done = 0L
                    conn.inputStream.use { input ->
                        tmp.outputStream().use { output ->
                            val buf = ByteArray(64 * 1024)
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                done += n
                                if (done > MAX_APK_BYTES) {
                                    failure = "ফাইল অস্বাভাবিক বড় — থামানো হয়েছে"
                                    break
                                }
                                output.write(buf, 0, n)
                                if (total > 0) {
                                    val pct = (done * 100 / total).toInt()
                                    activity.runOnUiThread { progress.progress = pct }
                                }
                            }
                        }
                    }
                    if (failure == null) {
                        if (done < 100_000) {
                            failure = "ডাউনলোড অসম্পূর্ণ হয়েছে"
                            tmp.delete()
                        } else {
                            if (target.exists()) target.delete()
                            if (tmp.renameTo(target)) outFile = target
                            else failure = "ফাইল সেভ করা যায়নি"
                        }
                    } else {
                        tmp.delete()
                    }
                }
                conn.disconnect()
            } catch (e: Exception) {
                failure = "ডাউনলোড মাঝপথে থেমে গেছে (ইন্টারনেট?)"
            }
            activity.runOnUiThread {
                try { progress.dismiss() } catch (e: Exception) { /* ignore */ }
                if (activity.isFinishing || activity.isDestroyed) return@runOnUiThread
                val file = outFile
                if (file != null) install(activity, file)
                else dialog(
                    activity, "ডাউনলোড হয়নি",
                    "দুঃখিত, মাস্টার। ($failure)\nSettings থেকে আবার \"আপডেট চেক করুন\" চাপুন।"
                )
            }
        }.start()
    }

    private fun install(activity: Activity, file: File) {
        if (!activity.packageManager.canRequestPackageInstalls()) {
            AlertDialog.Builder(activity)
                .setTitle("ইনস্টলের অনুমতি লাগবে")
                .setMessage(
                    "মাস্টার, নতুন ভার্সন ইনস্টল করতে Android-এ Ulton-কে \"অজানা অ্যাপ ইনস্টল\"-এর অনুমতি দিতে হবে। " +
                        "ডাউনলোড করা ফাইল সেভ আছে — অনুমতি দিয়ে ফিরে এসে Settings থেকে আবার আপডেট চেক চাপলেই ইনস্টল হবে।"
                )
                .setPositiveButton("অনুমতি দিন") { _, _ ->
                    try {
                        activity.startActivity(
                            Intent(
                                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                Uri.parse("package:" + activity.packageName)
                            )
                        )
                    } catch (e: Exception) {
                        toast(activity, "সেটিংস খোলা যায়নি")
                    }
                }
                .setNegativeButton("পরে", null)
                .show()
            return
        }
        try {
            val uri = ApkProvider.uriFor(activity.packageName, file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            activity.startActivity(intent)
        } catch (e: Exception) {
            dialog(activity, "ইনস্টল খোলা যায়নি", "দুঃখিত, মাস্টার — ইনস্টল স্ক্রিন খোলা যায়নি।")
        }
    }

    private fun dialog(activity: Activity, title: String, message: String) {
        AlertDialog.Builder(activity)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton("ঠিক আছে", null)
            .show()
    }

    private fun toast(activity: Activity, msg: String) =
        Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show()
}
