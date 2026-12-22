package com.nayoncodex.ulton

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateLogicTest {

    @Test fun parseFull() {
        val info = UpdateLogic.parse(
            """{"versionCode":5,"versionName":"1.3.0","apkUrl":"https://github.com/NayonCodeX/ulton/releases/download/v1.3.0/ulton-v1.3.0.apk","notes":"নতুন ফিচার"}"""
        )
        assertEquals(5, info?.versionCode)
        assertEquals("1.3.0", info?.versionName)
        assertTrue(info?.apkUrl?.startsWith("https://") == true)
        assertEquals("নতুন ফিচার", info?.notes)
    }

    @Test fun parseMinimal() {
        val info = UpdateLogic.parse("""{"versionCode":4,"versionName":"1.2.0"}""")
        assertEquals(4, info?.versionCode)
        assertEquals("", info?.apkUrl)
    }

    @Test fun parseRejectsBad() {
        assertNull(UpdateLogic.parse("not json"))
        assertNull(UpdateLogic.parse("""{"versionName":"1.2.0"}"""))
        assertNull(UpdateLogic.parse("""{"versionCode":0,"versionName":"1.2.0"}"""))
        assertNull(
            UpdateLogic.parse(
                """{"versionCode":9,"versionName":"9.0","apkUrl":"http://evil.example/x.apk"}"""
            )
        )
    }

    @Test fun newerCompare() {
        val info = UpdateInfo(5, "1.3.0", "https://example.com/a.apk", "")
        assertTrue(UpdateLogic.isNewer(info, 4))
        assertFalse(UpdateLogic.isNewer(info, 5))
        assertFalse(UpdateLogic.isNewer(info, 6))
    }
}
