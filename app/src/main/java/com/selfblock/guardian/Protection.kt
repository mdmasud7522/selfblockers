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
    const val KEY_LAST_SEEN_VERSION = "last_seen_version_code"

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

    /**
     * 7.0: after an update install, a phone left disarmed with
     * scanning remembered ON showed "scanning: on" + status icon
     * while nothing actually scanned. If scanning was on, a PIN
     * is set and Accessibility is ready, re-arm automatically
     * once for the new version -- no hunting for the resume
     * button. An intentional pause in the SAME version is not
     * undone: this only fires when the version code increased.
     */
    fun reconcileAfterUpdate(context: Context, currentVersion: Long) {
        val prefs = context.getSharedPreferences("guardian_prefs", Context.MODE_PRIVATE)
        val last = prefs.getLong(KEY_LAST_SEEN_VERSION, 0L)
        if (last == currentVersion) return
        val ready = hasPin(context) && ImageScanning.isEnabled(context) &&
            NotificationHelper.isAccessibilityEnabled(context)
        if (last != 0L && last < currentVersion && ready) {
            setArmed(context, true)
        }
        // Only record the version once reconciled (or when there
        // is nothing to resume), so enabling Accessibility later
        // still gets the one-time resume.
        if (ready || !hasPin(context) || !ImageScanning.isEnabled(context)) {
            prefs.edit().putLong(KEY_LAST_SEEN_VERSION, currentVersion).apply()
        }
    }

    fun setArmed(context: Context, armed: Boolean) {
        context.getSharedPreferences("guardian_prefs", Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ARMED, armed).apply()
    }
}
