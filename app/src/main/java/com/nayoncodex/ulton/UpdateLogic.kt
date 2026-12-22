package com.nayoncodex.ulton

/** Pure update-check logic (unit-tested). version.json lives in the repo root. */
data class UpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val notes: String
)

object UpdateLogic {
    const val VERSION_URL =
        "https://raw.githubusercontent.com/NayonCodeX/ulton/main/version.json"

    private fun stringField(json: String, key: String): String {
        val m = Regex("\"$key\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").find(json) ?: return ""
        return m.groupValues[1]
            .replace("\\n", "\n")
            .replace("\\\"", "\"")
            .replace("\\\\", "\\")
            .trim()
    }

    /** Parse version.json; null if malformed or the APK link is not https. */
    fun parse(json: String): UpdateInfo? {
        val code = Regex("\"versionCode\"\\s*:\\s*(\\d+)").find(json)
            ?.groupValues?.get(1)?.toIntOrNull() ?: return null
        val name = stringField(json, "versionName")
        val apk = stringField(json, "apkUrl")
        val notes = stringField(json, "notes")
        if (code <= 0 || name.isEmpty()) return null
        if (apk.isNotEmpty() && !apk.startsWith("https://")) return null
        return UpdateInfo(code, name, apk, notes)
    }

    fun isNewer(remote: UpdateInfo, currentVersionCode: Int): Boolean =
        remote.versionCode > currentVersionCode
}
