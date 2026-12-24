package com.selfblock.guardian

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.Bitmap
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.util.DisplayMetrics
import android.widget.Toast
import androidx.core.app.NotificationCompat

/**
 * Image scanning foreground service.
 *
 * Start order matters (2.0 fix): onCreate does NO heavy work and
 * onStartCommand calls startForeground() immediately. Previously the
 * NSFW model was loaded in onCreate on the main thread, so on slower
 * phones startForeground() came too late, Android killed the service
 * before it ever ran, and the user saw neither an ON toast nor a
 * failure toast — the dot just stayed red. Now projection + virtual
 * display are established first, the tile turns green, and the model
 * loads afterwards on the capture thread. Every failure path catches
 * Throwable, shows a toast, and records the reason in prefs so
 * MainActivity can surface it even if the toast is suppressed.
 */
class ScreenCaptureService : Service() {

    companion object {
        const val KEY_IMAGE_SCAN_ENABLED = "image_scan_enabled"
        const val KEY_SCAN_LAST_ERROR = "image_scan_last_error"
        const val KEY_SCAN_LAST_ERROR_AT = "image_scan_last_error_at"
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_RESULT_DATA = "result_data"
        // New channel id (v2.2): the old "guardian_capture" channel was
        // already created on the phone, and Android keeps a channel's
        // original settings, so the minimized settings below need a
        // fresh channel to actually take effect on upgrade.
        private const val NOTIF_CHANNEL = "guardian_capture_min"
        private const val NOTIF_ID = 42
        private const val CAPTURE_INTERVAL_MS = 2000L
        @Volatile var isRunning = false
            private set

        private val stateListeners = mutableSetOf<() -> Unit>()

        fun addStateListener(listener: () -> Unit) {
            synchronized(stateListeners) { stateListeners.add(listener) }
        }

        fun removeStateListener(listener: () -> Unit) {
            synchronized(stateListeners) { stateListeners.remove(listener) }
        }

        private fun setRunning(value: Boolean) {
            if (isRunning == value) return
            isRunning = value
            val copy = synchronized(stateListeners) { stateListeners.toList() }
            for (l in copy) try { l() } catch (_: Throwable) { }
        }
    }

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    @Volatile private var classifier: NsfwClassifier? = null
    @Volatile private var modelLoading = false
    private var handlerThread: HandlerThread? = null
    private var handler: Handler? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // 1) Foreground FIRST, before anything that can block or fail.
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIF_ID, buildNotification(),
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
            } else {
                startForeground(NOTIF_ID, buildNotification())
            }
        } catch (t: Throwable) {
            failStart("foreground", t)
            return START_NOT_STICKY
        }

        val prefs = getSharedPreferences("guardian_prefs", MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_IMAGE_SCAN_ENABLED, true)) {
            setRunning(false)
            stopSelf()
            return START_NOT_STICKY
        }
        if (mediaProjection != null && virtualDisplay != null) {
            setRunning(true)
            NotificationHelper.cancelScanningWarning(this)
            return START_STICKY
        }

        // NOTE: Activity.RESULT_OK is -1, so -1 must never be used as
        // the "missing" sentinel here -- that was the 2.0 bug: a
        // successful consent (resultCode=-1) was read as "no consent
        // data" and scanning failed every time. Use hasExtra instead.
        val hasConsent = intent?.hasExtra(EXTRA_RESULT_CODE) == true &&
            intent.hasExtra(EXTRA_RESULT_DATA)
        if (!hasConsent) {
            // A start without consent (null-intent START_STICKY
            // restart, or any stray start) must not kill a running
            // capture, save a failure, or show a scary toast.
            // Running case already returned above; here just stop
            // quietly with the dot truthfully red.
            android.util.Log.w("ScreenCapture", "start without consent ignored")
            setRunning(false)
            stopSelf()
            return START_NOT_STICKY
        }
        val resultCode = intent!!.getIntExtra(EXTRA_RESULT_CODE, 0)
        @Suppress("DEPRECATION")
        val resultData = intent.getParcelableExtra<Intent>(EXTRA_RESULT_DATA)
        if (resultData == null) {
            failStart("consent", IllegalStateException("Consent data was empty"))
            return START_NOT_STICKY
        }

        // 2) Projection + virtual display (fast, no model yet).
        try {
            val thread = HandlerThread("guardian-capture").apply { start() }
            handlerThread = thread
            val h = Handler(thread.looper)
            handler = h
            val projectionManager =
                getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val projection = projectionManager.getMediaProjection(resultCode, resultData)
                ?: throw IllegalStateException("MediaProjection unavailable")
            mediaProjection = projection
            projection.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    android.util.Log.w("ScreenCapture", "projection stopped by system")
                    setRunning(false)
                    stopSelf()
                }
            }, h)
            startCapture(h)
            if (virtualDisplay == null) {
                throw IllegalStateException("VirtualDisplay creation failed")
            }
        } catch (t: Throwable) {
            failStart("capture", t)
            return START_NOT_STICKY
        }

        // 3) Capture is live: green dot + clear warning right away.
        prefs.edit().remove(KEY_SCAN_LAST_ERROR).remove(KEY_SCAN_LAST_ERROR_AT).apply()
        setRunning(true)
        NotificationHelper.cancelScanningWarning(this)
        toast("Image scanning is ON.")

        // 4) Model loads on the capture thread; frames are skipped
        // until it is ready. A load failure is reported, not silent.
        loadModelAsync()
        handler?.postDelayed(captureLoop, CAPTURE_INTERVAL_MS)
        return START_STICKY
    }

    private fun loadModelAsync() {
        if (classifier != null || modelLoading) return
        modelLoading = true
        handler?.post {
            try {
                val c = NsfwClassifier(applicationContext)
                if (c.isReady()) {
                    classifier = c
                    android.util.Log.i("ScreenCapture", "model ready")
                } else {
                    val reason = c.loadError ?: "unknown"
                    recordError("model: $reason")
                    toast("Image scanning model could not load ($reason). Tap Start scanning again.")
                    setRunning(false)
                    mainHandler.post {
                        NotificationHelper.checkPermissionWarnings(this)
                        stopSelf()
                    }
                }
            } catch (t: Throwable) {
                recordError("model: ${t.javaClass.simpleName}: ${t.message}")
                toast("Image scanning model could not load (${t.javaClass.simpleName}: ${t.message}).")
                setRunning(false)
                mainHandler.post {
                    NotificationHelper.checkPermissionWarnings(this)
                    stopSelf()
                }
            } finally {
                modelLoading = false
            }
        }
    }

    private fun failStart(stage: String, t: Throwable) {
        val reason = "$stage: ${t.javaClass.simpleName}: ${t.message}"
        android.util.Log.w("ScreenCapture", "start failed: $reason")
        recordError(reason)
        toast("Image scanning could not start ($reason). Tap Start scanning again.")
        setRunning(false)
        cleanupCapture()
        try { NotificationHelper.checkPermissionWarnings(this) } catch (_: Throwable) { }
        stopSelf()
    }

    private fun recordError(reason: String) {
        try {
            getSharedPreferences("guardian_prefs", MODE_PRIVATE).edit()
                .putString(KEY_SCAN_LAST_ERROR, reason)
                .putLong(KEY_SCAN_LAST_ERROR_AT, System.currentTimeMillis())
                .apply()
        } catch (_: Throwable) { }
    }

    private fun toast(message: String) {
        mainHandler.post {
            try { Toast.makeText(this, message, Toast.LENGTH_LONG).show() }
            catch (_: Throwable) { }
        }
    }

    private fun startCapture(h: Handler) {
        val metrics = DisplayMetrics()
        val wm = getSystemService(WINDOW_SERVICE) as android.view.WindowManager
        @Suppress("DEPRECATION")
        wm.defaultDisplay.getRealMetrics(metrics)
        // Half resolution is plenty for a 224x224 model and much
        // lighter on the GPU/compositor than full size.
        val width = (metrics.widthPixels / 2).coerceAtLeast(224)
        val height = (metrics.heightPixels / 2).coerceAtLeast(224)
        val density = metrics.densityDpi

        val reader = ImageReader.newInstance(
            width, height, android.graphics.PixelFormat.RGBA_8888, 2)
        imageReader = reader
        virtualDisplay = mediaProjection?.createVirtualDisplay(
            "guardian-capture", width, height, density,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface, null, h
        )
    }

    private val captureLoop = object : Runnable {
        override fun run() {
            try {
                captureFrameAndClassify()
            } catch (t: Throwable) {
                android.util.Log.w("ScreenCapture", "frame skipped: ${t.message}")
            }
            if (mediaProjection != null) {
                handler?.postDelayed(this, CAPTURE_INTERVAL_MS)
            }
        }
    }

    private fun captureFrameAndClassify() {
        val prefs = getSharedPreferences("guardian_prefs", MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_IMAGE_SCAN_ENABLED, true)) {
            mainHandler.post { stopSelf() }
            return
        }
        val model = classifier ?: run {
            // Model still loading: drain so the reader never stalls.
            try { imageReader?.acquireLatestImage()?.close() } catch (_: Throwable) { }
            return
        }
        // Never scan banking/crypto/excluded apps, our own app,
        // SystemUI or Settings: drain and discard unclassified.
        val fg = prefs.getString("foreground_package", "") ?: ""
        if (fg == packageName || fg == "com.android.systemui" ||
            fg in ExcludedApps.SETTINGS_PACKAGES ||
            (fg.isNotEmpty() && ExcludedApps.isScanExcluded(this, fg))) {
            try { imageReader?.acquireLatestImage()?.close() } catch (_: Throwable) { }
            return
        }
        val image = imageReader?.acquireLatestImage() ?: return
        try {
            val bitmap = imageToBitmap(image)
            val score = try { model.classify(bitmap) } finally { bitmap.recycle() }
            if (score != null && score >= NsfwClassifier.BLOCK_THRESHOLD) {
                val blockIntent = Intent(this, BlockOverlayActivity::class.java)
                blockIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(blockIntent)
            }
        } finally {
            image.close()
        }
    }

    private fun imageToBitmap(image: android.media.Image): Bitmap {
        val plane = image.planes[0]
        val buffer = plane.buffer
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        val rowPadding = (rowStride - pixelStride * image.width).coerceAtLeast(0)
        val bitmap = Bitmap.createBitmap(
            image.width + rowPadding / pixelStride, image.height, Bitmap.Config.ARGB_8888
        )
        bitmap.copyPixelsFromBuffer(buffer)
        return bitmap
    }

    private fun buildNotification(): Notification {
        // Android requires a visible notification while screen capture
        // (MediaProjection foreground service) runs; it cannot be
        // removed entirely. Keep it as small as possible: a lock icon
        // in the status bar, one short word, no sound/vibration/badge,
        // no heads-up. IMPORTANCE_LOW (not MIN) so the lock icon
        // stays visible in the status-bar corner on Android 11;
        // IMPORTANCE_MIN would hide the icon altogether.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                NOTIF_CHANNEL, "Guardian", NotificationManager.IMPORTANCE_LOW
            ).apply {
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
                enableLights(false)
                lockscreenVisibility = Notification.VISIBILITY_SECRET
            }
            val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
            // Clean up the pre-2.2 channel so it does not linger in
            // system notification settings.
            try { manager.deleteNotificationChannel("guardian_capture") } catch (_: Throwable) { }
        }
        return NotificationCompat.Builder(this, NOTIF_CHANNEL)
            .setContentTitle("Guardian")
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setSilent(true)
            .setShowWhen(false)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .build()
    }

    private fun cleanupCapture() {
        try { handler?.removeCallbacksAndMessages(null) } catch (_: Throwable) { }
        try { virtualDisplay?.release() } catch (_: Throwable) { }
        virtualDisplay = null
        try { mediaProjection?.stop() } catch (_: Throwable) { }
        mediaProjection = null
        try { imageReader?.close() } catch (_: Throwable) { }
        imageReader = null
        try { handlerThread?.quitSafely() } catch (_: Throwable) { }
        handlerThread = null
        handler = null
    }

    override fun onDestroy() {
        setRunning(false)
        cleanupCapture()
        try { NotificationHelper.checkPermissionWarnings(this) } catch (_: Throwable) { }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
