package com.selfblock.guardian

object CustomBlocklist {

    private const val KEY_WORDS = "custom_blocked_words"
    private const val KEY_DOMAINS = "custom_blocked_domains"

    fun getWords(prefs: android.content.SharedPreferences): Set<String> =
        prefs.getStringSet(KEY_WORDS, emptySet()) ?: emptySet()

    fun getDomains(prefs: android.content.SharedPreferences): Set<String> =
        prefs.getStringSet(KEY_DOMAINS, emptySet()) ?: emptySet()

    fun isAlreadyBlocked(prefs: android.content.SharedPreferences, entry: String): Boolean {
        val lower = entry.trim().lowercase()
        if (lower.isEmpty()) return false
        if (KeywordBlocklist.KEYWORDS.any { it.lowercase() == lower }) return true
        if (KeywordBlocklist.DOMAINS.any { it.lowercase() == lower }) return true
        if (getWords(prefs).any { it == lower }) return true
        if (getDomains(prefs).any { it == lower }) return true
        return false
    }

    fun addEntry(prefs: android.content.SharedPreferences, entry: String) {
        val trimmed = entry.trim().lowercase()
        if (trimmed.isEmpty()) return
        val isDomain = trimmed.contains(".") && !trimmed.contains(" ")
        if (isDomain) {
            val set = getDomains(prefs).toMutableSet()
            set.add(trimmed)
            prefs.edit().putStringSet(KEY_DOMAINS, set).apply()
        } else {
            val set = getWords(prefs).toMutableSet()
            set.add(trimmed)
            prefs.edit().putStringSet(KEY_WORDS, set).apply()
        }
    }

    fun removeEntry(prefs: android.content.SharedPreferences, entry: String) {
        val lower = entry.trim().lowercase()
        val words = getWords(prefs).toMutableSet()
        if (words.remove(lower)) {
            prefs.edit().putStringSet(KEY_WORDS, words).apply()
            return
        }
        val domains = getDomains(prefs).toMutableSet()
        if (domains.remove(lower)) {
            prefs.edit().putStringSet(KEY_DOMAINS, domains).apply()
        }
    }

    fun containsBlocked(prefs: android.content.SharedPreferences, raw: String?): Boolean {
        if (raw.isNullOrBlank()) return false
        val text = KeywordBlocklist.normalize(raw)
        if (getDomains(prefs).any { text.contains(KeywordBlocklist.normalize(it)) }) return true
        if (getWords(prefs).any { text.contains(KeywordBlocklist.normalize(it)) }) return true
        return false
    }

    fun allEntries(prefs: android.content.SharedPreferences): List<String> =
        (getWords(prefs) + getDomains(prefs)).sorted()
}