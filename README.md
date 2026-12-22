<div align="center">

<img src="icon-512.png" width="160" alt="Ulton logo" />

# Ulton — AI Assistant for Android

**Ulton by NayonCodeX — আপনার নিজের AI সহকারী, Ulton Core হাতে**

Ulton is a free AI voice assistant Android app by **Nayon Ahamed (NayonCodeX)** with its own holographic Ulton Core design. Talk to Ulton in Bangla or English with live voice call conversation, change theme colours, and use three AI brains — Google Gemini, Groq and Z.AI GLM — with your own free API keys. Search: Ulton, Ulton AI, Ulton app, Ulton assistant, Bangla AI assistant, voice assistant Android, NayonCodeX, NayonCodeX Ulton.

[![Android](https://img.shields.io/badge/Android-APK-3DDC84?logo=android&logoColor=white)](#-download)
[![Kotlin](https://img.shields.io/badge/Kotlin-1.9-7F52FF?logo=kotlin&logoColor=white)](#)
[![Version](https://img.shields.io/badge/version-1.1.0-00E5FF)](#)
[![License](https://img.shields.io/badge/license-MIT-blue)](LICENSE)

<img src="docs/logo-preview.png" width="640" alt="Ulton logo preview" />
<br/>
<img src="docs/ulton-design.png" width="300" alt="Ulton Core design" />

</div>

## ⬇ Download

**[⬇ Ulton APK ডাউনলোড করুন (Releases)](https://github.com/NayonCodeX/ulton/releases)**

APK ডাউনলোড করে ফোনে ইনস্টল করুন (Unknown sources অনুমতি লাগতে পারে)।

## ✨ Features

- 🌀 **Ulton Core HUD** — অ্যানিমেটেড AI কোর: ঘূর্ণায়মান রিং, শোনা/ভাবা/বলার সময় আলাদা পালস, ভয়েস ওয়েভফর্ম
- 🎨 **থিম রং বদলানো** — সায়ান, বেগুনি, সবুজ, লাল, সোনালি, গোলাপি, কমলা, নীল; পছন্দ সেভ থাকে
- 📞 **ভয়েস কল কথোপকথন** — মাইকে চাপ দিন, বাংলায় বলুন; Ulton শুনে গলায় উত্তর দিয়ে আবার শুনবে (STOP দিয়ে থামান)
- 💬 **টেক্সট চ্যাট** — লিখেও কথা বলা যায়, উত্তর গলায়ও শোনা যায়
- 🧠 **তিন মস্তিষ্ক** — Google **Gemini** মূল + **Groq** ব্যাকআপ + **Z.AI GLM-4.7-Flash** তৃতীয় ব্যাকআপ; একটা ব্যর্থ/লিমিট শেষ হলে পরেরটা নিজে থেকে চলবে
- 🔐 **নিজের কী, নিজের ফোনে** — ফ্রি Gemini/Groq API কী Settings-এ বসান; কী Android KeyStore দিয়ে এনক্রিপ্ট করে শুধু ফোনে থাকে
- 🧠 **Memory** — মাস্টার সম্পর্কে তথ্য মনে রাখে, উত্তরে ব্যবহার করে
- ✨ **Soul** — সহকারীর নাম, ডাক, স্বভাব, গলার পিচ ও গতি বদলানো
- ✅ **Today Tasks** — আজকের কাজের তালিকা, HUD প্যানেলে বাকি কাজ দেখায়
- 🌦 **আবহাওয়া** — Open-Meteo (কী লাগে না), ঢাকা ডিফল্ট; SYSTEM প্যানেলে চাপ দিলে নিজের এলাকার আবহাওয়া
- 📰 **Headlines** — NewsData.io ফ্রি কী বসালে বাংলাদেশের আসল শিরোনাম অ্যাপেই (ফ্রি প্ল্যানে কিছুটা দেরি হতে পারে); কী ছাড়া খবরের সাইটে লিংক
- 🕐 বাংলা ঘড়ি-তারিখ, ব্যাটারি ও নেটওয়ার্ক স্ট্যাটাস প্যানেল
- 🔋 হালকা ও স্মুথ — কোনো ভারী লাইব্রেরি নেই, অফলাইনেও ঘড়ি/Tasks/Memory/থিম চলে

## 🚀 শুরু করুন

1. APK ইনস্টল করে Ulton খুলুন
2. **Settings**-এ যান → [aistudio.google.com](https://aistudio.google.com/apikey) থেকে ফ্রি **Gemini** কী বসান
3. চাইলে [console.groq.com](https://console.groq.com/keys) থেকে ফ্রি **Groq** আর [z.ai](https://z.ai) থেকে ফ্রি **Z.AI** কী-ও বসান (ব্যাকআপ)
   খবরের জন্য [newsdata.io](https://newsdata.io) থেকে ফ্রি কী বসান; আবহাওয়ার জন্য কী লাগে না
4. **সংযোগ টেস্ট** চাপুন, তারপর মাইকে চাপ দিয়ে বাংলায় বলুন — "হ্যালো Ulton!"

> API কী কখনো চ্যাটে বা কারো সঙ্গে শেয়ার করবেন না। কী শুধু অ্যাপের Settings-এ বসান।

## 🔐 Security

- API কী শুধু আপনার ফোনে **Android KeyStore (AES-GCM)** দিয়ে এনক্রিপ্ট করে থাকে; অ্যাপে কোনো হার্ডকোড কী নেই, কী লগও হয় না
- সব নেটওয়ার্ক কল **HTTPS-only** (cleartext বন্ধ), Settings স্ক্রিনে স্ক্রিনশট সুরক্ষা (FLAG_SECURE)
- ব্যাকআপ বন্ধ (`allowBackup=false`), শুধু দরকারি অনুমতি: মাইক (কলের সময়) ও মোটামুটি লোকেশন (আবহাওয়া, চাইলে)
- কোনো থার্ড-পার্টি লাইব্রেরি নেই; release বিল্ডে R8 minify চালু

## 🆕 v1.1.0 (Phase 1)

- ⏹ **STOP সত্যিই থামায়** — AI রিকোয়েস্ট বাতিল হয়, দেরিতে উত্তর এসে বলবে না
- 🧠 স্মার্ট fallback: এরর ভাগ (ভুল কী / লিমিট / নেট / timeout / সার্ভার), কুলডাউন, প্রোভাইডার স্ট্যাটাস SYSTEM প্যানেল ও Settings-এ, প্রতি প্রোভাইডার আলাদা টেস্ট
- ⏱ টাইমআউট: connect 10s, read 30s, মোট বাজেট 75s — মিনিটের পর মিনিট আটকাবে না
- 🎙 ভয়েস: ব্যাকগ্রাউন্ডে গেলে মাইক/TTS থামে, কথা বলার মাঝে মাইকে চাপ দিলে থামিয়ে শুনবে (barge-in), লাইভ লেখা (partial), বাংলা / English / Auto ভাষা
- 🔋 Core অ্যানিমেশন স্ক্রিনে না থাকলে থামে, ব্যাটারি সেভারে ধীর হয়
- ✅ ইউনিট টেস্ট + lint + build GitHub Actions-এ

## 🔏 Privacy disclosure

- মাইক শুধু আপনি চাপ দিলেই চালু হয়; গোপন রেকর্ডিং কখনো নয়
- আপনার কথা ফোনের speech সার্ভিসে যায় (যেমন Google), সেটা ক্লাউড হতে পারে
- লেখা প্রশ্ন বেছে নেওয়া AI প্রোভাইডারে (Gemini/Groq/Z.AI) যায়
- লোকেশন শুধু আবহাওয়ার জন্য Open-Meteo-তে, তাও চাপ দিলে; NewsData.io কী খবরের অনুরোধের সঙ্গে ওই সার্ভিসে যায়

## 🛠 Build

GitHub Actions প্রতিটি push-এ unit test + lint চালিয়ে তারপর debug APK বিল্ড করে (`.github/workflows/build.yml`)।
লোকালে: Android Studio দিয়ে প্রজেক্ট খুলে Run করুন।

- Kotlin, minSdk 26, targetSdk 34
- কোনো থার্ড-পার্টি লাইব্রেরি নেই (শুধু Kotlin stdlib)

## 👤 Credit

**Made by Nayon Ahamed (NayonCodeX)**

- GitHub: https://github.com/NayonCodeX
- Facebook: https://www.facebook.com/NayonAhamedOfficial

## 📄 License

[MIT](LICENSE)
