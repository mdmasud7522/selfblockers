package com.selfblock.guardian

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.ImageView

/**
 * Image-scanning state (3.5). Screencast / MediaProjection is gone:
 * frames now come from AccessibilityService.takeScreenshot() inside
 * BlockAccessibilityService, so there is no consent dialog, no cast
 * icon, no foreground capture notification, and starting a screen
 * recording no longer kills scanning. This object only holds the
 * shared on/off state, the tile listeners, and the small corner lock
 * indicator the user asked to keep as the only visible sign.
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
    private val mainHandler = Handler(Looper.getMainLooper())
    private var lockIndicator: ImageView? = null

    fun addStateListener(listener: () -> Unit) {
        synchronized(stateListeners) { stateListeners.add(listener) }
    }

    fun removeStateListener(listener: () -> Unit) {
        synchronized(stateListeners) { stateListeners.remove(listener) }
    }

    fun setRunning(context: Context, value: Boolean) {
        if (value) showLockIndicator(context) else hideLockIndicator(context)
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

    // Small lock icon in the top corner while scanning runs: the only
    // visible sign now that the capture notification is gone. Shown
    // only when Display-over-other-apps is granted; not touchable, so
    // it never blocks taps underneath.
    private fun showLockIndicator(context: Context) {
        mainHandler.post {
            try {
                if (lockIndicator != null) return@post
                if (!Settings.canDrawOverlays(context)) return@post
                val app = context.applicationContext
                val wm = app.getSystemService(Context.WINDOW_SERVICE) as WindowManager
                val size = (28 * app.resources.displayMetrics.density).toInt()
                val view = ImageView(app).apply {
                    setImageResource(android.R.drawable.ic_lock_idle_lock)
                    setPadding(size / 5, size / 5, size / 5, size / 5)
                }
                val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                else @Suppress("DEPRECATION")
                    WindowManager.LayoutParams.TYPE_PHONE
                val params = WindowManager.LayoutParams(
                    size, size, type,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.TOP or Gravity.END
                    x = size / 4
                    y = size / 2
                }
                wm.addView(view, params)
                lockIndicator = view
            } catch (_: Throwable) { }
        }
    }

    private fun hideLockIndicator(context: Context) {
        mainHandler.post {
            try {
                val view = lockIndicator ?: return@post
                lockIndicator = null
                val wm = context.applicationContext
                    .getSystemService(Context.WINDOW_SERVICE) as WindowManager
                wm.removeView(view)
            } catch (_: Throwable) { }
        }
    }
}
