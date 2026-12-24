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
import android.util.DisplayMetrics
import androidx.core.app.NotificationCompat

class ScreenCaptureService : Service() {

    companion object {
        // Persisted on/off choice for image scanning (MainActivity tile).
        // Default true = previous behaviour (tap Start scanning to begin);
        // false stops/blocks capture until the user turns it back on.
        const val KEY_IMAGE_SCAN_ENABLED = "image_scan_enabled"
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_RESULT_DATA = "result_data"
        private const val NOTIF_CHANNEL = "guardian_capture"
        private const val NOTIF_ID = 42
        private const val CAPTURE_INTERVAL_MS = 2000L
        @Volatile var isRunning = false
            private set

        // Tile/notification state observers (1.6): MainActivity
        // registers while resumed so the dot turns green the moment
        // the service truly starts, not on a guessed delay.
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
            for (l in copy) try { l() } catch (_: Exception) { }
        }
    }

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private lateinit var classifier: NsfwClassifier
    private val handlerThread = HandlerThread("guardian-capture").apply { start() }
    private val handler = Handler(handlerThread.looper)

    override fun onCreate() {
        super.onCreate()
        classifier = NsfwClassifier(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // startForeground first: a foreground-service start must call it
        // promptly even when we are about to stop again (toggle is off).
        // Specify the mediaProjection type explicitly (required on
        // Android 14 for this FGS type; omitting it can make the start
        // fail silently from the user's point of view).
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIF_ID, buildNotification(),
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(NOTIF_ID, buildNotification())
        }
        if (!getSharedPreferences("guardian_prefs", MODE_PRIVATE)
                .getBoolean(KEY_IMAGE_SCAN_ENABLED, true)) {
            setRunning(false)
            stopSelf()
            return START_NOT_STICKY
        }
        if (!classifier.isReady()) {
            // Model failed to load: say why instead of silently
            // stopping, so the failure is visible on the phone.
            android.widget.Toast.makeText(
                this,
                "Image scanning model could not load. ${classifier.loadError ?: ""}",
                android.widget.Toast.LENGTH_LONG).show()
            setRunning(false)
            NotificationHelper.checkPermissionWarnings(this)
            stopSelf()
            return START_NOT_STICKY
        }
        if (mediaProjection != null) {
            // Already capturing: state is ON, tell observers/warnings.
            setRunning(true)
            NotificationHelper.checkPermissionWarnings(this)
            return START_STICKY
        }

        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, -1) ?: -1
        val resultData = intent?.getParcelableExtra<Intent>(EXTRA_RESULT_DATA)
        if (resultCode == -1 || resultData == null) {
            setRunning(false)
            stopSelf()
            return START_NOT_STICKY
        }

        try {
            val projectionManager =
                getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val projection = projectionManager.getMediaProjection(resultCode, resultData)
                ?: throw IllegalStateException("MediaProjection unavailable")
            mediaProjection = projection
            projection.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() { stopSelf() }
            }, handler)
            startCapture()
            if (virtualDisplay == null) {
                throw IllegalStateException("VirtualDisplay creation failed")
            }
        } catch (e: Exception) {
            // Startup failed part-way: dot must stay red, warning stays,
            // and the user is told instead of a silent no-start.
            android.util.Log.w("ScreenCapture", "start failed: ${e.message}")
            android.widget.Toast.makeText(
                this,
                "Image scanning could not start (${e.javaClass.simpleName}: ${e.message}). Tap Start scanning again.",
                android.widget.Toast.LENGTH_LONG).show()
            setRunning(false)
            try { mediaProjection?.stop() } catch (_: Exception) { }
            mediaProjection = null
            NotificationHelper.checkPermissionWarnings(this)
            stopSelf()
            return START_NOT_STICKY
        }
        // Only now is scanning really running: notify the tile (green
        // dot) and cancel the "scanning not running" warning at once.
        setRunning(true)
        NotificationHelper.cancelScanningWarning(this)
        NotificationHelper.checkPermissionWarnings(this)
        android.widget.Toast.makeText(
            this, "Image scanning is ON.", android.widget.Toast.LENGTH_SHORT
        ).show()
        return START_STICKY
    }

    private fun startCapture() {
        val metrics = DisplayMetrics()
        val wm = getSystemService(WINDOW_SERVICE) as android.view.WindowManager
        @Suppress("DEPRECATION")
        wm.defaultDisplay.getRealMetrics(metrics)
        val width = metrics.widthPixels / 2
        val height = metrics.heightPixels / 2
        val density = metrics.densityDpi

        imageReader = ImageReader.newInstance(width, height, android.graphics.PixelFormat.RGBA_8888, 2)
        virtualDisplay = mediaProjection?.createVirtualDisplay(
            "guardian-capture", width, height, density,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            imageReader?.surface, null, handler
        )

        handler.post(captureLoop)
    }

    private val captureLoop = object : Runnable {
        override fun run() {
            // An uncaught exception here kills the whole app process
            // (and scanning with it) on some OEM builds, so a bad
            // frame must only skip that frame.
            try {
                captureFrameAndClassify()
            } catch (e: Exception) {
                android.util.Log.w("ScreenCapture", "frame skipped: ${e.message}")
            }
            if (isRunning || mediaProjection != null) {
                handler.postDelayed(this, CAPTURE_INTERVAL_MS)
            }
        }
    }

    private fun captureFrameAndClassify() {
        // Honour the off switch even if stopService raced this frame.
        if (!getSharedPreferences("guardian_prefs", MODE_PRIVATE)
                .getBoolean(KEY_IMAGE_SCAN_ENABLED, true)) {
            stopSelf()
            return
        }
        // Never scan banking/crypto/excluded apps (foreground tracked by
        // the accessibility service); frames are classified locally only.
        val fg = getSharedPreferences("guardian_prefs", MODE_PRIVATE)
            .getString("foreground_package", "") ?: ""
        // NO scanning at all while banking/financial/crypto (or our own
        // app / SystemUI / Settings) is foreground. Drain and discard
        // the frame without classifying it, so a banking frame can
        // never be scored after switching away; scanning resumes by
        // itself on the next frame in a normal app.
        if (fg == packageName || fg == "com.android.systemui" ||
            fg in ExcludedApps.SETTINGS_PACKAGES ||
            (fg.isNotEmpty() && ExcludedApps.isScanExcluded(this, fg))) {
            try { imageReader?.acquireLatestImage()?.close() } catch (_: Exception) { }
            return
        }
        val image = imageReader?.acquireLatestImage() ?: return
        try {
            val bitmap = imageToBitmap(image)
            val score = try { classifier.classify(bitmap) } finally { bitmap.recycle() }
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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                NOTIF_CHANNEL, "Guardian image scanning", NotificationManager.IMPORTANCE_LOW
            )
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager)
                .createNotificationChannel(channel)
        }
        return NotificationCompat.Builder(this, NOTIF_CHANNEL)
            .setContentTitle("Guardian is active")
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        setRunning(false)
        NotificationHelper.checkPermissionWarnings(this)
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
        virtualDisplay?.release()
        mediaProjection?.stop()
        imageReader?.close()
        handlerThread.quitSafely()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}