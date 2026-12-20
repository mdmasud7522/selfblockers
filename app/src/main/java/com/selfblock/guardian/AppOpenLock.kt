package com.selfblock.guardian

import android.content.Context

object AppOpenLock {
    const val PREFS = "guardian_prefs"
    const val KEY_PIN_HASH = "applaunch_pin_hash"
    const val KEY_FINGERPRINT_ENABLED = "applaunch_fingerprint_enabled"

    @Volatile
    var verifiedThisSession: Boolean = false

    @Volatile
    var backgroundedAt: Long = 0L

    /** True if still verified; re-locks only after >60s in background. */
    fun isVerifiedNow(): Boolean {
        if (!verifiedThisSession) return false
        if (backgroundedAt != 0L && System.currentTimeMillis() - backgroundedAt > 60_000L) {
            verifiedThisSession = false
            return false
        }
        return true
    }

    fun isConfigured(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getString(KEY_PIN_HASH, null) != null ||
            prefs.getBoolean(KEY_FINGERPRINT_ENABLED, false)
    }

    fun resetSession() {
        verifiedThisSession = false
        backgroundedAt = 0L
    }

    /** Screen off always re-locks, however brief. */
    fun onScreenOff() {
        verifiedThisSession = false
        backgroundedAt = 0L
    }

    fun onBackgrounded() {
        if (backgroundedAt == 0L) {
            backgroundedAt = System.currentTimeMillis()
        }
    }

    fun markVerified() {
        verifiedThisSession = true
        backgroundedAt = 0L
    }
}