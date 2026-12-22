package com.nayoncodex.ulton

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandParserTest {

    @Test fun openKnownApps() {
        assertEquals(UltonCommand.OpenApp("facebook", "facebook"), CommandParser.parse("Facebook খোলো"))
        assertEquals(UltonCommand.OpenApp("facebook", "ফেসবুক"), CommandParser.parse("ফেসবুক খুলো"))
        assertEquals(UltonCommand.OpenApp("youtube", "youtube"), CommandParser.parse("open YouTube"))
        assertEquals(UltonCommand.OpenApp("whatsapp", "whatsapp"), CommandParser.parse("whatsapp"))
        assertEquals(UltonCommand.OpenApp("camera", "ক্যামেরা"), CommandParser.parse("ক্যামেরা খোলো"))
        assertEquals(UltonCommand.OpenApp("playstore", "play store"), CommandParser.parse("play store খোলো"))
    }

    @Test fun openGenericApp() {
        assertEquals(UltonCommand.OpenAppByName("daraz"), CommandParser.parse("daraz খোলো"))
        assertEquals(UltonCommand.OpenAppByName("bkash"), CommandParser.parse("open bkash"))
    }

    @Test fun torchVolumeBrightness() {
        assertEquals(UltonCommand.Torch(true), CommandParser.parse("টর্চ জ্বালাও"))
        assertEquals(UltonCommand.Torch(false), CommandParser.parse("torch off করো"))
        assertEquals(UltonCommand.Volume("up"), CommandParser.parse("ভলিউম বাড়াও"))
        assertEquals(UltonCommand.Volume("down"), CommandParser.parse("volume down"))
        assertEquals(UltonCommand.Volume("mute"), CommandParser.parse("মিউট"))
        assertEquals(UltonCommand.Brightness(true), CommandParser.parse("ব্রাইটনেস বাড়াও"))
        assertEquals(UltonCommand.Brightness(false), CommandParser.parse("brightness down"))
    }

    @Test fun wifiBluetooth() {
        assertEquals(UltonCommand.WifiSettings, CommandParser.parse("WiFi সেটিংস খোলো"))
        assertEquals(UltonCommand.BluetoothSettings, CommandParser.parse("ব্লুটুথ চালু করো"))
    }

    @Test fun alarmTimer() {
        assertEquals(
            UltonCommand.Alarm(7, 30, "Ulton অ্যালার্ম"),
            CommandParser.parse("alarm 7:30")
        )
        assertEquals(
            UltonCommand.Alarm(7, 0, "Ulton অ্যালার্ম"),
            CommandParser.parse("সকাল ৭টায় অ্যালার্ম দাও")
        )
        assertEquals(
            UltonCommand.Alarm(17, 0, "Ulton অ্যালার্ম"),
            CommandParser.parse("বিকাল ৫টায় অ্যালার্ম দাও")
        )
        assertEquals(
            UltonCommand.Timer(300, "Ulton টাইমার"),
            CommandParser.parse("৫ মিনিটের টাইমার")
        )
        assertEquals(
            UltonCommand.Timer(30, "Ulton টাইমার"),
            CommandParser.parse("timer 30 seconds")
        )
    }

    @Test fun callSms() {
        assertEquals(
            UltonCommand.Call("01712345678"),
            CommandParser.parse("01712345678 কল করো")
        )
        assertEquals(
            UltonCommand.Call("01712345678"),
            CommandParser.parse("call 01712345678")
        )
        val sms = CommandParser.parse("01712345678 নম্বরে মেসেজ পাঠাও আমি আসছি")
        assertTrue(sms is UltonCommand.Sms)
        sms as UltonCommand.Sms
        assertEquals("01712345678", sms.number)
        assertTrue(sms.body.contains("আসছি"))
    }

    @Test fun searchUrlLocal() {
        assertEquals(UltonCommand.WebSearch("ঢাকার আবহাওয়া"), CommandParser.parse("ঢাকার আবহাওয়া খুঁজো"))
        assertEquals(UltonCommand.WebSearch("ulton app"), CommandParser.parse("search ulton app"))
        assertEquals(
            UltonCommand.OpenUrl("https://example.com"),
            CommandParser.parse("www.example.com খোলো")
        )
        assertEquals(UltonCommand.Battery, CommandParser.parse("ব্যাটারি কত"))
        assertEquals(UltonCommand.TimeNow, CommandParser.parse("কয়টা বাজে"))
        assertEquals(UltonCommand.DateToday, CommandParser.parse("আজ কত তারিখ"))
        assertEquals(UltonCommand.ScreenshotUnsupported, CommandParser.parse("screenshot নাও"))
    }

    @Test fun designCommands() {
        assertEquals(UltonCommand.DesignCycle, CommandParser.parse("ডিজাইন বদলাও"))
        assertEquals(UltonCommand.DesignCycle, CommandParser.parse("change design"))
        assertEquals(UltonCommand.DesignPreset(1), CommandParser.parse("নিয়ন লুক"))
        assertEquals(UltonCommand.DesignPreset(2), CommandParser.parse("মিনিমাল করো"))
        assertEquals(UltonCommand.DesignPreset(3), CommandParser.parse("cyber mode"))
        assertEquals(UltonCommand.DesignPreset(4), CommandParser.parse("sunset look"))
        assertEquals(UltonCommand.DesignPreset(0), CommandParser.parse("ক্লাসিক লুক"))
        assertEquals(UltonCommand.AccentColor(3, "লাল"), CommandParser.parse("রঙ লাল করো"))
        assertEquals(UltonCommand.AccentColor(7, "নীল"), CommandParser.parse("রং নীল করো"))
        assertEquals(UltonCommand.AccentColor(2, "সবুজ"), CommandParser.parse("থিম সবুজ করো"))
    }

    @Test fun questionsFallThroughToAi() {
        assertNull(CommandParser.parse("আজকের খবর কি"))
        assertNull(CommandParser.parse("একটা গল্প বলো"))
        assertNull(CommandParser.parse("আলো কি জিনিস"))
        assertNull(CommandParser.parse("তুমি কেমন আছো"))
        assertNull(CommandParser.parse(""))
    }
}
