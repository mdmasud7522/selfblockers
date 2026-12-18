package com.selfblock.guardian

import android.content.Context

object AppOpenLock {
    const val PREFS = "guardian_prefs"
    const val KEY_PIN_HASH = "applaunch_pin_hash"
    const val KEY_FINGERPRINT_ENABLED = "applaunch_fingerprint_enabled"

    @Volatile
    var verifiedThisSession: Boolean = false

    fun isConfigured(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getString(KEY_PIN_HASH, null) != null ||
            prefs.getBoolean(KEY_FINGERPRINT_ENABLED, false)
    }

    fun resetSession() {
        verifiedThisSession = false
    }

    fun markVerified() {
        verifiedThisSession = true
    }
}