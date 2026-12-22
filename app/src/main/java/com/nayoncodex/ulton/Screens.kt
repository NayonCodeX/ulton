package com.nayoncodex.ulton

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast

abstract class HudActivity : Activity() {
    protected fun root(title: String): LinearLayout {
        val scroll = ScrollView(this)
        scroll.setBackgroundColor(Prefs.design(this).bg)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 48, 48, 48)
        }
        scroll.addView(col)
        setContentView(scroll)
        val a = Prefs.accent(this)
        col.addView(TextView(this).apply {
            text = title
            textSize = 24f
            setTextColor(a.primary)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        })
        return col
    }

    protected fun label(parent: LinearLayout, text: String) {
        parent.addView(TextView(this).apply {
            this.text = text
            textSize = 14f
            setTextColor(Color.rgb(165, 243, 255))
            setPadding(0, 36, 0, 8)
        })
    }

    protected fun note(parent: LinearLayout, text: String) {
        parent.addView(TextView(this).apply {
            this.text = text
            textSize = 13f
            setTextColor(Color.rgb(150, 200, 225))
            setPadding(0, 10, 0, 10)
        })
    }

    protected fun field(parent: LinearLayout, hint: String, value: String, password: Boolean = false, multiline: Boolean = false): EditText {
        val a = Prefs.accent(this)
        val e = EditText(this).apply {
            this.hint = hint
            setText(value)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.rgb(127, 184, 216))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 18f
                setColor(Prefs.design(this@HudActivity).panel)
                setStroke(2, a.primary)
            }
            setPadding(32, 28, 32, 28)
            if (password) {
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                importantForAutofill = android.view.View.IMPORTANT_FOR_AUTOFILL_NO
            }
            if (multiline) {
                minLines = 3
                gravity = Gravity.TOP
            }
        }
        parent.addView(e)
        return e
    }

    protected fun button(parent: LinearLayout, text: String, onClick: () -> Unit): Button {
        val a = Prefs.accent(this)
        val b = Button(this).apply {
            this.text = text
            isAllCaps = false
            setTextColor(Color.rgb(234, 247, 255))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 18f
                setColor(Prefs.design(this@HudActivity).panel)
                setStroke(2, a.primary)
            }
            setOnClickListener { onClick() }
        }
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        )
        lp.topMargin = 24
        parent.addView(b, lp)
        return b
    }

    protected fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    protected fun openUrl(url: String) {
        if (!url.startsWith("https://")) { toast("নিরাপদ লিংক নয়"); return }
        try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        catch (e: Exception) { toast("লিংক খোলা যায়নি") }
    }
}

class SettingsActivity : HudActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(
            android.view.WindowManager.LayoutParams.FLAG_SECURE,
            android.view.WindowManager.LayoutParams.FLAG_SECURE
        )
        val col = root("⚙ Settings")
        note(
            col,
            "আপনার নিজের ফ্রি API কী এখানে বসান। কী শুধু এই ফোনে এনক্রিপ্ট করে সেভ থাকে, " +
                "সংশ্লিষ্ট সার্ভিস ছাড়া কোথাও পাঠানো হয় না। মস্তিষ্কের ক্রম: Gemini → Groq → Z.AI → OpenRouter → SambaNova → Cloudflare → Cohere → NVIDIA → Kilo (কী লাগে না) → OVHcloud (কী লাগে না)। যেটার কী বসাবেন শুধু সেটাই চলবে।"
        )
        label(col, "Gemini API Key (aistudio.google.com থেকে ফ্রি)")
        val gemini = field(col, "Gemini key বসান", Prefs.geminiKey(this), password = true)
        button(col, "Gemini কী পেতে সাইট খুলুন") { openUrl("https://aistudio.google.com/apikey") }
        label(col, "Groq API Key (console.groq.com থেকে ফ্রি)")
        val groq = field(col, "Groq key বসান", Prefs.groqKey(this), password = true)
        button(col, "Groq কী পেতে সাইট খুলুন") { openUrl("https://console.groq.com/keys") }
        label(col, "Z.AI API Key (z.ai থেকে ফ্রি, GLM-4.7-Flash)")
        val zai = field(col, "Z.AI key বসান", Prefs.zaiKey(this), password = true)
        button(col, "Z.AI কী পেতে সাইট খুলুন") { openUrl("https://z.ai") }
        label(col, "OpenRouter API Key (openrouter.ai থেকে ফ্রি; ফ্রি মডেল দিনে ~৫০ রিকোয়েস্ট)")
        val openRouter = field(col, "OpenRouter key বসান", Prefs.openRouterKey(this), password = true)
        button(col, "OpenRouter কী পেতে সাইট খুলুন") { openUrl("https://openrouter.ai/settings/keys") }
        label(col, "SambaNova API Key (cloud.sambanova.ai থেকে ফ্রি; দিনে ~২০ রিকোয়েস্ট/মডেল)")
        val sambaNova = field(col, "SambaNova key বসান", Prefs.sambaNovaKey(this), password = true)
        button(col, "SambaNova কী পেতে সাইট খুলুন") { openUrl("https://cloud.sambanova.ai") }
        label(col, "Cloudflare Workers AI (দিনে ১০,০০০ Neurons ফ্রি) — Account ID + API Token দুটোই লাগবে")
        val cfAccount = field(col, "Cloudflare Account ID বসান", Prefs.cloudflareAccountId(this), password = true)
        val cfToken = field(col, "Cloudflare API Token বসান", Prefs.cloudflareToken(this), password = true)
        button(col, "Cloudflare টোকেন পেতে সাইট খুলুন") { openUrl("https://dash.cloudflare.com/profile/api-tokens") }
        label(col, "Cohere API Key (dashboard.cohere.com থেকে ফ্রি trial; মাসে ১,০০০ কল)")
        val cohere = field(col, "Cohere key বসান", Prefs.cohereKey(this), password = true)
        button(col, "Cohere কী পেতে সাইট খুলুন") { openUrl("https://dashboard.cohere.com/api-keys") }
        label(col, "NVIDIA API Key (build.nvidia.com থেকে ফ্রি nvapi কী; ফোন যাচাই লাগতে পারে, ~৪০ রিকোয়েস্ট/মিনিট)")
        val nvidia = field(col, "NVIDIA key বসান", Prefs.nvidiaKey(this), password = true)
        button(col, "NVIDIA কী পেতে সাইট খুলুন") { openUrl("https://build.nvidia.com") }
        label(col, "কী ছাড়া মস্তিষ্ক (anonymous relay, গ্যারান্টি নেই — চাইলে বন্ধ করুন)")
        val kiloCheck = CheckBox(this).apply {
            text = "Kilo চালু (কী লাগে না, ঘণ্টায় ~১০০–২০০ রিকোয়েস্ট/IP; প্রশ্ন relay হয়ে যায়, ব্যক্তিগত তথ্য দেবেন না)"
            isChecked = Prefs.kiloEnabled(this@SettingsActivity)
            setTextColor(Color.rgb(234, 247, 255))
        }
        col.addView(kiloCheck)
        val ovhCheck = CheckBox(this).apply {
            text = "OVHcloud চালু (কী লাগে না, মিনিটে ২ রিকোয়েস্ট/IP)"
            isChecked = Prefs.ovhEnabled(this@SettingsActivity)
            setTextColor(Color.rgb(234, 247, 255))
        }
        col.addView(ovhCheck)
        label(col, "NewsData.io API Key (খবরের শিরোনামের জন্য, ফ্রি)")
        val news = field(col, "NewsData.io key বসান", Prefs.newsKey(this), password = true)
        button(col, "NewsData.io কী পেতে সাইট খুলুন") { openUrl("https://newsdata.io") }
        fun saveAll(): Boolean {
            Prefs.setKeylessEnabled(this, kiloCheck.isChecked, ovhCheck.isChecked)
            return Prefs.saveKeys(
                this, gemini.text.toString(), groq.text.toString(), zai.text.toString(),
                news.text.toString(), openRouter.text.toString(), sambaNova.text.toString(),
                cfToken.text.toString(), cfAccount.text.toString(), cohere.text.toString(),
                nvidia.text.toString()
            )
        }
        button(col, "💾 কী সেভ করুন") {
            val ok = saveAll()
            toast(if (ok) "কী সেভ হয়েছে, মাস্টার" else "কী সেভ হয়নি — ফাঁকা জায়গা/ভুল ফরম্যাট আছে কিনা দেখুন")
        }
        label(col, "মস্তিষ্কের অবস্থা")
        val statusView = TextView(this).apply {
            textSize = 13f
            setTextColor(Color.rgb(180, 225, 245))
            setPadding(0, 8, 0, 8)
        }
        col.addView(statusView)
        fun refreshStatus() {
            val health = Prefs.providerHealth(this)
            val hasKeys = AiClient.providerKeys(this).mapValues { it.value.isNotEmpty() }
            statusView.text = ProviderLogic.statusLineBn(health, hasKeys, System.currentTimeMillis())
        }
        refreshStatus()
        for (provider in ProviderLogic.BASE_ORDER) {
            button(col, "🔌 $provider টেস্ট করুন") {
                if (!saveAll()) {
                    toast("কী সেভ হয়নি — ফরম্যাট ঠিক করুন"); return@button
                }
                toast("$provider টেস্ট চলছে…")
                AiClient.testProvider(this, provider) { reply, error ->
                    refreshStatus()
                    if (reply != null) {
                        AlertDialog.Builder(this)
                            .setTitle("✅ $provider ঠিক আছে")
                            .setMessage(reply)
                            .setPositiveButton("ঠিক আছে", null).show()
                    } else {
                        AlertDialog.Builder(this)
                            .setTitle("❌ $provider হয়নি")
                            .setMessage(error ?: "অজানা সমস্যা")
                            .setPositiveButton("ঠিক আছে", null).show()
                    }
                }
            }
        }
        label(col, "ভয়েস ভাষা (শোনা ও বলা)")
        button(col, "🗣 ভাষা বদলান (এখন: ${when (Prefs.voiceLang(this)) { "en-US" -> "English"; "auto" -> "Auto"; else -> "বাংলা" }})") {
            val options = arrayOf("বাংলা (bn-BD)", "English (en-US)", "Auto")
            val values = arrayOf("bn-BD", "en-US", "auto")
            val current = values.indexOf(Prefs.voiceLang(this)).coerceAtLeast(0)
            AlertDialog.Builder(this)
                .setTitle("ভয়েস ভাষা বাছুন")
                .setSingleChoiceItems(options, current) { dialog, which ->
                    Prefs.setVoiceLang(this, values[which])
                    dialog.dismiss()
                    recreate()
                }
                .setNegativeButton("বাতিল", null).show()
        }
        label(col, "গোপনীয়তা")
        note(
            col,
            "• মাইক শুধু আপনি চাপ দিলেই চালু হয়; গোপন রেকর্ডিং কখনো নয়।\n" +
                "• আপনার কথা ফোনের speech সার্ভিসে যায় (যেমন Google), সেটা ক্লাউড হতে পারে।\n" +
                "• লেখা প্রশ্ন বেছে নেওয়া AI প্রোভাইডারে যায় (Gemini/Groq/Z.AI/OpenRouter/SambaNova/Cloudflare/Cohere/NVIDIA, আর চালু থাকলে Kilo/OVHcloud relay)।\n" +
                "• Kilo/OVHcloud কী ছাড়া anonymous relay — গ্যারান্টি নেই, ব্যক্তিগত তথ্য দেবেন না; Settings থেকে বন্ধ করা যায়।\n" +
                "• লোকেশন শুধু আবহাওয়ার জন্য Open-Meteo-তে যায়, তাও চাপ দিলে।\n" +
                "• NewsData.io কী খবরের অনুরোধের সঙ্গে ওই সার্ভিসে যায়।\n" +
                "• সব API কী শুধু এই ফোনে এনক্রিপ্ট করে থাকে, লগে কখনো যায় না।\n" +
                "• অটো-আপডেট: অ্যাপ খুললে GitHub-এর version.json চেক হয়; নতুন ভার্সন থাকলে ডাউনলোড করে ইনস্টল স্ক্রিন খোলে — শেষ Install ট্যাপ আপনারই (Android-এর নিয়ম), চুপচাপ ইনস্টল হয় না।\n" +
                "• ভয়েস কমান্ড ফোনেই চলে: অ্যাপ খোলা, টর্চ, ভলিউম, অ্যালার্ম/টাইমার, ডিজাইন বদল। কল/SMS-এ আগে জিজ্ঞেস করে ডায়ালার/মেসেজ অ্যাপ খোলে — পাঠানো/কল আপনার ট্যাপে। ব্রাইটনেসে আলাদা অনুমতি লাগে। কন্টাক্ট পড়া হয় না।"
        )
        label(col, "ডিজাইন লুক")
        button(col, "🎨 ডিজাইন বদলান (এখন: ${Prefs.design(this).name})") {
            val names = Designs.all.map { it.name }.toTypedArray()
            AlertDialog.Builder(this)
                .setTitle("ডিজাইন লুক বাছুন")
                .setSingleChoiceItems(names, Prefs.designIndex(this)) { dialog, which ->
                    Prefs.setDesignIndex(this, which)
                    dialog.dismiss()
                    recreate()
                }
                .setNegativeButton("বাতিল", null).show()
        }
        note(col, "ভয়েসেও বলা যায়: \"ডিজাইন বদলাও\", \"নিয়ন লুক\", \"মিনিমাল করো\", \"রঙ লাল করো\"।")
        label(col, "অটো-আপডেট")
        note(
            col,
            "এখনকার ভার্সন: v${UpdateManager.currentVersionName(this)}। অ্যাপ খুললে নিজে থেকে আপডেট চেক হয়। " +
                "নতুন ভার্সন এলে ডাউনলোড করে ইনস্টল স্ক্রিন খুলবে — শেষ Install ট্যাপটা আপনারই লাগবে।"
        )
        button(col, "🔄 এখনই আপডেট চেক করুন") { UpdateManager.check(this, manual = true) }
        label(col, "ভয়েস / টেক্সট কমান্ড")
        note(
            col,
            "বলুন বা লিখুন:\n" +
                "• \"Facebook খোলো\" / \"YouTube খোলো\" / \"WhatsApp খোলো\" (পরিচিত অ্যাপ + নাম ধরে যেকোনো অ্যাপ)\n" +
                "• \"টর্চ জ্বালাও / নিভাও\", \"ভলিউম বাড়াও / কমাও / মিউট\", \"ব্রাইটনেস বাড়াও\"\n" +
                "• \"WiFi সেটিংস\", \"Bluetooth সেটিংস\"\n" +
                "• \"সকাল ৭টায় অ্যালার্ম দাও\", \"৫ মিনিটের টাইমার\"\n" +
                "• \"017… কল করো\", \"017… নম্বরে মেসেজ পাঠাও …\" (আগে জিজ্ঞেস করবে)\n" +
                "• \"… খুঁজো\" (ওয়েব সার্চ), \"ব্যাটারি কত\", \"কয়টা বাজে\", \"আজ কত তারিখ\"\n" +
                "• \"ডিজাইন বদলাও\", \"নিয়ন লুক\", \"রঙ নীল করো\"\n" +
                "বাকি সব প্রশ্ন AI মস্তিষ্কে যাবে।"
        )
        label(col, "থিম রং")
        button(col, "🎨 থিম রং বদলান (এখন: ${Prefs.accent(this).name})") {
            val names = Themes.all.map { it.name }.toTypedArray()
            AlertDialog.Builder(this)
                .setTitle("থিম রং বাছুন")
                .setSingleChoiceItems(names, Prefs.themeIndex(this)) { dialog, which ->
                    Prefs.setThemeIndex(this, which)
                    dialog.dismiss()
                    recreate()
                }
                .setNegativeButton("বাতিল", null).show()
        }
        note(col, "Ulton v1.2.0\nMade by Nayon Ahamed (NayonCodeX)")
        button(col, "GitHub: NayonCodeX") { openUrl("https://github.com/NayonCodeX") }
        button(col, "Facebook") { openUrl("https://www.facebook.com/NayonAhamedOfficial") }
    }
}

class MemoryActivity : HudActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val col = root("🧠 Memory")
        note(col, "মাস্টার সম্পর্কে তথ্য লিখে রাখুন — Ulton উত্তর দেওয়ার সময় এগুলো মনে রাখবে। সব তথ্য শুধু এই ফোনে থাকে।")
        val input = field(col, "যেমন: আমার প্রিয় রং নীল", "")
        val listBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun render() {
            listBox.removeAllViews()
            val items = Prefs.memoryList(this)
            if (items.isEmpty()) note(listBox, "এখনো কিছু মনে রাখা হয়নি।")
            items.forEachIndexed { index, item ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, 12, 0, 12)
                }
                row.addView(TextView(this).apply {
                    text = "• $item"
                    textSize = 15f
                    setTextColor(Color.rgb(234, 247, 255))
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                })
                row.addView(Button(this).apply {
                    this.text = "মুছুন"
                    isAllCaps = false
                    setOnClickListener {
                        val cur = Prefs.memoryList(this@MemoryActivity)
                        if (index in cur.indices) {
                            cur.removeAt(index)
                            Prefs.saveMemory(this@MemoryActivity, cur)
                            render()
                        }
                    }
                })
                listBox.addView(row)
            }
        }
        button(col, "➕ Memory-তে যোগ করুন") {
            val text = input.text.toString().trim().take(500)
            if (text.isEmpty()) { toast("আগে কিছু লিখুন"); return@button }
            val cur = Prefs.memoryList(this)
            cur.add(text)
            Prefs.saveMemory(this, cur)
            input.setText("")
            render()
            toast("মনে রেখেছি, মাস্টার")
        }
        col.addView(listBox)
        render()
    }
}

class SoulActivity : HudActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val col = root("✨ Soul")
        note(col, "Ulton-এর নাম, ডাক আর স্বভাব ঠিক করুন।")
        label(col, "সহকারীর নাম")
        val name = field(col, "Ulton", Prefs.assistantName(this))
        label(col, "আপনাকে যেভাবে ডাকবে")
        val title = field(col, "মাস্টার", Prefs.userTitle(this))
        label(col, "স্বভাব / নির্দেশনা")
        val personality = field(col, "স্বভাব লিখুন", Prefs.personality(this), multiline = true)
        label(col, "গলার পিচ (কম = গভীর Ulton গলা)")
        val pitch = SeekBar(this).apply {
            max = 100
            progress = ((Prefs.voicePitch(this@SoulActivity) - 0.5f) / 1.0f * 100).toInt().coerceIn(0, 100)
        }
        col.addView(pitch)
        label(col, "কথার গতি")
        val rate = SeekBar(this).apply {
            max = 100
            progress = ((Prefs.voiceRate(this@SoulActivity) - 0.5f) / 1.0f * 100).toInt().coerceIn(0, 100)
        }
        col.addView(rate)
        button(col, "💾 Soul সেভ করুন") {
            Prefs.saveSoul(
                this,
                name.text.toString().trim().ifEmpty { "Ulton" },
                title.text.toString().trim().ifEmpty { "মাস্টার" },
                personality.text.toString().trim()
            )
            Prefs.saveVoice(this, 0.5f + pitch.progress / 100f, 0.5f + rate.progress / 100f)
            toast("Soul সেভ হয়েছে, মাস্টার")
            finish()
        }
    }
}

class TasksActivity : HudActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val col = root("✅ Today Tasks")
        val input = field(col, "নতুন কাজ লিখুন", "")
        val listBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun render() {
            listBox.removeAllViews()
            val items = Prefs.taskList(this)
            if (items.isEmpty()) note(listBox, "আজ কোনো কাজ নেই, মাস্টার।")
            items.forEachIndexed { index, item ->
                val done = item.startsWith("1|")
                val text = item.drop(2)
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, 10, 0, 10)
                }
                row.addView(CheckBox(this).apply {
                    isChecked = done
                    setOnCheckedChangeListener { _, checked ->
                        val cur = Prefs.taskList(this@TasksActivity)
                        if (index in cur.indices) {
                            cur[index] = (if (checked) "1|" else "0|") + text
                            Prefs.saveTasks(this@TasksActivity, cur)
                            render()
                        }
                    }
                })
                row.addView(TextView(this).apply {
                    this.text = text
                    textSize = 15f
                    setTextColor(if (done) Color.rgb(120, 160, 185) else Color.rgb(234, 247, 255))
                    if (done) paintFlags = paintFlags or android.graphics.Paint.STRIKE_THRU_TEXT_FLAG
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                })
                row.addView(Button(this).apply {
                    this.text = "মুছুন"
                    isAllCaps = false
                    setOnClickListener {
                        val cur = Prefs.taskList(this@TasksActivity)
                        if (index in cur.indices) {
                            cur.removeAt(index)
                            Prefs.saveTasks(this@TasksActivity, cur)
                            render()
                        }
                    }
                })
                listBox.addView(row)
            }
        }
        button(col, "➕ কাজ যোগ করুন") {
            val text = input.text.toString().trim().take(500)
            if (text.isEmpty()) { toast("আগে কাজ লিখুন"); return@button }
            val cur = Prefs.taskList(this)
            cur.add("0|$text")
            Prefs.saveTasks(this, cur)
            input.setText("")
            render()
        }
        col.addView(listBox)
        render()
    }
}
