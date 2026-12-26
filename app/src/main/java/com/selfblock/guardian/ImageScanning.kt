package com.selfblock.guardian

import android.content.Context

/**
 * Image-scanning state (3.5, indicator changed in 4.0). Screencast /
 * MediaProjection is gone: frames come from
 * AccessibilityService.takeScreenshot() inside
 * BlockAccessibilityService, so there is no consent dialog, no cast
 * icon, and starting a screen recording no longer kills scanning.
 *
 * The visible sign that scanning runs is now a permanent lock icon
 * in the status bar (left, notification-icon area, like a speed
 * meter), posted as an ongoing low-importance notification by
 * NotificationHelper. The old floating lock overlay (draggable,
 * auto-hiding during camera/permission) is removed entirely:
 * nothing floats over other apps any more, so website camera /
 * identity-verification flows can no longer refuse for an overlay,
 * and no button can be covered. Trade-off the user accepted: the
 * notification shade shows one silent ongoing line while scanning
 * runs; it cannot be swiped away and disappears when scanning
 * stops (PIN 'Turn protection off').
 */
object ImageScanning {

    const val KEY_IMAGE_SCAN_ENABLED = "image_scan_enabled"
    const val KEY_SCAN_LAST_ERROR = "image_scan_last_error"
    const val KEY_SCAN_LAST_ERROR_AT = "image_scan_last_error_at"

    /** True only while the accessibility service is connected, the
     *  model is loaded and the screenshot loop is actually running. */
    @Volatile var isRunning = false
        private set

    private val stateListeners = mutableSetOf<() -> Unit>()

    fun addStateListener(listener: () -> Unit) {
        synchronized(stateListeners) { stateListeners.add(listener) }
    }

    fun removeStateListener(listener: () -> Unit) {
        synchronized(stateListeners) { stateListeners.remove(listener) }
    }

    fun setRunning(context: Context, value: Boolean) {
        // Status-bar lock icon follows the true running state.
        // Posted/cancelled even when the value is unchanged, so a
        // service restart or reboot re-posts it if it ever went
        // missing, and stopping always removes it.
        if (value) NotificationHelper.showScanningStatus(context)
        else NotificationHelper.cancelScanningStatus(context)
        if (isRunning == value) return
        isRunning = value
        val copy = synchronized(stateListeners) { stateListeners.toList() }
        for (l in copy) try { l() } catch (_: Throwable) { }
    }

    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences("guardian_prefs", Context.MODE_PRIVATE)
            .getBoolean(KEY_IMAGE_SCAN_ENABLED, true)

    fun recordError(context: Context, reason: String) {
        try {
            context.getSharedPreferences("guardian_prefs", Context.MODE_PRIVATE).edit()
                .putString(KEY_SCAN_LAST_ERROR, reason)
                .putLong(KEY_SCAN_LAST_ERROR_AT, System.currentTimeMillis())
                .apply()
        } catch (_: Throwable) { }
    }

    fun clearError(context: Context) {
        try {
            context.getSharedPreferences("guardian_prefs", Context.MODE_PRIVATE).edit()
                .remove(KEY_SCAN_LAST_ERROR).remove(KEY_SCAN_LAST_ERROR_AT).apply()
        } catch (_: Throwable) { }
    }
}
