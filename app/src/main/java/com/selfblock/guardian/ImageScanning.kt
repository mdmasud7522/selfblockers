package com.selfblock.guardian

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import kotlin.math.abs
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
    private const val KEY_LOCK_X = "scan_lock_icon_x"
    private const val KEY_LOCK_Y = "scan_lock_icon_y"

    /** True only while the accessibility service is connected, the
     *  model is loaded and the screenshot loop is actually running. */
    @Volatile var isRunning = false
        private set

    /**
     * True while the lock icon is temporarily hidden because another
     * app is using the camera or a permission dialog is showing
     * (3.8). Some identity-verification flows refuse to open the
     * camera, or ignore taps, while any overlay is on screen
     * (obscured-touch protection), so the icon steps aside and comes
     * back at its saved position afterwards. Scanning itself is not
     * turned off by this; the service only pauses classification
     * while the camera is in use, for privacy.
     */
    @Volatile var iconSuppressed = false
        private set

    private val stateListeners = mutableSetOf<() -> Unit>()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var lockIndicator: ImageView? = null
    private var restoreIconRunnable: Runnable? = null

    // Accessibility-service context that hosts the lock icon (3.9).
    // TYPE_ACCESSIBILITY_OVERLAY windows may only be added by an
    // accessibility service; they are trusted overlays, so Chrome's
    // site-permission flow (which refuses to even ask while an
    // ordinary TYPE_APPLICATION_OVERLAY window exists: "Close any
    // bubbles or overlays from other apps") does not treat the icon
    // as an untrusted overlay. They also need no
    // SYSTEM_ALERT_WINDOW permission. If adding one ever fails we
    // fall back to the old application overlay.
    @Volatile private var overlayHost: Context? = null
    private var indicatorWindowType = 0
    private var indicatorWindowManager: WindowManager? = null

    fun registerOverlayHost(context: Context) {
        overlayHost = context
        mainHandler.post {
            if (!isRunning || iconSuppressed) return@post
            if (lockIndicator != null &&
                indicatorWindowType !=
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY) {
                // Icon is up as an untrusted overlay (shown before
                // the service connected): recreate it as a trusted
                // accessibility overlay.
                hideLockIndicator(context)
            }
            showLockIndicator(context)
        }
    }

    /**
     * Hide the icon immediately when [suppressed] becomes true;
     * restore it after a short debounce when it clears, so brief
     * camera open/close flicker does not make the icon blink.
     */
    fun setIconSuppressed(context: Context, suppressed: Boolean) {
        val app = context.applicationContext
        mainHandler.post {
            if (suppressed) {
                restoreIconRunnable?.let { mainHandler.removeCallbacks(it) }
                restoreIconRunnable = null
                if (!iconSuppressed) {
                    iconSuppressed = true
                    hideLockIndicator(app)
                }
            } else if (iconSuppressed && restoreIconRunnable == null) {
                val restore = Runnable {
                    restoreIconRunnable = null
                    iconSuppressed = false
                    if (isRunning) showLockIndicator(app)
                }
                restoreIconRunnable = restore
                mainHandler.postDelayed(restore, 500L)
            }
        }
    }

    fun addStateListener(listener: () -> Unit) {
        synchronized(stateListeners) { stateListeners.add(listener) }
    }

    fun removeStateListener(listener: () -> Unit) {
        synchronized(stateListeners) { stateListeners.remove(listener) }
    }

    fun setRunning(context: Context, value: Boolean) {
        // While suppressed (camera/permission dialog) the icon stays
        // hidden even though scanning is on; it returns on restore.
        if (value && !iconSuppressed) showLockIndicator(context)
        else if (!value) hideLockIndicator(context)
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

    // Small lock icon while scanning runs: the only visible sign now
    // that the capture notification is gone. Shown only when
    // Display-over-other-apps is granted. Draggable (3.7): press and
    // drag to move it anywhere, release and it stays there; the
    // position is saved and restored across scanning restarts and
    // reboots. A plain tap does nothing (no block/unlock action).
    private fun showLockIndicator(context: Context) {
        mainHandler.post {
            try {
                if (lockIndicator != null) return@post
                val app = context.applicationContext
                val host = overlayHost ?: context
                var wm = host.getSystemService(Context.WINDOW_SERVICE)
                    as WindowManager
                val density = app.resources.displayMetrics.density
                val size = (36 * density).toInt()
                val view = ImageView(app).apply {
                    setImageResource(android.R.drawable.ic_lock_idle_lock)
                    val pad = (8 * density).toInt()
                    setPadding(pad, pad, pad, pad)
                }
                val fallbackType =
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                    else @Suppress("DEPRECATION")
                        WindowManager.LayoutParams.TYPE_PHONE
                val metrics = app.resources.displayMetrics
                val prefs = app.getSharedPreferences("guardian_prefs", Context.MODE_PRIVATE)
                // Default: top-end corner, as before. Saved position
                // wins; clamped so rotation/resolution changes can
                // never leave it off-screen.
                val defaultX = metrics.widthPixels - size - (7 * density).toInt()
                val defaultY = (14 * density).toInt()
                fun clampX(v: Int) = v.coerceIn(0, maxOf(0, metrics.widthPixels - size))
                fun clampY(v: Int) = v.coerceIn(0, maxOf(0, metrics.heightPixels - size))
                fun makeParams(type: Int) = WindowManager.LayoutParams(
                    size, size, type,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.TOP or Gravity.START
                    x = clampX(prefs.getInt(KEY_LOCK_X, defaultX))
                    y = clampY(prefs.getInt(KEY_LOCK_Y, defaultY))
                }
                var params = makeParams(
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY)
                val touchSlop = (6 * density)
                var downRawX = 0f
                var downRawY = 0f
                var startX = 0
                var startY = 0
                var dragging = false
                view.setOnTouchListener { _, event ->
                    when (event.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            downRawX = event.rawX
                            downRawY = event.rawY
                            startX = params.x
                            startY = params.y
                            dragging = false
                            true
                        }
                        MotionEvent.ACTION_MOVE -> {
                            val dx = event.rawX - downRawX
                            val dy = event.rawY - downRawY
                            if (!dragging &&
                                (abs(dx) > touchSlop || abs(dy) > touchSlop)
                            ) dragging = true
                            if (dragging) {
                                params.x = clampX(startX + dx.toInt())
                                params.y = clampY(startY + dy.toInt())
                                try { wm.updateViewLayout(view, params) }
                                catch (_: Throwable) { }
                            }
                            true
                        }
                        MotionEvent.ACTION_UP,
                        MotionEvent.ACTION_CANCEL -> {
                            if (dragging) {
                                prefs.edit()
                                    .putInt(KEY_LOCK_X, params.x)
                                    .putInt(KEY_LOCK_Y, params.y)
                                    .apply()
                            }
                            dragging = false
                            true
                        }
                        else -> false
                    }
                }
                try {
                    wm.addView(view, params)
                    indicatorWindowType =
                        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
                } catch (_: Throwable) {
                    // Not an accessibility-service context (or OEM
                    // refusal): fall back to the ordinary overlay,
                    // which needs Display-over-other-apps.
                    if (!Settings.canDrawOverlays(context)) return@post
                    wm = app.getSystemService(Context.WINDOW_SERVICE)
                        as WindowManager
                    params = makeParams(fallbackType)
                    wm.addView(view, params)
                    indicatorWindowType = fallbackType
                }
                indicatorWindowManager = wm
                lockIndicator = view
            } catch (_: Throwable) { }
        }
    }

    private fun hideLockIndicator(context: Context) {
        mainHandler.post {
            try {
                val view = lockIndicator ?: return@post
                lockIndicator = null
                indicatorWindowType = 0
                val wm = indicatorWindowManager ?: context.applicationContext
                    .getSystemService(Context.WINDOW_SERVICE) as WindowManager
                indicatorWindowManager = null
                wm.removeView(view)
            } catch (_: Throwable) { }
        }
    }
}
