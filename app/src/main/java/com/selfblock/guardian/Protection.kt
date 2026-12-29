package com.selfblock.guardian

import android.content.Context

/**
 * Protection state (5.4). Three separate things that used to be
 * tangled into "pin_hash exists":
 *  - PIN set: a PIN hash is stored. Set once, kept forever until
 *    changed through Change PIN. Turning protection off does NOT
 *    clear it, so re-setup never asks for a new PIN.
 *  - Armed: protection is currently on. 'Turn protection off'
 *    (correct PIN) only disarms -- a pause. Turning back on is
 *    one tap, no PIN, no re-setup. Guards (App info / Accessibility
 *    / Device Admin / overlay pages), keyword scanning and image
 *    scanning follow ARMED, not PIN existence, so while paused
 *    the user can freely toggle Accessibility/Admin/overlay.
 *  - Scanning preference (ImageScanning.KEY_IMAGE_SCAN_ENABLED):
 *    remembered across pause/accessibility off-on; scanning
 *    resumes by itself when armed + accessibility reconnects.
 * Migration: installs from before 5.4 have no armed flag; a stored
 * PIN means they were armed, so default armed = PIN exists.
 */
object Protection {
    const val KEY_ARMED = "protection_armed"

    /**
     * One-time gate for the Change PIN page (6.0): set only after
     * the current PIN or fingerprint verifies in the 'I know the
     * PIN' flow, consumed by ChangePinActivity on open. In-memory
     * only, so the page can never be entered directly/unverified.
     */
    @Volatile
    var changePinVerifiedOnce: Boolean = false

    fun hasPin(context: Context): Boolean =
        context.getSharedPreferences("guardian_prefs", Context.MODE_PRIVATE)
            .getString("pin_hash", null) != null

    fun isArmed(context: Context): Boolean {
        val prefs = context.getSharedPreferences("guardian_prefs", Context.MODE_PRIVATE)
        if (prefs.getString("pin_hash", null) == null) return false
        return prefs.getBoolean(KEY_ARMED, true)
    }

    fun setArmed(context: Context, armed: Boolean) {
        context.getSharedPreferences("guardian_prefs", Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ARMED, armed).apply()
    }
}
