package com.nayoncodex.ulton

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.location.LocationManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.util.Calendar
import java.util.Locale

class MainActivity : Activity(), TextToSpeech.OnInitListener {

    private lateinit var core: CoreView
    private lateinit var wave: WaveformView
    private lateinit var txtStatus: TextView
    private lateinit var txtClock: TextView
    private lateinit var txtDate: TextView
    private lateinit var txtSystem: TextView
    private lateinit var txtToday: TextView
    private lateinit var txtOnline: TextView
    private lateinit var chatBox: LinearLayout
    private lateinit var chatScroll: ScrollView
    private lateinit var inputText: EditText
    private lateinit var btnMic: Button
    private lateinit var btnSpeaker: Button

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var recognizer: SpeechRecognizer? = null
    private var callMode = false
    private var weatherLine: String = "আবহাওয়া লোড হচ্ছে…"
    private var busy = false
    private var currentRequest: RequestHandle? = null
    private var generation = 0
    private var speaking = false
    private var pausedInCall = false
    private var audioManager: AudioManager? = null
    private var focusRequest: AudioFocusRequest? = null
    private val history = mutableListOf<ChatTurn>()
    private val handler = Handler(Looper.getMainLooper())

    private val bnDigits = charArrayOf('০', '১', '২', '৩', '৪', '৫', '৬', '৭', '৮', '৯')
    private fun bn(n: Int): String = n.toString().map { if (it.isDigit()) bnDigits[it - '0'] else it }.joinToString("")
    private val bnDays = arrayOf("রবিবার", "সোমবার", "মঙ্গলবার", "বুধবার", "বৃহস্পতিবার", "শুক্রবার", "শনিবার")
    private val bnMonths = arrayOf(
        "জানুয়ারি", "ফেব্রুয়ারি", "মার্চ", "এপ্রিল", "মে", "জুন",
        "জুলাই", "আগস্ট", "সেপ্টেম্বর", "অক্টোবর", "নভেম্বর", "ডিসেম্বর"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        core = findViewById(R.id.coreView)
        wave = findViewById(R.id.waveView)
        txtStatus = findViewById(R.id.txtStatus)
        txtClock = findViewById(R.id.txtClock)
        txtDate = findViewById(R.id.txtDate)
        txtSystem = findViewById(R.id.txtSystem)
        txtToday = findViewById(R.id.txtToday)
        txtOnline = findViewById(R.id.txtOnline)
        chatBox = findViewById(R.id.chatBox)
        chatScroll = findViewById(R.id.chatScroll)
        inputText = findViewById(R.id.inputText)
        btnMic = findViewById(R.id.btnMic)
        btnSpeaker = findViewById(R.id.btnSpeaker)

        audioManager = getSystemService(AudioManager::class.java)
        tts = TextToSpeech(this, this)
        applyTheme()
        updateClockLoop()
        refreshPanels()
        fetchWeather()
        greet()
        UpdateManager.check(this, manual = false)

        findViewById<Button>(R.id.btnSend).setOnClickListener {
            val text = inputText.text.toString().trim().take(4000)
            if (text.isNotEmpty()) {
                inputText.setText("")
                askUlton(text, speakReply = Prefs.speakerOn(this))
            }
        }
        btnMic.setOnClickListener { toggleCall() }
        findViewById<Button>(R.id.btnStop).setOnClickListener { stopAll("থামানো হয়েছে, মাস্টার") }
        btnSpeaker.setOnClickListener {
            val on = !Prefs.speakerOn(this)
            Prefs.setSpeakerOn(this, on)
            btnSpeaker.text = if (on) "🔊" else "🔇"
            if (!on) tts?.stop()
            toast(if (on) "ভয়েস চালু" else "ভয়েস বন্ধ")
        }
        btnSpeaker.text = if (Prefs.speakerOn(this)) "🔊" else "🔇"
        findViewById<Button>(R.id.btnTheme).setOnClickListener { pickTheme() }
        findViewById<Button>(R.id.btnHeadlines).setOnClickListener { showHeadlines() }
        findViewById<View>(R.id.panelSystem).setOnClickListener { requestLocationWeather() }
        findViewById<Button>(R.id.btnMemory).setOnClickListener {
            startActivity(Intent(this, MemoryActivity::class.java))
        }
        findViewById<Button>(R.id.btnSoul).setOnClickListener {
            startActivity(Intent(this, SoulActivity::class.java))
        }
        findViewById<Button>(R.id.btnTasks).setOnClickListener {
            startActivity(Intent(this, TasksActivity::class.java))
        }
        findViewById<Button>(R.id.btnSettings).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        findViewById<TextView>(R.id.txtCredit).setOnClickListener {
            openUrl("https://github.com/NayonCodeX")
        }
    }

    override fun onResume() {
        super.onResume()
        applyTheme()
        refreshPanels()
        findViewById<TextView>(R.id.txtName).text =
            Prefs.assistantName(this).uppercase(Locale.ENGLISH).toCharArray().joinToString(" ")
    }

    override fun onPause() {
        super.onPause()
        // Never keep mic/TTS running in background.
        if (callMode) pausedInCall = true
        callMode = false
        currentRequest?.cancel()
        currentRequest = null
        generation++
        busy = false
        recognizer?.cancel()
        recognizer?.destroy()
        recognizer = null
        tts?.stop()
        speaking = false
        abandonAudioFocus()
        btnMic.text = "🎙"
        setState(CoreState.IDLE, if (pausedInCall) "কল থামানো হয়েছে — আবার মাইকে চাপ দিন" else "প্রস্তুত, ${Prefs.userTitle(this)}")
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        currentRequest?.cancel()
        recognizer?.destroy()
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }

    // ---------- Theme ----------
    private fun panelBg(accent: Int): GradientDrawable {
        val d = Prefs.design(this)
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = d.corner
            setColor(d.panel)
            setStroke(2, accent)
        }
    }

    private fun applyTheme() {
        val a = Prefs.accent(this)
        val d = Prefs.design(this)
        findViewById<View>(R.id.rootScroll).setBackgroundColor(d.bg)
        core.accent = a.primary; core.accentLight = a.light
        core.ringStyle = d.ringStyle
        core.speedMul = d.speedMul
        core.glowAlpha = d.glowAlpha
        wave.accent = d.wave
        txtStatus.setTextColor(a.primary)
        txtOnline.setTextColor(a.primary)
        txtDate.setTextColor(a.light)
        findViewById<TextView>(R.id.lblSystem).setTextColor(a.primary)
        findViewById<TextView>(R.id.lblToday).setTextColor(a.primary)
        findViewById<View>(R.id.panelSystem).background = panelBg(a.primary)
        findViewById<View>(R.id.panelToday).background = panelBg(a.primary)
        chatScroll.background = panelBg(a.primary)
        inputText.background = panelBg(a.primary)
        btnMic.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(d.panel)
            setStroke(4, a.primary)
        }
        btnMic.setTextColor(Color.WHITE)
        listOf(
            R.id.btnSend, R.id.btnStop, R.id.btnSpeaker, R.id.btnTheme, R.id.btnHeadlines,
            R.id.btnMemory, R.id.btnSoul, R.id.btnTasks, R.id.btnSettings
        ).forEach { id ->
            val b = findViewById<Button>(id)
            b.background = panelBg(a.primary)
            b.setTextColor(Color.rgb(234, 247, 255))
        }
    }

    private fun pickTheme() {
        val options = Designs.all.map { "🎨 ${it.name}" } +
            Themes.all.map { "রঙ: ${it.name}" }
        AlertDialog.Builder(this)
            .setTitle("ডিজাইন লুক / রঙ বাছুন")
            .setItems(options.toTypedArray()) { _, which ->
                if (which < Designs.all.size) {
                    Prefs.setDesignIndex(this, which)
                    toast("ডিজাইন: ${Designs.all[which].name}")
                } else {
                    val idx = which - Designs.all.size
                    Prefs.setThemeIndex(this, idx)
                    toast("রঙ: ${Themes.all[idx].name}")
                }
                applyTheme()
            }
            .setNegativeButton("বাতিল", null)
            .show()
    }

    private fun fetchWeather() {
        var lat = 23.8103
        var lon = 90.4125
        var place = "ঢাকা"
        if (checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            try {
                val lm = getSystemService(LocationManager::class.java)
                val loc = lm?.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                    ?: lm?.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                if (loc != null) {
                    lat = loc.latitude
                    lon = loc.longitude
                    place = "আপনার এলাকা"
                }
            } catch (e: Exception) { /* Dhaka default */ }
        }
        LiveData.fetchWeather(lat, lon) { info, error ->
            weatherLine = if (info != null) {
                "$place: ${bn(info.tempC)}°C, ${info.describeBn()} (অনুভূত ${bn(info.feelsC)}°C)"
            } else {
                "আবহাওয়া পাওয়া যায়নি (অফলাইন?)"
            }
            refreshPanels()
        }
    }

    private fun requestLocationWeather() {
        if (checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION), 42)
        } else {
            weatherLine = "আবহাওয়া লোড হচ্ছে…"
            refreshPanels()
            fetchWeather()
        }
    }

    private fun showHeadlines() {
        val key = Prefs.newsKey(this)
        if (key.isEmpty()) {
            AlertDialog.Builder(this)
                .setTitle("📰 Headlines — আসল শিরোনামের জন্য Settings-এ NewsData.io কী বসান")
                .setItems(arrayOf("প্রথম আলো", "BBC বাংলা", "যুগান্তর", "Daily Star")) { _, which ->
                    openUrl(
                        arrayOf(
                            "https://www.prothomalo.com",
                            "https://www.bbc.com/bengali",
                            "https://www.jugantor.com",
                            "https://www.thedailystar.net"
                        )[which]
                    )
                }
                .setNegativeButton("বাতিল", null)
                .show()
            return
        }
        toast("শিরোনাম আনছি…")
        LiveData.fetchHeadlines(key) { headlines, error ->
            if (headlines != null) {
                val titles = headlines.map { "• ${it.title}" }.toTypedArray()
                AlertDialog.Builder(this)
                    .setTitle("📰 আজকের শিরোনাম (ফ্রি প্ল্যানে কিছুটা দেরি হতে পারে)")
                    .setItems(titles) { _, which ->
                        val link = headlines[which].link
                        if (link.isNotEmpty()) openUrl(link)
                    }
                    .setNegativeButton("বন্ধ", null)
                    .show()
            } else {
                AlertDialog.Builder(this)
                    .setTitle("📰 Headlines")
                    .setMessage("শিরোনাম আনা যায়নি, মাস্টার। ($error)\nইন্টারনেট আর NewsData.io কী ঠিক আছে কিনা দেখুন।")
                    .setPositiveButton("ঠিক আছে", null)
                    .show()
            }
        }
    }

    private fun openUrl(url: String) {
        if (!url.startsWith("https://")) { toast("নিরাপদ লিংক নয়"); return }
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: Exception) {
            toast("লিংক খোলা যায়নি")
        }
    }

    // ---------- Clock / panels ----------
    private fun updateClockLoop() {
        val cal = Calendar.getInstance()
        var hour = cal.get(Calendar.HOUR)
        if (hour == 0) hour = 12
        val ampm = if (cal.get(Calendar.AM_PM) == Calendar.AM) "AM" else "PM"
        txtClock.text = String.format(Locale.ENGLISH, "%02d:%02d %s", hour, cal.get(Calendar.MINUTE), ampm)
        txtDate.text = "${bnDays[cal.get(Calendar.DAY_OF_WEEK) - 1]} — ${bn(cal.get(Calendar.DAY_OF_MONTH))} " +
            "${bnMonths[cal.get(Calendar.MONTH)]} ${bn(cal.get(Calendar.YEAR))}"
        handler.postDelayed({ updateClockLoop() }, 15000)
    }

    private fun refreshPanels() {
        val batteryIntent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) level * 100 / scale else -1
        val net = networkLabel()
        val health = Prefs.providerHealth(this)
        val hasKeys = AiClient.providerKeys(this).mapValues { it.value.isNotEmpty() }
        val providerLine = ProviderLogic.statusLineBn(health, hasKeys, System.currentTimeMillis())
        txtSystem.text = "$weatherLine\nব্যাটারি: ${if (pct >= 0) bn(pct) + "%" else "—"} • $net\n$providerLine"
        val tasks = Prefs.taskList(this)
        val open = tasks.count { it.startsWith("0|") }
        val mem = Prefs.memoryList(this).size
        txtToday.text = "কাজ বাকি: ${bn(open)}টি\nMemory: ${bn(mem)}টি তথ্য"
        val hasKey = hasKeys.values.any { it }
        txtOnline.text = if (hasKey) "● ONLINE" else "● KEY দরকার"
    }

    private fun networkLabel(): String {
        return try {
            val cm = getSystemService(ConnectivityManager::class.java)
            val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
            when {
                caps == null -> "অফলাইন"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "WiFi"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "মোবাইল ডেটা"
                else -> "অনলাইন"
            }
        } catch (e: Exception) { "—" }
    }

    // ---------- Chat ----------
    private fun greet() {
        val cal = Calendar.getInstance()
        val h = cal.get(Calendar.HOUR_OF_DAY)
        val salutation = when {
            h < 12 -> "শুভ সকাল"
            h < 17 -> "শুভ দুপুর"
            h < 20 -> "শুভ সন্ধ্যা"
            else -> "শুভ রাত্রি"
        }
        val name = Prefs.assistantName(this)
        val title = Prefs.userTitle(this)
        addMessage(false, "$salutation, $title। আমি $name — আপনার সেবায় হাজির। কথা বলতে মাইকে চাপ দিন, অথবা লিখুন।")
        if (AiClient.providerKeys(this).values.all { it.isEmpty() }) {
            addMessage(
                false,
                "একটা কথা, $title: AI উত্তরের জন্য Settings-এ আপনার ফ্রি API কী বসাতে হবে " +
                    "(Gemini/Groq/Z.AI ইত্যাদি), অথবা কী-ছাড়া Kilo/OVHcloud চালু রাখুন। " +
                    "কী ছাড়াও ভয়েস কমান্ড, ঘড়ি, Tasks, Memory আর ডিজাইন চলবে।"
            )
        }
    }

    private fun addMessage(fromUser: Boolean, text: String) {
        val a = Prefs.accent(this)
        val label = TextView(this).apply {
            this.text = if (fromUser) "আপনি" else Prefs.assistantName(this@MainActivity).uppercase(Locale.ENGLISH)
            textSize = 10f
            setTextColor(if (fromUser) Color.rgb(255, 210, 140) else a.primary)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        val body = TextView(this).apply {
            this.text = text
            textSize = 15f
            setTextColor(Color.rgb(234, 247, 255))
            setPadding(0, 2, 0, 10)
        }
        chatBox.addView(label)
        chatBox.addView(body)
        chatScroll.post { chatScroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun setState(state: CoreState, status: String) {
        core.state = state
        wave.active = state == CoreState.LISTENING || state == CoreState.SPEAKING
        txtStatus.text = status
    }

    private fun askUlton(userText: String, speakReply: Boolean) {
        if (busy) return
        // Local voice/text commands first (open app, torch, design, ...).
        val command = CommandParser.parse(userText)
        if (command != null) {
            addMessage(true, userText)
            setState(CoreState.THINKING, "করছি, ${Prefs.userTitle(this)}…")
            Commands.execute(this, command) { result ->
                applyTheme()
                addMessage(false, result)
                if (speakReply) {
                    speak(result)
                } else {
                    setState(CoreState.IDLE, "প্রস্তুত, ${Prefs.userTitle(this)}")
                    if (callMode) listen()
                }
            }
            return
        }
        busy = true
        val gen = ++generation
        addMessage(true, userText)
        setState(CoreState.THINKING, "ভাবছি, ${Prefs.userTitle(this)}…")
        currentRequest = AiClient.ask(this, history.toList(), userText) { reply, provider, error ->
            if (gen != generation) return@ask
            busy = false
            currentRequest = null
            refreshPanels()
            if (reply != null) {
                history.add(ChatTurn(true, userText))
                history.add(ChatTurn(false, reply))
                addMessage(false, reply)
                if (speakReply) {
                    speak(reply)
                } else {
                    setState(CoreState.IDLE, "প্রস্তুত, ${Prefs.userTitle(this)}")
                    if (callMode) listen()
                }
            } else {
                val msg = if (AiClient.providerKeys(this).values.all { it.isEmpty() }) {
                    "দুঃখিত ${Prefs.userTitle(this)}, এখনো API কী বসানো হয়নি, কী-ছাড়া মস্তিষ্কও বন্ধ। Settings-এ ফ্রি কী বসান অথবা Kilo/OVHcloud চালু করুন।"
                } else {
                    "দুঃখিত ${Prefs.userTitle(this)}, উত্তর আনতে পারলাম না। $error"
                }
                addMessage(false, msg)
                setState(CoreState.IDLE, "প্রস্তুত, ${Prefs.userTitle(this)}")
                callMode = false
                btnMic.text = "🎙"
            }
        }
    }

    // ---------- Voice call ----------
    private fun toggleCall() {
        if (callMode && speaking) {
            // Barge-in: interrupt Ulton's speech and listen again, call stays on.
            tts?.stop()
            speaking = false
            listen()
            return
        }
        if (callMode) {
            stopAll("কল শেষ, ${Prefs.userTitle(this)}")
            return
        }
        pausedInCall = false
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 41)
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            toast("এই ফোনে ভয়েস শোনার সার্ভিস নেই")
            return
        }
        callMode = true
        btnMic.text = "📞"
        listen()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 42) {
            fetchWeather()
            return
        }
        if (requestCode == 41) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                toggleCall()
            } else {
                toast("মাইক অনুমতি ছাড়া কল হবে না, মাস্টার")
            }
        }
    }

    private fun listen() {
        if (!callMode) return
        tts?.stop()
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(this)
        recognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                setState(CoreState.LISTENING, "শুনছি, ${Prefs.userTitle(this@MainActivity)}…")
            }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                setState(CoreState.THINKING, "বুঝছি…")
            }
            override fun onError(error: Int) {
                if (!callMode) return
                when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                        handler.postDelayed({ if (callMode) listen() }, 600)
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
                        handler.postDelayed({ if (callMode) listen() }, 1200)
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                        setState(CoreState.IDLE, "মাইক অনুমতি নেই, মাস্টার")
                        callMode = false
                        btnMic.text = "🎙"
                    }
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> {
                        setState(CoreState.IDLE, "ইন্টারনেট নেই — ভয়েস শোনা যাচ্ছে না")
                        callMode = false
                        btnMic.text = "🎙"
                    }
                    SpeechRecognizer.ERROR_AUDIO -> {
                        setState(CoreState.IDLE, "মাইকে সমস্যা হলো, আবার চেষ্টা করুন")
                        callMode = false
                        btnMic.text = "🎙"
                    }
                    else -> {
                        setState(CoreState.IDLE, "শুনতে সমস্যা হলো, আবার চেষ্টা করুন")
                        callMode = false
                        btnMic.text = "🎙"
                    }
                }
            }
            override fun onResults(results: Bundle?) {
                val texts = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val text = texts?.firstOrNull()?.trim().orEmpty()
                if (text.isEmpty()) {
                    if (callMode) handler.postDelayed({ listen() }, 400)
                } else {
                    askUlton(text, speakReply = true)
                }
            }
            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()?.trim().orEmpty()
                if (partial.isNotEmpty() && callMode) {
                    txtStatus.text = "শুনছি: $partial"
                }
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val lang = Prefs.voiceLang(this)
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            if (lang != "auto") {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, lang)
            }
            putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        requestAudioFocus()
        try {
            recognizer?.startListening(intent)
        } catch (e: Exception) {
            setState(CoreState.IDLE, "মাইক চালু করা যায়নি")
            callMode = false
            btnMic.text = "🎙"
        }
    }

    private fun stopAll(status: String) {
        callMode = false
        pausedInCall = false
        busy = false
        generation++
        currentRequest?.cancel()
        currentRequest = null
        speaking = false
        abandonAudioFocus()
        recognizer?.cancel()
        recognizer?.destroy()
        recognizer = null
        tts?.stop()
        btnMic.text = "🎙"
        setState(CoreState.IDLE, status)
    }

    // ---------- TTS ----------
    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            ttsReady = true
            val bn = Locale("bn", "BD")
            val result = tts?.setLanguage(bn)
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts?.language = Locale.ENGLISH
            }
            tts?.setPitch(Prefs.voicePitch(this))
            tts?.setSpeechRate(Prefs.voiceRate(this))
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    runOnUiThread {
                        speaking = true
                        setState(CoreState.SPEAKING, "বলছি, ${Prefs.userTitle(this@MainActivity)}… (থামাতে মাইকে চাপ দিন)")
                    }
                }
                override fun onDone(utteranceId: String?) {
                    runOnUiThread {
                        speaking = false
                        if (callMode) listen()
                        else setState(CoreState.IDLE, "প্রস্তুত, ${Prefs.userTitle(this@MainActivity)}")
                    }
                }
                override fun onStop(utteranceId: String?, interrupted: Boolean) {
                    runOnUiThread { speaking = false }
                }
                @Deprecated("deprecated")
                override fun onError(utteranceId: String?) {
                    runOnUiThread {
                        speaking = false
                        if (callMode) listen()
                        else setState(CoreState.IDLE, "প্রস্তুত, ${Prefs.userTitle(this@MainActivity)}")
                    }
                }
            })
        }
    }

    private fun speak(text: String) {
        if (!ttsReady || !Prefs.speakerOn(this)) {
            if (callMode) listen() else setState(CoreState.IDLE, "প্রস্তুত, ${Prefs.userTitle(this)}")
            return
        }
        tts?.setPitch(Prefs.voicePitch(this))
        tts?.setSpeechRate(Prefs.voiceRate(this))
        if (Prefs.voiceLang(this) == "en-US") {
            val r = tts?.setLanguage(Locale.US)
            if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts?.language = Locale("bn", "BD")
            }
        } else {
            val r = tts?.setLanguage(Locale("bn", "BD"))
            if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts?.language = Locale.ENGLISH
            }
        }
        requestAudioFocus()
        val clean = text.replace(Regex("[*#`_>\\[\\]]"), "")
        tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "ulton_reply")
    }

    private fun requestAudioFocus() {
        try {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
            focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(attrs)
                .build()
            focusRequest?.let { audioManager?.requestAudioFocus(it) }
        } catch (e: Exception) { /* focus is best-effort */ }
    }

    private fun abandonAudioFocus() {
        try { focusRequest?.let { audioManager?.abandonAudioFocusRequest(it) } } catch (e: Exception) { /* ignore */ }
        focusRequest = null
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
}
