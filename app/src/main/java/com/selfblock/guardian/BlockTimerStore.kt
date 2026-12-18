package com.selfblock.guardian

object BlockTimerStore {
    private const val KEY_MAP = "block_until_map"

    fun getBlockedUntil(prefs: android.content.SharedPreferences, pkg: String): Long {
        return getAllBlocked(prefs)[pkg] ?: 0L
    }

    fun setBlockedUntil(prefs: android.content.SharedPreferences, pkg: String, until: Long) {
        val map = getAllBlocked(prefs).toMutableMap()
        map[pkg] = until
        val now = System.currentTimeMillis()
        val cleaned = map.filter { it.value == Long.MAX_VALUE || it.value > now }
        val encoded = cleaned.entries.joinToString(";") { "${it.key}=${it.value}" }
        prefs.edit().putString(KEY_MAP, encoded).apply()
    }

    fun getAllBlocked(prefs: android.content.SharedPreferences): Map<String, Long> {
        val raw = prefs.getString(KEY_MAP, "") ?: ""
        val map = linkedMapOf<String, Long>()
        if (raw.isEmpty()) return map
        for (entry in raw.split(";")) {
            if (entry.isEmpty()) continue
            val parts = entry.split("=")
            if (parts.size == 2) {
                map[parts[0]] = parts[1].toLongOrNull() ?: 0L
            }
        }
        return map
    }
}