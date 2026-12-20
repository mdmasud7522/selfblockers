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
        startForeground(NOTIF_ID, buildNotification())
        if (!getSharedPreferences("guardian_prefs", MODE_PRIVATE)
                .getBoolean(KEY_IMAGE_SCAN_ENABLED, true)) {
            isRunning = false
            stopSelf()
            return START_NOT_STICKY
        }
        if (!classifier.isReady()) {
            // No nsfw_model.tflite in assets: degrade gracefully, do not
            // keep a foreground service (or capture prompt loop) running.
            android.widget.Toast.makeText(
                this, "Image scanning model is not installed yet.",
                android.widget.Toast.LENGTH_LONG).show()
            stopSelf()
            return START_NOT_STICKY
        }
        if (mediaProjection != null) return START_STICKY // already capturing

        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, -1) ?: -1
        val resultData = intent?.getParcelableExtra<Intent>(EXTRA_RESULT_DATA)
        if (resultCode == -1 || resultData == null) {
            isRunning = false
            stopSelf()
            return START_NOT_STICKY
        }

        val projectionManager =
            getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        mediaProjection = projectionManager.getMediaProjection(resultCode, resultData)
        mediaProjection?.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() { stopSelf() }
        }, handler)
        startCapture()
        // Only now is scanning really running: the tile dot reads this,
        // and setting it earlier left the dot red/green out of sync
        // with reality when startup failed part-way.
        isRunning = true
        NotificationHelper.checkPermissionWarnings(this)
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
            captureFrameAndClassify()
            handler.postDelayed(this, CAPTURE_INTERVAL_MS)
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
        if (fg.isNotEmpty() && (fg == packageName || ExcludedApps.isExcluded(this, fg))) return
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
        val rowPadding = rowStride - pixelStride * image.width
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
        isRunning = false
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