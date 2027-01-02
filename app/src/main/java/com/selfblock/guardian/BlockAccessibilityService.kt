package com.selfblock.guardian

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.hardware.camera2.CameraManager
import android.content.Intent
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.graphics.Rect
import android.graphics.RectF
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.graphics.Bitmap
import android.os.Build
import android.view.Display
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class BlockAccessibilityService : AccessibilityService() {

    companion object {
        // Unlock session lives in UnlockGrace: NO time limit, and no
        // timer either (user rejected timer relock). Since 2.7 the
        // session ends the moment the user LEAVES the unlocked app:
        // Home, Recents, another app, Self Controller itself, or
        // screen-off. Coming back -- icon, Recents card, or after
        // swiping the task away -- always prompts again. The old rule
        // (only screen-off or a best-effort Recents card-disappearance
        // guess within 4s) meant in practice the app never re-locked
        // on this phone, which is the bug the user reported.
        fun markUnlocked(packageName: String) {
            UnlockGrace.markUnlocked(packageName)
            promptingForPackageStatic = ""
        }
        @Volatile var promptingForPackageStatic = ""
        // True only while the App Lock prompt activity is actually on
        // screen (set from its onResume/onPause). The old code relied on
        // promptingForPackage alone: via Recents (SystemUI events are
        // transient and skipped) that flag stayed set forever, so the
        // locked app later opened freely with no prompt -- "works once
        // or twice, then stops". Now a prompt that is not showing can
        // always be launched again on the next window event.
        @Volatile var promptShowing = false
        // Live service instance so the Start scanning tile can turn
        // image scanning on immediately, with no consent dialog.
        @Volatile var instance: BlockAccessibilityService? = null
        @Volatile var overlayShowing = false
        private val lastNotifiedAt = mutableMapOf<String, Long>()
        private val lastTimerNotifiedUntil = mutableMapOf<String, Long>()
        private const val NOTIFY_COOLDOWN_MS = 60_000L
        private const val SCAN_INTERVAL_MS = 350L
        private const val OVERLAY_COOLDOWN_MS = 1_500L
        private const val MAX_NODES = 2500
        private const val MAX_CHARS = 60_000
        // Node texts are joined with a long separator so words from
        // DIFFERENT nodes can never fuse into a phrase or a spaced-
        // letter match (s|e|x across three labels is not "sex").
        private const val NODE_JOINER = " \u0001\u0001\u0001\u0001 "

        // Shared with the App Lock picker (ExcludedApps) so picker and
        // enforcement can never disagree about Settings apps.
        private val SETTINGS_PACKAGES = ExcludedApps.SETTINGS_PACKAGES

        // Screens that can remove/weaken protection: always blocked for
        // this app while armed, whatever else the screen also says.
        private val DESTRUCTIVE_MARKERS = listOf(
            "app info", "uninstall", "force stop", "deactivate",
            "storage & cache", "mobile data & wi-fi",
            "অ্যাপের তথ্য", "আনইনস্টল", "জোর করে বন্ধ"
        )
        private val APP_INFO_MARKERS = DESTRUCTIVE_MARKERS + listOf("device admin")

    }

    private var lastForegroundPackage = ""
    // Last REAL app in the foreground for App Lock session purposes:
    // keyboard, SystemUI shade, permission/biometric/chooser dialogs
    // and our own prompt/overlay activities never replace it, so
    // returning from those to the same app does not re-prompt, while
    // a window switch to any other real app ends the previous app's
    // unlock session (2.7).
    private var sessionForegroundPackage = ""
    private var promptingForPackage: String
        get() = promptingForPackageStatic
        set(v) { promptingForPackageStatic = v }
    private var screenOffReceiver: android.content.BroadcastReceiver? = null
    private var lastScanTime = 0L
    private var lastOverlayAt = 0L
    private var lastAppInfoBlockAt = 0L
    private val handler = Handler(Looper.getMainLooper())
    // Trailing keyword scan: typing produces a burst of events; the
    // last one must always be scanned even if it fell inside the
    // throttle window (old bug: final search text in Instagram etc.
    // was dropped and never re-checked).
    private var pendingScanPackage = ""
    private val pendingScan = Runnable {
        val pkg = pendingScanPackage
        if (pkg.isNotEmpty() && pkg == lastForegroundPackage) {
            fullKeywordScan(pkg, getSharedPreferences("guardian_prefs", MODE_PRIVATE))
        }
    }
    // --- Draft-word grace (5.2, user design) ---
    // A word typed by mistake stays as a chat draft: opening the
    // chat blocks every time, so the draft can never be deleted.
    // Flow: first detection blocks (or, for a chat-LIST preview
    // "Draft: Xxx", only warns -- blocking the list would trap
    // the user outside the chat). The NEXT detection of the same
    // word in the same app (opening that chat) gets a 3-second
    // grace with a warning to delete the draft or leave; after
    // 3s the screen is rescanned and blocks again if the word
    // is still there. Grace is once per episode: after a grace
    // that ends in a block, repeats block immediately for a
    // 5-minute cooldown before grace is offered again. A NEW
    // adult word typed during grace still blocks at once; only
    // the repeated draft word is graced.
    private var lastKeywordBlockWord = ""
    private var lastKeywordBlockPackage = ""
    private var lastKeywordBlockAt = 0L
    private var draftGraceLeftApp = false
    private var draftPreviewArmed = false
    private var graceWord = ""
    private var gracePackage = ""
    private var graceUntil = 0L
    private var graceCooldownWord = ""
    private var graceCooldownPackage = ""
    private var graceCooldownUntil = 0L
    private var lastDraftWarnWord = ""
    private var lastDraftWarnPackage = ""
    private var lastDraftWarnAt = 0L
    private val graceCheck = Runnable { checkGraceExpiry() }

    // Recents task-removal watch (best-effort, see watchRecents).
    private var recentsBaseline: Set<String> = emptySet()
    private var recentsEnteredAt = 0L
    private var inRecents = false

    // --- Image scanning via Accessibility screenshot (3.5) ---
    // No screencast/MediaProjection: takeScreenshot() needs no
    // consent dialog, shows no cast icon or capture notification,
    // and keeps working while the phone screen-records.
    // 7.5: var, not val -- the watchdog replaces it when a
    // classify hangs (see imageScanTick), because a reload
    // queued on the hung executor would never run.
    @Volatile private var imageExecutor = Executors.newSingleThreadExecutor()
    // Bumped when the executor/classifier is abandoned, so a
    // late-finishing hung task cannot clear the new scan's
    // busy flag or overwrite the freshly loaded classifier.
    @Volatile private var scanGeneration = 0
    // Last verifier runtime error already shown to the user.
    @Volatile private var verifierErrorShown: String? = null
    // 7.4: screenshot callbacks get their OWN thread. Before,
    // the callback ran classify() on imageExecutor itself, so
    // a slow classify (720px frame + verifier on 3 tiles)
    // queued every later screenshot behind it; the 3s
    // in-flight reset then piled MORE stale frames into the
    // same queue. First pass detected, later passes lagged
    // further and further behind until nothing reacted.
    private val screenshotExecutor = Executors.newSingleThreadExecutor()
    // One classify at a time; frames arriving while busy are
    // DROPPED, never queued (a stale frame is worthless).
    private val classifyBusy = AtomicBoolean(false)
    @Volatile private var classifyBusySince = 0L
    @Volatile private var lastScanCompletedAt = 0L
    @Volatile private var nsfwClassifier: NsfwClassifier? = null
    @Volatile private var nsfwLoading = false
    @Volatile private var screenshotInFlight = false
    @Volatile private var screenshotInFlightAt = 0L
    @Volatile private var cameraInUseSince = 0L
    private var lastImageBlockAt = 0L
    // 4.7: image false positives (Facebook Lite feed blocked
    // with no reason shown). One positive scan no longer
    // blocks: two consecutive positives in the same app are
    // required, so a single odd frame while scrolling a feed
    // cannot block. A negative scan or an app switch resets.
    private var imagePositiveStreak = 0
    private var imagePositivePackage = ""
    private var imageFirstPositiveAt = 0L
    // 5.0 speed: scan about every 1s instead of 2s. Android
    // rate-limits accessibility screenshots (failure code 3);
    // if this phone's limit is longer, the delay grows on each
    // rate-limit failure and eases back down on successes, so
    // it settles at the fastest interval the phone allows
    // instead of failing every other tick.
    private var nextScreenshotDelayMs = 500L
    private var overlayPromptSince = 0L
    private var lastScreenshotAttemptAt = 0L
    @Volatile private var screenshotAccessErrorShown = false

    // --- Camera-use watch (3.8, icon part removed in 4.0) ---
    // While another app holds a camera, classification pauses (a
    // face/ID being verified is never screenshot-classified).
    // Scanning stays ON and resumes when the camera is released.
    // Our own app never opens the camera (accessibility screenshot
    // is not camera use), so an unavailable camera means another
    // app is using it. The scanning indicator is a status-bar
    // notification icon now (4.0), not a floating overlay, so no
    // icon needs to step aside for camera/permission flows.
    private var cameraManager: CameraManager? = null
    private val unavailableCameras = mutableSetOf<String>()
    @Volatile private var cameraInUse = false
    private val cameraAvailabilityCallback =
        object : CameraManager.AvailabilityCallback() {
            override fun onCameraUnavailable(cameraId: String) {
                synchronized(unavailableCameras) {
                    unavailableCameras.add(cameraId)
                    cameraInUse = unavailableCameras.isNotEmpty()
                }
            }
            override fun onCameraAvailable(cameraId: String) {
                synchronized(unavailableCameras) {
                    unavailableCameras.remove(cameraId)
                    cameraInUse = unavailableCameras.isNotEmpty()
                }
            }
        }

    private fun registerCameraWatch() {
        try {
            val cm = getSystemService(Context.CAMERA_SERVICE) as? CameraManager
                ?: return
            cameraManager = cm
            cm.registerAvailabilityCallback(cameraAvailabilityCallback, handler)
        } catch (_: Throwable) {
            // No callback: the foreground-package check in the scan
            // loop still skips camera/permission apps.
            cameraManager = null
        }
    }

    private fun isPermissionOrInstallerPackage(pkg: String): Boolean {
        val p = pkg.lowercase()
        return p.contains("permissioncontroller") ||
            p.contains("packageinstaller")
    }

    private fun isCameraAppPackage(pkg: String): Boolean =
        pkg.lowercase().contains("camera")

    private val imageScanLoop = object : Runnable {
        override fun run() {
            try { imageScanTick() } catch (_: Throwable) { }
            handler.postDelayed(this, nextScreenshotDelayMs)
        }
    }

    /** Tile / service-connect entry: (re)start scanning if enabled. */
    fun refreshImageScanning() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            ImageScanning.recordError(this, "screenshot: Android 11 or newer is required")
            ImageScanning.setRunning(this, false)
            return
        }
        if (!Protection.isArmed(this) || !ImageScanning.isEnabled(this)) {
            ImageScanning.setRunning(this, false)
            return
        }
        loadNsfwModelAsync()
        if (nsfwClassifier?.isReady() == true) {
            ImageScanning.clearError(this)
            ImageScanning.setRunning(this, true)
            NotificationHelper.cancelScanningWarning(this)
        }
    }

    private fun loadNsfwModelAsync() {
        if (nsfwClassifier != null || nsfwLoading) return
        nsfwLoading = true
        val gen = scanGeneration
        imageExecutor.execute {
            try {
                val c = NsfwClassifier(applicationContext)
                if (gen != scanGeneration) {
                    // Abandoned by the watchdog while loading; the
                    // replacement executor loads its own classifier.
                    return@execute
                }
                if (c.isReady()) {
                    nsfwClassifier = c
                    c.verifierError?.let { why ->
                        handler.post {
                            Toast.makeText(this,
                                "Second check model could not load ($why).",
                                Toast.LENGTH_LONG).show()
                        }
                    }
                    handler.post { refreshImageScanning() }
                } else {
                    val reason = c.loadError ?: "unknown"
                    ImageScanning.recordError(this, "model: $reason")
                    handler.post {
                        ImageScanning.setRunning(this, false)
                        try {
                            Toast.makeText(this,
                                "Image scanning model could not load ($reason).",
                                Toast.LENGTH_LONG).show()
                        } catch (_: Throwable) { }
                        NotificationHelper.checkPermissionWarnings(this)
                    }
                }
            } catch (t: Throwable) {
                if (gen == scanGeneration) {
                    ImageScanning.recordError(this, "model: ${t.javaClass.simpleName}: ${t.message}")
                    handler.post { ImageScanning.setRunning(this, false) }
                }
            } finally {
                if (gen == scanGeneration) nsfwLoading = false
            }
        }
    }

    private val imageScanSoon = Runnable {
        try { imageScanTick() } catch (_: Throwable) { }
    }

    /** Scan shortly after the screen changes, coalesced. The
     *  tick itself enforces the learned screenshot interval. */
    private fun scheduleImageScanSoon(delayMs: Long = 200L) {
        handler.removeCallbacks(imageScanSoon)
        handler.postDelayed(imageScanSoon, delayMs)
    }

    private fun imageScanTick() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        // Camera in use (e.g. identity verification): pause
        // classification entirely, resume when it is released.
        // 6.9 self-heal: a missed availability callback must
        // not pause scanning forever (notification still says
        // scanning on). Cap the pause at 2 minutes.
        if (cameraInUse) {
            if (cameraInUseSince == 0L) {
                cameraInUseSince = System.currentTimeMillis()
            }
            if (System.currentTimeMillis() - cameraInUseSince < 120_000L) return
            cameraInUse = false
            synchronized(unavailableCameras) { unavailableCameras.clear() }
        }
        cameraInUseSince = 0L
        if (!Protection.isArmed(this) || !ImageScanning.isEnabled(this)) {
            if (ImageScanning.isRunning) ImageScanning.setRunning(this, false)
            return
        }
        val model = nsfwClassifier
        if (model == null || !model.isReady()) {
            loadNsfwModelAsync()
            return
        }
        if (!ImageScanning.isRunning && !screenshotAccessErrorShown) refreshImageScanning()
        // 7.4 watchdog: scanning is on but no scan has COMPLETED
        // for 8s (and no overlay/camera pause explains it):
        // reset every in-flight flag and restart the loop, so a
        // wedged state heals itself instead of dying silently
        // behind a "scanning on" icon. A classify hung >20s is
        // abandoned for a freshly loaded classifier (the old
        // thread is leaked, scanning resumes on the new one).
        val nowMs = System.currentTimeMillis()
        if (lastScanCompletedAt == 0L) lastScanCompletedAt = nowMs
        val fgNow = lastForegroundPackage
        if (!overlayShowing && !promptShowing && !cameraInUse &&
            fgNow.isNotEmpty() && fgNow != packageName &&
            fgNow != "com.android.systemui" &&
            fgNow !in SETTINGS_PACKAGES &&
            !ExcludedApps.isScanExcluded(this, fgNow) &&
            nowMs - lastScanCompletedAt > 8_000L) {
            if (BuildConfig.DEBUG) android.util.Log.d("GuardianScan",
                "watchdog: no completed scan for ${nowMs - lastScanCompletedAt}ms, resetting")
            screenshotInFlight = false
            lastScreenshotAttemptAt = 0L
            lastScanCompletedAt = nowMs
            if (classifyBusy.get() && nowMs - classifyBusySince > 20_000L) {
                // 7.5: the hung classify owns imageExecutor's only
                // thread, so a reload queued on it would never
                // run. Replace the executor FIRST, abandon the old
                // one (shutdownNow interrupts what it can; a native
                // hang leaks that one thread), then reload models
                // on the new executor.
                scanGeneration++
                val oldExecutor = imageExecutor
                imageExecutor = Executors.newSingleThreadExecutor()
                try { oldExecutor.shutdownNow() } catch (_: Throwable) { }
                classifyBusy.set(false)
                nsfwClassifier = null
                nsfwLoading = false
                loadNsfwModelAsync()
            }
            handler.removeCallbacks(imageScanLoop)
            handler.postDelayed(imageScanLoop, nextScreenshotDelayMs)
        }
        // 6.9 self-heal: if a screenshot callback never arrives,
        // screenshotInFlight stayed true and scanning died
        // silently while the status icon stayed on. Reset
        // after 3s so the next tick can scan again.
        if (screenshotInFlight &&
            System.currentTimeMillis() - screenshotInFlightAt > 3_000L) {
            screenshotInFlight = false
        }
        // 7.3 self-heal: overlay/prompt flags stuck true (activity
        // killed before onDestroy) stopped ALL image scanning
        // silently. They only legitimately show for seconds.
        if ((overlayShowing || promptShowing) &&
            System.currentTimeMillis() - overlayPromptSince > 10_000L) {
            overlayShowing = false; promptShowing = false
        }
        if (overlayShowing || promptShowing) {
            if (overlayPromptSince == 0L)
                overlayPromptSince = System.currentTimeMillis()
            return
        }
        overlayPromptSince = 0L
        if (screenshotInFlight) return
        if (System.currentTimeMillis() - lastScreenshotAttemptAt <
            nextScreenshotDelayMs) return
        // Never scan banking/financial/crypto, our own app, SystemUI,
        // Settings or the launcher: no screenshot is even taken.
        // 7.5: unknown foreground (empty) also takes no screenshot.
        val fg = lastForegroundPackage
        if (fg.isEmpty() || fg == packageName || fg == "com.android.systemui" ||
            fg in SETTINGS_PACKAGES || ExcludedApps.isScanExcluded(this, fg) ||
            isPermissionOrInstallerPackage(fg) || isCameraAppPackage(fg)) return
        screenshotInFlight = true
        screenshotInFlightAt = System.currentTimeMillis()
        lastScreenshotAttemptAt = System.currentTimeMillis()
        try {
            takeScreenshot(
                Display.DEFAULT_DISPLAY, screenshotExecutor,
                object : TakeScreenshotCallback {
                    override fun onSuccess(result: ScreenshotResult) {
                        // Free the screenshot slot at once; classify
                        // runs on imageExecutor, or the frame is
                        // dropped if one is already running.
                        screenshotInFlight = false
                        if (!classifyBusy.compareAndSet(false, true)) {
                            try { result.hardwareBuffer.close() }
                            catch (_: Throwable) { }
                            return
                        }
                        classifyBusySince = System.currentTimeMillis()
                        val gen = scanGeneration
                        try {
                            imageExecutor.execute {
                                try { classifyScreenshot(result, model, fg) }
                                catch (_: Throwable) { }
                                finally {
                                    // A hung task abandoned by the
                                    // watchdog must not clear the
                                    // replacement scan's busy flag.
                                    if (gen == scanGeneration) {
                                        classifyBusy.set(false)
                                        lastScanCompletedAt =
                                            System.currentTimeMillis()
                                    }
                                }
                            }
                        } catch (_: Throwable) {
                            classifyBusy.set(false)
                            try { result.hardwareBuffer.close() }
                            catch (_: Throwable) { }
                        }
                    }
                    override fun onFailure(errorCode: Int) {
                        screenshotInFlight = false
                        // 3 = interval too short: Android rate-limits
                        // accessibility screenshots, so back off.
                        // 6 = secure window: skip quietly, next tick
                        // may be a normal screen again.
                        if (errorCode == 3) {
                            // 6.7: gentle backoff, fast recovery.
                            // The old +700/-100 left the interval
                            // stuck at seconds long after one
                            // rate-limit hit.
                            nextScreenshotDelayMs =
                                (nextScreenshotDelayMs + 250L).coerceAtMost(2_000L)
                        }
                        if (errorCode == 2 && !screenshotAccessErrorShown) {
                            // No screenshot capability: the service
                            // was enabled before this update added
                            // canTakeScreenshot. Toggling Accessibility
                            // off/on grants it. Say so once, visibly.
                            screenshotAccessErrorShown = true
                            ImageScanning.recordError(this@BlockAccessibilityService,
                                "screenshot: turn Accessibility off and on once")
                            handler.post {
                                ImageScanning.setRunning(
                                    this@BlockAccessibilityService, false)
                                try {
                                    Toast.makeText(this@BlockAccessibilityService,
                                        "Image scanning: turn Accessibility off and on once.",
                                        Toast.LENGTH_LONG).show()
                                } catch (_: Throwable) { }
                            }
                        }
                    }
                })
        } catch (_: Throwable) {
            screenshotInFlight = false
        }
    }

    private fun classifyScreenshot(result: ScreenshotResult, model: NsfwClassifier, fg: String) {
        // Screenshot succeeded: ease back toward 500ms fast.
        nextScreenshotDelayMs = (nextScreenshotDelayMs - 250L).coerceAtLeast(500L)
        val hardware = Bitmap.wrapHardwareBuffer(result.hardwareBuffer, result.colorSpace)
        try {
            val bitmap = hardware ?: return
            // 6.7: hand the hardware bitmap straight to the
            // classifier, which downscales before copying.
            // The old path copied the full-resolution frame
            // here first -- the single most expensive step.
            val scanStartNs = System.nanoTime()
            val score = model.classifyScreen(bitmap) ?: return
            val scanMs = (System.nanoTime() - scanStartNs) / 1_000_000L
            // 7.5: surface the verifier failure once when the
            // 3-failure fallback engages, instead of silently
            // scanning screener-only.
            if (model.verifierBroken) {
                val why = model.verifierError ?: "unknown error"
                if (verifierErrorShown != why) {
                    verifierErrorShown = why
                    handler.post {
                        try {
                            Toast.makeText(this,
                                "Second check model failed ($why). " +
                                    "Image scanning is using the first check only.",
                                Toast.LENGTH_LONG).show()
                        } catch (_: Throwable) { }
                    }
                }
            } else {
                verifierErrorShown = null
            }
            // Capture the rule now; later scans overwrite it.
            val blockRule = model.lastBlockRule
            val blockDecision = model.lastBlockDecision
            val nearMiss = model.lastNearMiss
            val screenerScore = model.lastScreenerScore
            val now = System.currentTimeMillis()
            if (score < NsfwClassifier.BLOCK_THRESHOLD) {
                // 9.5 debug: log near misses (screener >= 0.35,
                // not blocked) with every NudeNet class top, so
                // thresholds can be tuned from data. New frames
                // only; appendScanLog throttles repeats.
                if (BuildConfig.DEBUG && nearMiss != null &&
                    model.lastScanWasNewFrame) {
                    appendScanLog(fg, "NEAR_MISS", nearMiss, scanMs)
                }
                imagePositiveStreak = 0
                imagePositivePackage = ""
                imageFirstPositiveAt = 0L
                return
            }
            if (imagePositivePackage != fg) {
                imagePositivePackage = fg
                imagePositiveStreak = 0
                imageFirstPositiveAt = now
            }
            if (model.lastScanWasNewFrame) imagePositiveStreak++
            // Confirmation: instant (decisive scan), a second
            // distinct positive frame, OR the same positive
            // frame still on screen 450ms later. The old rule
            // required a distinct frame, so a STATIC explicit
            // image whose whole-frame score was low never
            // confirmed until something on screen changed --
            // the main cause of the multi-second delay and of
            // reopening the same image with no block.
            val confirmed = model.lastScanInstantConfirmed ||
                imagePositiveStreak >= 2 ||
                (imageFirstPositiveAt > 0L &&
                    now - imageFirstPositiveAt >= 450L)
            if (confirmed &&
                now - lastImageBlockAt > 2_000L &&
                fg == lastForegroundPackage) {
                imagePositiveStreak = 0
                imagePositivePackage = ""
                imageFirstPositiveAt = 0L
                lastImageBlockAt = now
                // 7.5 diagnostic (debug builds): name the rule that
                // blocked -- NUDENET(class, score), HENTAI or
                // FALLBACK -- plus the screener score, so a false
                // block says which stage fired.
                val reason = if (BuildConfig.DEBUG && blockRule != null)
                    "Suspicious image detected ($blockRule, screen " +
                        String.format("%.2f", screenerScore) + ")"
                else
                    "Suspicious image detected (" +
                        String.format("%.2f", score) + ")"
                // 7.9 scan log (debug builds): keep the last 50
                // block decisions as text so a false block can be
                // diagnosed from the exact rule and scores.
                if (BuildConfig.DEBUG && blockRule != null &&
                    blockDecision != null) {
                    appendScanLog(fg, blockRule, blockDecision, scanMs)
                }
                handler.post {
                    try {
                        val label = try {
                            val info = packageManager.getApplicationInfo(fg, 0)
                            packageManager.getApplicationLabel(info).toString()
                        } catch (_: Throwable) { fg }
                        NotificationHelper.showBlockedNotification(
                            this, label, fg, reason = reason)
                    } catch (_: Throwable) { }
                    val intent = Intent(this, BlockOverlayActivity::class.java)
                    intent.putExtra(BlockOverlayActivity.EXTRA_BLOCK_REASON,
                        reason)
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivity(intent)
                }
            } else if (!model.lastScanInstantConfirmed) {
                // Positive but unconfirmed: re-check soon so
                // persistence confirms at ~450ms, not next loop.
                scheduleImageScanSoon(550L)
            }
        } finally {
            try { result.hardwareBuffer.close() } catch (_: Throwable) { }
            try { hardware?.recycle() } catch (_: Throwable) { }
        }
    }

    // 9.3 debug: metadata for the segment that blocked, keyed by
    // segment text. No message text is stored in the log itself.
    private val segmentMeta = mutableMapOf<String, String>()

    private fun nodeMeta(node: AccessibilityNodeInfo, fullLen: Int,
                         visibleLen: Int, source: String,
                         area: Rect? = null): String {
        val b = Rect(); node.getBoundsInScreen(b)
        val dm = resources.displayMetrics
        val charLoc = try {
            node.extras?.containsKey(
                AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_KEY)
        } catch (_: Throwable) { null }
        return "src=$source class=${node.className}" +
            " viewId=${node.viewIdResourceName}" +
            " bounds=[${b.left},${b.top},${b.right},${b.bottom}]" +
            " display=${dm.widthPixels}x${dm.heightPixels}" +
            " visibleArea=" + (if (area != null)
                "[${area.left},${area.top},${area.right},${area.bottom}]"
                else "[0,0,${dm.widthPixels},${dm.heightPixels}]") +
            " fullLen=$fullLen visibleLen=$visibleLen" +
            " visibleToUser=${node.isVisibleToUser}" +
            " editable=${node.isEditable} focused=${node.isFocused}" +
            " clippedTop=${b.top < 0} clippedBottom=${b.bottom > dm.heightPixels}" +
            " fullyOnScreen=${b.top >= 0 && b.bottom <= dm.heightPixels}" +
            " charLocExtra=$charLoc"
    }

    private fun rememberMeta(segment: String, meta: String) {
        if (!BuildConfig.DEBUG) return
        if (segmentMeta.size > 500) segmentMeta.clear()
        segmentMeta[segment.length.toString() + ":" + segment.hashCode()] = meta
    }

    /** 9.3 debug-only keyword block log. No full message text:
     *  only term, its index in the scanned segment, lengths and
     *  node geometry, so a partly-hidden long message (Telegram)
     *  can be diagnosed before the Step 2 visibility fix. */
    private fun appendKeywordLog(packageName: String, term: String,
                                 segment: String?, typed: Boolean) {
        if (!BuildConfig.DEBUG) return
        try {
            val seg = segment ?: ""
            val idx = seg.lowercase().indexOf(term.lowercase())
            val entry = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
                .format(Date()) +
                " | v${BuildConfig.VERSION_NAME}(${BuildConfig.VERSION_CODE})" +
                " | KEYWORD app=$packageName term=$term idx=$idx" +
                " segmentLen=${seg.length} typed=$typed" +
                " | " + (segmentMeta[seg.length.toString() + ":" + seg.hashCode()] ?: "src=unknown")
            val prefs = getSharedPreferences("scan_log_prefs", MODE_PRIVATE)
            val old = prefs.getString("keyword_entries", "") ?: ""
            val lines = (if (old.isEmpty()) emptyList()
                else old.split("\n")) + entry
            prefs.edit().putString("keyword_entries",
                lines.takeLast(50).joinToString("\n")).apply()
        } catch (_: Throwable) { }
    }

    // 9.5: last near-miss signature/time, to throttle repeats.
    private var lastNearMissKey = ""
    private var lastNearMissAt = 0L

    /** 7.9 scan log: one text line per image block, last 50
     *  kept, in its own prefs file so Help can copy it later.
     *  Scores are the triggering tile's own (see
     *  NsfwClassifier.BlockDecisionInfo). No images, ever.
     *  9.5: each line also carries the top score of every
     *  NudeNet class (tops=), and NEAR_MISS lines (screener
     *  >= 0.35, not blocked) share the same list so the
     *  existing Copy scan log button copies them too. A
     *  near miss with the same app/tile/rounded scores as
     *  the previous one within 60s is skipped, so a static
     *  screen cannot flood the 50 lines and evict blocks. */
    private fun appendScanLog(
        fg: String,
        rule: String,
        decision: NsfwClassifier.BlockDecisionInfo,
        scanMs: Long
    ) {
        try {
            val s = decision.scores
            val nude = if (decision.nudeScore != null)
                "${decision.nudeClass}:" +
                    String.format(Locale.US, "%.3f", decision.nudeScore)
            else "none"
            val tops = if (decision.nudeTopScores.isNotEmpty())
                decision.nudeTopScores.indices.joinToString(",") { i ->
                    "$i:" + String.format(
                        Locale.US, "%.3f", decision.nudeTopScores[i])
                }
            else "none"
            if (rule == "NEAR_MISS") {
                val key = fg + "|" + decision.tile + "|" + tops
                val nowMs = System.currentTimeMillis()
                if (key == lastNearMissKey &&
                    nowMs - lastNearMissAt < 60_000L) return
                lastNearMissKey = key
                lastNearMissAt = nowMs
            }
            val entry = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
                .format(Date()) +
                " | v${BuildConfig.VERSION_NAME}(${BuildConfig.VERSION_CODE})" +
                " | app=$fg" +
                " | rule=$rule" +
                " | tile=${decision.tile}" +
                String.format(
                    Locale.US,
                    " | drawings=%.3f hentai=%.3f neutral=%.3f" +
                        " porn=%.3f sexy=%.3f screen=%.3f",
                    s[0], s[1], s[2], s[3], s[4], decision.screenScore) +
                " | nude=$nude" +
                " | tops=$tops" +
                " | scan=${scanMs}ms"
            val prefs = getSharedPreferences("scan_log_prefs", MODE_PRIVATE)
            val old = prefs.getString("entries", "") ?: ""
            val lines = (if (old.isEmpty()) emptyList()
                else old.split("\n")) + entry
            prefs.edit()
                .putString("entries", lines.takeLast(50).joinToString("\n"))
                .apply()
        } catch (_: Throwable) { }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: android.content.Context?, i: android.content.Intent?) {
                // Screen off ends every unlock session (App Lock and
                // App Open Lock), however brief the screen-off was.
                UnlockGrace.clearAll()
                AppOpenLock.onScreenOff()
                promptingForPackage = ""
            }
        }
        screenOffReceiver = receiver
        registerReceiver(receiver, android.content.IntentFilter(android.content.Intent.ACTION_SCREEN_OFF))
        clearLegacyStrikeBlocks(getSharedPreferences("guardian_prefs", MODE_PRIVATE))
        registerCameraWatch()
        // Scanning preference persists across reboot/service restart:
        // if it was on, it resumes here with no consent dialog.
        refreshImageScanning()
        handler.removeCallbacks(imageScanLoop)
        handler.postDelayed(imageScanLoop, 1_000L)
        NotificationHelper.checkPermissionWarnings(this)
        handler.postDelayed(permissionCheckLoop, 5 * 60_000L)
    }

    private val permissionCheckLoop = object : Runnable {
        override fun run() {
            NotificationHelper.checkPermissionWarnings(this@BlockAccessibilityService)
            handler.postDelayed(this, 5 * 60_000L)
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        val packageName = event.packageName?.toString() ?: ""
        if (packageName.isEmpty()) return
        val prefs = getSharedPreferences("guardian_prefs", MODE_PRIVATE)
        val now = System.currentTimeMillis()

        // Keyboard events never change the foreground app or any session.
        val lowerPkg = packageName.lowercase()
        if (lowerPkg.contains("inputmethod") || lowerPkg.contains("keyboard") ||
            lowerPkg.contains("gboard") || lowerPkg.contains("swiftkey")) return

        // SystemUI / launcher. Home and Recents mean the user LEFT the
        // current app (2.7): end every App Lock unlock session right
        // there, so reopening the app -- from its icon, from its
        // Recents card, or fresh after swiping the card away --
        // prompts again, exactly like Self Controller itself after
        // its task is removed. This no longer depends on guessing a
        // card disappearance inside Recents (the old 4s heuristic
        // simply never fired on the user's phone, so nothing ever
        // re-locked). The notification shade / volume panel (SystemUI
        // but not Recents) is transient: pulling it down and going
        // back to the same app does NOT re-prompt.
        val launcherPkg = ExcludedApps.launcherPackage(this)
        if (packageName == "com.android.systemui" || packageName == launcherPkg) {
            if (lastKeywordBlockPackage.isNotEmpty() &&
                packageName != lastKeywordBlockPackage) {
                draftGraceLeftApp = true
            }
            val cls = event.className?.toString()?.lowercase() ?: ""
            val isRecents = cls.contains("recent") || cls.contains("overview")
            if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
                (packageName == launcherPkg || isRecents)) {
                UnlockGrace.clearAll()
                sessionForegroundPackage = ""
                if (promptingForPackage.isNotEmpty() &&
                    !UnlockGrace.isUnlocked(promptingForPackage)) {
                    // Prompt was abandoned via Home/Recents; allow a
                    // fresh prompt on the next open.
                    promptingForPackage = ""
                }
            }
            watchRecents(event, packageName)
            prefs.edit().putString("foreground_package", packageName).apply()
            return
        }
        inRecents = false
        recentsBaseline = emptySet()

        // --- App Lock session transitions (2.7) ---
        // Only a real window switch counts as leaving an app; content
        // or text events from background windows must not end a
        // session. Transient system surfaces (permission dialog,
        // biometric prompt, share chooser, incoming-call UI, generic
        // system dialogs) and our own prompt/overlay activities are
        // not "leaving": the user returns to the same app afterwards
        // with no re-prompt. A switch to any other real app -- or to
        // Self Controller's own screens -- ends the previous app's
        // unlock session immediately.
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            !isTransientPackage(packageName)) {
            val cls = event.className?.toString()?.lowercase() ?: ""
            val ownTransient = packageName == this.packageName &&
                (cls.contains("applockprompt") || cls.contains("blockoverlay") ||
                    cls.contains("pinunlock") || cls.contains("appopenlockprompt"))
            if (!ownTransient) {
                if (sessionForegroundPackage.isNotEmpty() &&
                    sessionForegroundPackage != packageName) {
                    UnlockGrace.relock(sessionForegroundPackage)
                }
                sessionForegroundPackage = packageName
            }
        }

        if (packageName != lastForegroundPackage) {
            if (lastKeywordBlockPackage.isNotEmpty() &&
                packageName != lastKeywordBlockPackage) {
                draftGraceLeftApp = true
            }
            if (promptingForPackage.isNotEmpty() && promptingForPackage != packageName &&
                !UnlockGrace.isUnlocked(promptingForPackage)) {
                promptingForPackage = ""
            }
            lastForegroundPackage = packageName
            lastScanTime = 0L
            prefs.edit().putString("foreground_package", packageName).apply()
            // 5.0: opening a new app should not wait for the next
            // 1s tick before its first image scan. Scan shortly
            // after the switch (UI settled), unless a screenshot
            // was just taken -- the rate limit would reject it.
            imagePositiveStreak = 0
            imagePositivePackage = ""
            imageFirstPositiveAt = 0L
            // 7.4: returning from the block overlay (or any app
            // switch) resumes scanning at once -- the 2s block
            // cooldown must not swallow the first scan back.
            lastImageBlockAt = 0L
            lastScanCompletedAt = System.currentTimeMillis()
            scheduleImageScanSoon(200L)
        }

        if (packageName == this.packageName) return // never scan/prompt ourselves

        // App info / uninstall guard (unchanged).
        if (packageName in SETTINGS_PACKAGES) {
            if (isProtectionArmed(prefs) && isSelfAppInfoScreen(event)) {
                blockAppInfoScreen(now)
            }
            return
        }

        // Permanent Block (8.0): blocked by exact app name, forever,
        // with no remove route. Checked before the timer and before
        // the protection-paused return below, so it works even when
        // protection is off. The only earlier returns are keyboard,
        // SystemUI/launcher, our own app and Settings -- all exempt
        // from Permanent Block anyway, so nothing skips this check
        // for a real foreground app.
        if (PermanentBlockStore.isBlocked(this, packageName)) {
            performGlobalAction(GLOBAL_ACTION_HOME)
            if (!overlayShowing) {
                overlayShowing = true
                val intent = Intent(this, BlockOverlayActivity::class.java)
                intent.putExtra(BlockOverlayActivity.EXTRA_BLOCK_REASON,
                    "Permanently blocked")
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP)
                startActivity(intent)
            }
            return
        }

        // Timer block first, for EVERY app the picker offers, including
        // banking/financial/crypto (1.6): scan-exclusion never exempts
        // an app from Block Timer or App Lock.
        val blockedUntil = BlockTimerStore.getBlockedUntil(prefs, packageName)
        if (blockedUntil == Long.MAX_VALUE || blockedUntil > now) {
            triggerTimerBlock(packageName, blockedUntil, now); return
        }

        // App Lock, including banking/crypto apps. Only Settings and the
        // launcher are un-lockable, and both returned above.
        val lockedApps = prefs.getStringSet("applock_enabled_packages", emptySet()) ?: emptySet()
        if (lockedApps.contains(packageName) && !UnlockGrace.isUnlocked(packageName)) {
            if (!promptShowing) {
                promptingForPackage = packageName
                promptShowing = true
                val intent = Intent(this, AppLockPromptActivity::class.java)
                intent.putExtra(AppLockPromptActivity.EXTRA_PACKAGE, packageName)
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                startActivity(intent)
            }
            return
        }
        if (promptingForPackage == packageName) promptingForPackage = ""

        // Protection paused (5.4): keyword scanning stops too.
        // Timer/App Lock above are separate features and stay.
        if (!isProtectionArmed(prefs)) return

        // SCANNING exclusion (banking/financial/crypto/notes/launcher):
        // no keyword scan at all while such an app is foreground. This
        // is checked AFTER timer+lock enforcement above, on purpose.
        if (ExcludedApps.isScanExcluded(this, packageName)) return

        // 6.7: screen content changed (new image opened, feed
        // scrolled): scan soon instead of waiting for the loop.
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
            event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED ||
            event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED) {
            scheduleImageScanSoon(200L)
        }

        // --- Keyword scan (Instagram/Facebook/YouTube/TikTok/browsers) ---
        // 1) Immediate, unthrottled: the event's own text plus the source
        //    node's text. TYPE_VIEW_TEXT_CHANGED carries the search-box
        //    text here even when the full window tree is huge (Instagram
        //    feed) or the search UI is a separate window -- the old code
        //    relied on the throttled full-tree scan and missed these.
        // STRICT visible-only (3.3): event.text is scanned ONLY for
        // text the user typed (TYPE_VIEW_TEXT_CHANGED). For every
        // other event type event.text can carry window titles and
        // changed-node labels that are not on screen -- that, hidden
        // nodes and off-screen list items kept blocking PLAYit with
        // no such word visible. Source node: editable, visible,
        // on-screen text only; no hintText, no contentDescription.
        // (segment, typedNow): text-change event text is what the
        // user just typed; the source editable node's text may be
        // a pre-existing draft seen on opening the chat (5.2
        // grace applies to that, never to fresh typing).
        val immediateSegments = mutableListOf<Pair<String, Boolean>>()
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED) {
            event.text?.forEach { t ->
                if (t.isNotBlank()) {
                    immediateSegments.add(t.toString() to true)
                    rememberMeta(t.toString(),
                        "src=eventText class=${event.className} bounds=none" +
                        " display=${resources.displayMetrics.widthPixels}x" +
                        "${resources.displayMetrics.heightPixels}" +
                        " fullLen=${t.length} visibleLen=${t.length}")
                }
            }
        }
        val source = try { event.source } catch (_: Exception) { null }
        if (source != null) {
            try {
                if (!source.isPassword && source.isEditable &&
                    isOnScreen(source)) {
                    source.text?.let {
                        if (it.isNotBlank()) {
                            immediateSegments.add(it.toString() to false)
                            rememberMeta(it.toString(),
                                nodeMeta(source, it.length, it.length, "immediateSource"))
                        }
                    }
                }
            } catch (_: Exception) {
            } finally { source.recycle() }
        }
        for ((segment, typedNow) in immediateSegments) {
            // Typed/input text: moral words block here even though
            // the same word in page text (full scan below) does not.
            val term = KeywordBlocklist.matchedTerm(segment, typed = true)
                ?: CustomBlocklist.matchedTerm(prefs, segment)
            if (term != null) {
                triggerBlock(packageName, prefs, now, term, segment,
                    typed = typedNow); return
            }
        }

        // 2) Full window scan, throttled -- but always with a trailing
        //    scan scheduled, so the final state after a burst of typing /
        //    suggestion updates is checked even if no more events come.
        val isWindowSwitch = event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        val isTextChange = event.eventType == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED ||
            event.eventType == AccessibilityEvent.TYPE_VIEW_FOCUSED ||
            event.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED
        if (isWindowSwitch || now - lastScanTime >= SCAN_INTERVAL_MS) {
            lastScanTime = now
            handler.removeCallbacks(pendingScan)
            fullKeywordScan(packageName, prefs)
        } else {
            pendingScanPackage = packageName
            handler.removeCallbacks(pendingScan)
            handler.postDelayed(pendingScan, SCAN_INTERVAL_MS)
        }
    }

    /**
     * Full keyword scan across ALL interactive windows of the foreground
     * app (search overlays/suggestion lists are often separate windows;
     * rootInActiveWindow alone missed them, and its package often is the
     * keyboard's, which made the old code return without scanning).
     * Keyboard/SystemUI windows are skipped.
     */
    private fun fullKeywordScan(packageName: String, prefs: SharedPreferences) {
        // Stale scan guard: never block an app that is no longer
        // foreground with text collected from a previous screen.
        if (packageName != lastForegroundPackage) return
        val now = System.currentTimeMillis()
        val segments = collectVisibleSegments(packageName)
        if (packageName != lastForegroundPackage) return
        // Match per visible node segment, never across nodes, and
        // remember the exact segment for the overlay/notification
        // diagnostic (on-device only).
        for ((segment, isDraftPreview) in segments.distinct()) {
            val term = KeywordBlocklist.matchedTerm(segment)
                ?: CustomBlocklist.matchedTerm(prefs, segment)
            if (term != null) {
                if (isDraftPreview) {
                    // Chat-list "Draft: Xxx" preview (5.2): warn
                    // and arm the grace, NEVER hard-block the
                    // list -- that would trap the user outside
                    // the chat with no way to delete the draft.
                    // Opening the chat then gets the 3s grace.
                    recordDraftPreview(packageName, term, now)
                    continue
                }
                triggerBlock(packageName, prefs, now, term, segment)
                return
            }
        }
    }

    /** Visible text segments of the foreground app's active window. */
    private fun collectVisibleSegments(packageName: String): List<Pair<String, Boolean>> {
        segmentMeta.clear()
        val segments = mutableListOf<Pair<String, Boolean>>()
        val counter = intArrayOf(0)
        val roots = mutableListOf<AccessibilityNodeInfo>()
        val rootAreas = mutableListOf<Rect>()
        var keyboardTop = Int.MAX_VALUE
        try {
            val wins = try { windows } catch (_: Exception) { null }
            if (!wins.isNullOrEmpty()) {
                for (w in wins) {
                    if (w.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD) {
                        val kb = Rect(); w.getBoundsInScreen(kb)
                        if (kb.top > 0) keyboardTop = minOf(keyboardTop, kb.top)
                        continue
                    }
                    // Only the active/focused APPLICATION window of
                    // the foreground package. Keyboard, shade, PiP,
                    // split-screen other app, system windows and
                    // inactive windows behind are never scanned.
                    if (w.type != AccessibilityWindowInfo.TYPE_APPLICATION ||
                        !(w.isActive || w.isFocused)) continue
                    val root = try { w.root } catch (_: Exception) { null } ?: continue
                    if (root.packageName?.toString() != packageName) {
                        root.recycle(); continue
                    }
                    val wb = Rect(); w.getBoundsInScreen(wb)
                    roots.add(root); rootAreas.add(wb)
                }
            }
            if (roots.isEmpty()) {
                val active = rootInActiveWindow
                if (active != null &&
                    active.packageName?.toString() == packageName) {
                    val ab = Rect(); active.getBoundsInScreen(ab)
                    roots.add(active); rootAreas.add(ab)
                } else {
                    active?.recycle()
                }
            }
            for ((i, root) in roots.withIndex()) {
                val area = visibleArea(root, rootAreas[i], keyboardTop)
                collectPriorityText(root, segments, counter, area)
                collectText(root, segments, counter, 0, area)
            }
        } catch (_: Exception) {
        } finally {
            for (r in roots) try { r.recycle() } catch (_: Exception) { }
        }
        return segments
    }

    /** Node is visible to user AND its bounds intersect the screen. */
    private fun isOnScreen(node: AccessibilityNodeInfo): Boolean {
        if (!node.isVisibleToUser) return false
        val bounds = Rect()
        node.getBoundsInScreen(bounds)
        if (bounds.width() <= 0 || bounds.height() <= 0) return false
        val dm = resources.displayMetrics
        return Rect.intersects(bounds, Rect(0, 0, dm.widthPixels, dm.heightPixels))
    }

    /** Bounds intersect the screen (visibility flag ignored). */
    private fun boundsOnScreen(node: AccessibilityNodeInfo): Boolean {
        val bounds = Rect()
        node.getBoundsInScreen(bounds)
        if (bounds.width() <= 0 || bounds.height() <= 0) return false
        val dm = resources.displayMetrics
        return Rect.intersects(bounds, Rect(0, 0, dm.widthPixels, dm.heightPixels))
    }


    /**
     * 9.4: the area the user can actually see text in: the app
     * window minus status/navigation bars (system dimens, not
     * hardcoded pixels), the keyboard window, and the app's own
     * top app bar / bottom input bar detected in the node tree.
     * Text behind any of those is NOT visible and must not block
     * (Telegram long message scrolled up behind the top bar).
     */
    private fun visibleArea(root: AccessibilityNodeInfo,
                            windowBounds: Rect, keyboardTop: Int): Rect {
        val dm = resources.displayMetrics
        val area = Rect(windowBounds)
        if (area.width() <= 0 || area.height() <= 0)
            area.set(0, 0, dm.widthPixels, dm.heightPixels)
        fun dimen(name: String): Int {
            val id = resources.getIdentifier(name, "dimen", "android")
            return if (id > 0) resources.getDimensionPixelSize(id) else 0
        }
        area.top = maxOf(area.top, dimen("status_bar_height"))
        val navH = dimen("navigation_bar_height")
        if (navH > 0 && area.bottom > dm.heightPixels - navH)
            area.bottom = dm.heightPixels - navH
        if (keyboardTop != Int.MAX_VALUE)
            area.bottom = minOf(area.bottom, keyboardTop)
        // Detect top app bar / bottom input bar in the tree:
        // shallow, near-full-width containers at the very top /
        // bottom. A message bubble never matches: it has no
        // toolbar class/id and contains no editable field.
        val density = dm.density
        val queue = java.util.ArrayDeque<Pair<AccessibilityNodeInfo, Int>>()
        queue.addLast(root to 0)
        var isRoot = true
        var visited = 0
        while (queue.isNotEmpty() && visited < 400) {
            val (n, d) = queue.removeFirst()
            visited++
            try {
                if (!isRoot) {
                    val b = Rect(); n.getBoundsInScreen(b)
                    val cls = n.className?.toString()?.lowercase() ?: ""
                    val vid = n.viewIdResourceName?.lowercase() ?: ""
                    val wide = b.width() >= area.width() * 0.85f
                    val barH = b.height() in (32 * density).toInt()..(150 * density).toInt()
                    if (wide && barH && b.top <= area.top + 8 * density &&
                        b.bottom > area.top && b.bottom < area.top + 170 * density &&
                        (cls.contains("toolbar") || cls.contains("actionbar") ||
                         cls.contains("appbar") || vid.contains("toolbar") ||
                         vid.contains("action_bar") || vid.contains("appbar") ||
                         vid.contains("header"))) {
                        area.top = b.bottom
                    }
                    if (wide && barH && b.bottom >= area.bottom - 8 * density &&
                        b.top < area.bottom && b.top > area.bottom - 170 * density &&
                        (vid.contains("input") || vid.contains("compose") ||
                         vid.contains("chat") || hasEditableDescendant(n))) {
                        area.bottom = b.top
                    }
                }
                if (d < 4) for (i in 0 until n.childCount) {
                    val c = try { n.getChild(i) } catch (_: Exception) { null }
                    if (c != null) queue.addLast(c to d + 1)
                }
            } catch (_: Exception) {
            } finally {
                if (!isRoot) try { n.recycle() } catch (_: Exception) { }
                isRoot = false
            }
        }
        if (area.height() <= 0) area.set(0, 0, dm.widthPixels, dm.heightPixels)
        return area
    }

    private fun hasEditableDescendant(node: AccessibilityNodeInfo): Boolean {
        val queue = java.util.ArrayDeque<AccessibilityNodeInfo>()
        for (i in 0 until node.childCount) {
            val c = try { node.getChild(i) } catch (_: Exception) { null }
            if (c != null) queue.addLast(c)
        }
        var visited = 0
        var found = false
        while (queue.isNotEmpty() && visited < 60) {
            val n = queue.removeFirst(); visited++
            try {
                if (n.isEditable) found = true
                if (!found) for (i in 0 until n.childCount) {
                    val c = try { n.getChild(i) } catch (_: Exception) { null }
                    if (c != null) queue.addLast(c)
                }
            } catch (_: Exception) {
            } finally { try { n.recycle() } catch (_: Exception) { } }
            if (found) {
                while (queue.isNotEmpty())
                    try { queue.removeFirst().recycle() } catch (_: Exception) { }
                break
            }
        }
        return found
    }

    /** Rough rendered height of [text] at [widthPx]; used only to
     *  tell whether a node's text can fit its bounds at all. A
     *  long Telegram message whose bounds were clipped to the
     *  visible sliver cannot fit, which is how partly-hidden
     *  text is recognised even when bounds sit fully on screen. */
    private fun estimatedTextHeight(text: String, widthPx: Int): Float {
        val density = resources.displayMetrics.density
        val widthDp = (widthPx / density).coerceAtLeast(40f)
        val charsPerLine = maxOf(8f, widthDp / 7.5f)
        var lines = 0f
        for (part in text.split("\n"))
            lines += maxOf(1f, kotlin.math.ceil(part.length / charsPerLine))
        return lines * 18f * density + 8f * density
    }

    /** Per-character positions, where the app supports them:
     *  keep only characters whose rect lies in [area]; hidden
     *  characters become spaces so words never join across the
     *  hidden gap. Null when positions are unavailable. */
    private fun charVisibleText(node: AccessibilityNodeInfo,
                                text: String, area: Rect): String? {
        if (Build.VERSION.SDK_INT < 26) return null
        return try {
            val args = Bundle()
            args.putInt(
                AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_ARG_START_INDEX, 0)
            args.putInt(
                AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_ARG_LENGTH,
                text.length)
            if (!node.refreshWithExtraData(
                    AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_KEY, args))
                return null
            val arr = node.extras?.getParcelableArray(
                AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_KEY)
                ?: return null
            if (arr.isEmpty()) return null
            val sb = StringBuilder(text.length)
            var anyRect = false
            for (i in text.indices) {
                val r = arr.getOrNull(i) as? RectF
                if (r != null && r.width() > 0 && r.height() > 0) {
                    anyRect = true
                    val inside = r.centerX() >= area.left &&
                        r.centerX() <= area.right &&
                        r.centerY() >= area.top && r.centerY() <= area.bottom
                    sb.append(if (inside) text[i] else ' ')
                } else sb.append(' ')
            }
            if (anyRect) sb.toString() else null
        } catch (_: Throwable) { null }
    }

    /**
     * 9.4 core rule: only text the user can actually see right
     * now. Fully inside [area] and fitting its bounds: whole
     * text. Outside: nothing. Partly hidden / clipped bounds:
     * per-character positions if available; otherwise a
     * conservative proportional slice anchored at the visible
     * end (touching the top edge means the hidden part is
     * above, so only the bottom slice can be showing, and
     * vice versa). Bounds clipped to exactly the whole area
     * with text that cannot fit: offset unknowable, scan
     * nothing rather than unseen text.
     */
    private fun visibleTextInArea(node: AccessibilityNodeInfo,
                                  text: String, area: Rect): String {
        val b = Rect(); node.getBoundsInScreen(b)
        if (b.width() <= 0 || b.height() <= 0) return ""
        val inter = Rect(b)
        if (!inter.intersect(area)) return ""
        val density = resources.displayMetrics.density
        val fits = estimatedTextHeight(text, b.width()) <=
            b.height() + 18f * density
        val fullyInside = b.left >= area.left && b.right <= area.right &&
            b.top >= area.top && b.bottom <= area.bottom
        if (fullyInside && fits) return text
        charVisibleText(node, text, area)?.let { return it }
        val eps = (2 * density).toInt().coerceAtLeast(1)
        val hiddenTop = b.top <= area.top + eps
        val hiddenBottom = b.bottom >= area.bottom - eps
        if (hiddenTop && hiddenBottom &&
            b.top >= area.top - eps && b.bottom <= area.bottom + eps && !fits)
            return ""
        // Geometry-known tall node extending past the area:
        // slice by where the area cuts the node, shrunk a little.
        if ((b.top < area.top - eps || b.bottom > area.bottom + eps) &&
            b.height() > area.height()) {
            val topFrac = ((area.top - b.top).toFloat() / b.height())
                .coerceIn(0f, 1f)
            val bottomFrac = ((area.bottom - b.top).toFloat() / b.height())
                .coerceIn(0f, 1f)
            return sliceText(text, topFrac, bottomFrac)
        }
        val estH = estimatedTextHeight(text, b.width())
        if (estH <= 0f) return ""
        val frac = (inter.height() / estH).coerceIn(0f, 1f) * 0.9f
        if (frac <= 0f) return ""
        return when {
            hiddenTop && !hiddenBottom -> sliceText(text, 1f - frac, 1f)
            hiddenBottom && !hiddenTop -> sliceText(text, 0f, frac)
            hiddenTop && hiddenBottom -> ""
            else -> sliceText(text, 0f, frac)
        }
    }

    /** Conservative slice of [text] between two fractions,
     *  line-based for multi-line text. */
    private fun sliceText(text: String, fromFrac: Float, toFrac: Float): String {
        if (toFrac <= fromFrac) return ""
        val lines = text.split("\n")
        if (lines.size >= 3) {
            val start = (fromFrac * lines.size).toInt()
                .coerceIn(0, lines.size - 1)
            val end = kotlin.math.ceil(toFrac * lines.size).toInt()
                .coerceIn(start, lines.size)
            if (end <= start) return ""
            return lines.subList(start, end).joinToString("\n")
        }
        val start = (fromFrac * text.length).toInt()
            .coerceIn(0, text.length)
        val end = kotlin.math.ceil(toFrac * text.length).toInt()
            .coerceIn(start, text.length)
        return if (end > start) text.substring(start, end) else ""
    }

    private val draftMarkers = listOf("draft:", "ড্রাফ্ট:", "খসড়া:")

    private fun isDraftPreviewText(text: String): Boolean {
        // A list preview STARTS with the label ("Draft: Xxx");
        // a chat message merely quoting "draft: ..." mid-text
        // is ordinary visible text and still blocks.
        val lower = text.trim().lowercase()
        return draftMarkers.any { lower.startsWith(it) }
    }

    /**
     * The "Draft: ..." part of a chat-list row's text or
     * contentDescription, or null. Only that labelled part is
     * returned, never the whole description.
     */
    private fun draftPreviewSegment(node: AccessibilityNodeInfo): String? {
        val candidates = listOfNotNull(
            node.contentDescription?.toString(),
            node.text?.toString())
        for (candidate in candidates) {
            val lower = candidate.lowercase()
            for (marker in draftMarkers) {
                val idx = lower.indexOf(marker)
                if (idx >= 0) {
                    return candidate.substring(idx)
                        .substringBefore("\n").take(200)
                }
            }
        }
        return null
    }

    /**
     * Chat-list draft preview seen (5.2): record it as the first
     * detection and warn once, but do not block the list. The
     * grace is armed so opening that chat gives 3 seconds to
     * delete the draft instead of an instant block.
     */
    private fun recordDraftPreview(packageName: String, term: String, now: Long) {
        val word = term.lowercase()
        lastKeywordBlockWord = word
        lastKeywordBlockPackage = packageName
        lastKeywordBlockAt = now
        draftGraceLeftApp = true
        draftPreviewArmed = true
        if (lastDraftWarnWord == word &&
            lastDraftWarnPackage == packageName &&
            now - lastDraftWarnAt < 10 * 60_000L) return
        lastDraftWarnWord = word
        lastDraftWarnPackage = packageName
        lastDraftWarnAt = now
        NotificationHelper.showDraftWarning(this, word)
    }

    private fun startDraftGrace(packageName: String, word: String, now: Long) {
        graceWord = word
        gracePackage = packageName
        graceUntil = now + 3_000L
        draftPreviewArmed = false
        handler.removeCallbacks(graceCheck)
        handler.postDelayed(graceCheck, 3_000L)
        NotificationHelper.showGraceWarning(this, word)
        try {
            Toast.makeText(this,
                "Remove '$word' or leave this screen \u2014 3s",
                Toast.LENGTH_LONG).show()
        } catch (_: Throwable) { }
    }

    /**
     * Grace expired: rescan. Still on the same screen with the
     * word present (outside a list preview) -> block, and no
     * new grace for 5 minutes. Word deleted or user left ->
     * no block, episode cleared.
     */
    private fun checkGraceExpiry() {
        if (graceUntil == 0L) return
        val pkg = gracePackage
        graceWord = ""
        gracePackage = ""
        graceUntil = 0L
        if (pkg.isEmpty() || pkg != lastForegroundPackage) return
        val prefs = getSharedPreferences("guardian_prefs", MODE_PRIVATE)
        val now = System.currentTimeMillis()
        for ((segment, isDraftPreview) in collectVisibleSegments(pkg).distinct()) {
            if (isDraftPreview) continue
            val term = KeywordBlocklist.matchedTerm(segment)
                ?: CustomBlocklist.matchedTerm(prefs, segment)
            if (term != null) {
                graceCooldownWord = term.lowercase()
                graceCooldownPackage = pkg
                graceCooldownUntil = now + 5 * 60_000L
                triggerBlock(pkg, prefs, now, term, segment,
                    bypassGrace = true)
                return
            }
        }
        // Draft removed in time: clear the episode so typing the
        // word again is a fresh first detection.
        lastKeywordBlockWord = ""
        lastKeywordBlockPackage = ""
        draftPreviewArmed = false
    }

    /**
     * System surfaces that appear OVER the current app and hand back
     * to it: permission dialogs, biometric prompts, share choosers,
     * incoming-call UI, generic system dialogs. Visiting one is not
     * leaving the app, so it never ends an unlock session. (Keyboard
     * and SystemUI shade are handled earlier; the App Lock prompt and
     * block overlay are our own transient activities, handled above.)
     */
    private fun isTransientPackage(packageName: String): Boolean {
        val p = packageName.lowercase()
        return p == "android" ||
            p.contains("permissioncontroller") ||
            p.contains("intentresolver") ||
            p.contains("incallui") ||
            p.contains("biometric")
    }

    /**
     * Best-effort Recents task-removal detection for OTHER apps.
     *
     * Android gives a normal app no callback when another app's task is
     * swiped away, and we add no invasive permission for it. What we
     * can see via accessibility is the Recents screen itself: when it
     * opens, note which unlocked apps have a card (their label is in
     * the tree); if such a card then disappears while still in Recents
     * (swipe-away / Clear all), re-lock that app so reopening prompts.
     *
     * Guards against false re-locks (scrolling Recents): only cards
     * present at entry, only disappearance within 4s of entry, and the
     * disappearance must still hold on a confirm scan 700ms later.
     * If an OEM Recents UI hides labels, detection simply misses and
     * the app stays unlocked until screen-off -- never an early lock.
     * For Self Controller itself, LockSessionService.onTaskRemoved is
     * exact and does not depend on this heuristic.
     */
    private fun watchRecents(event: AccessibilityEvent, packageName: String) {
        val unlocked = UnlockGrace.unlockedPackages()
        if (unlocked.isEmpty()) { inRecents = false; return }
        val className = event.className?.toString()?.lowercase() ?: ""
        val recentsClass = className.contains("recent") ||
            className.contains("overview")
        // A window switch to a non-Recents SystemUI/launcher screen
        // (Home, notification shade) means we LEFT Recents: end the
        // watch without re-locking anything.
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            !recentsClass) {
            inRecents = false
            recentsBaseline = emptySet()
            return
        }
        if (!recentsClass && !inRecents) return

        val labels = unlocked.associateWith { appLabel(it).lowercase() }
        val present = recentsPresentPackages(labels)
        val now = System.currentTimeMillis()
        if (!inRecents) {
            inRecents = true
            recentsEnteredAt = now
            recentsBaseline = present
            return
        }
        if (now - recentsEnteredAt > 4_000L) return
        val vanished = recentsBaseline - present
        for (pkg in vanished) {
            handler.postDelayed({
                if (inRecents) {
                    val still = recentsPresentPackages(labels)
                    if (pkg !in still) {
                        UnlockGrace.relock(pkg)
                        recentsBaseline = recentsBaseline - pkg
                    }
                }
            }, 700L)
        }
    }

    private fun recentsPresentPackages(labels: Map<String, String>): Set<String> {
        val segs = mutableListOf<Pair<String, Boolean>>()
        val root = try { rootInActiveWindow } catch (_: Exception) { null }
        if (root != null) {
            try { collectText(root, segs, intArrayOf(0)) } catch (_: Exception) {
            } finally { root.recycle() }
        }
        val text = segs.joinToString(" ") { it.first }.lowercase()
        return labels.filterValues { it.isNotEmpty() && text.contains(it) }.keys
    }

    private fun isProtectionArmed(prefs: SharedPreferences): Boolean =
        Protection.isArmed(this)

    private fun isSelfAppInfoScreen(event: AccessibilityEvent): Boolean {
        val sb = StringBuilder()
        event.text?.forEach { sb.append(it).append(' ') }
        event.contentDescription?.let { sb.append(it).append(' ') }
        val root = rootInActiveWindow
        if (root != null) {
            val segs = mutableListOf<Pair<String, Boolean>>()
            try {
                collectText(root, segs, intArrayOf(0))
                sb.append(segs.joinToString(" ") { it.first })
            } catch (_: Exception) {
            } finally { root.recycle() }
        }
        val text = sb.toString().lowercase()
        val className = event.className?.toString()?.lowercase() ?: ""
        val mentionsSelf = text.contains(this.packageName) ||
            text.contains("self controller")
        if (!mentionsSelf) return false

        // Display over other apps detail page for this app (4.4),
        // guarded like the Accessibility toggle and Device Admin
        // pages: while armed and the overlay permission is GRANTED,
        // this page is where it would be turned off, so bounce out;
        // the PIN "Turn protection off" route is the way out. If the
        // permission is NOT granted yet, allow the page so it can be
        // turned ON (legitimate setup, like Accessibility on). The
        // detail-page toggle wording is required, so the app LIST
        // page (which also names Self Controller) is not blocked,
        // and another app's detail page never mentions self.
        val overlayDetailPage =
            (text.contains("allow display over other apps") ||
                text.contains("allow this app to display on top") ||
                text.contains("অন্য অ্যাপের উপরে দেখানোর অনুমতি")) &&
            (text.contains("display over other apps") ||
                text.contains("অন্য অ্যাপের উপরে"))
        if (overlayDetailPage) {
            return try {
                android.provider.Settings.canDrawOverlays(this)
            } catch (_: Exception) { false }
        }

        // Legitimate setup must work even if the PIN was set first.
        // Activation screens mention this app (and often its package
        // name), which the old "package name on screen = block" rule
        // caught, making Device Admin impossible to turn on. Allow the
        // activation flow only while that protection is still OFF;
        // once it is on, its deactivate/toggle screen is guarded again
        // (the PIN route in PinUnlockActivity is the way out).
        val appInfoClass = className.contains("installedappdetails") ||
            className.contains("appinfo")
        // Device Admin ACTIVATION (admin still off) is legitimate setup
        // and must never be bounced -- its explanation text often
        // contains words like "uninstall"/"deactivate", which the old
        // destructive-marker rule caught, kicking the user straight out
        // of the admin tile. Only the real App info screen is excluded.
        val adminActivation = !isDeviceAdminActive() && !appInfoClass &&
            (className.contains("deviceadmin") ||
                (text.contains("device admin") &&
                    (text.contains("activate") || text.contains("admin app"))))
        if (adminActivation) return false
        val destructive = DESTRUCTIVE_MARKERS.any { text.contains(it) } ||
            appInfoClass
        if (!destructive) {
            val adminSetup = className.contains("deviceadmin") ||
                text.contains("activate") || text.contains("device admin")
            if (adminSetup && !isDeviceAdminActive()) return false
            val accessibilitySetup = className.contains("accessibility") ||
                text.contains("accessibility")
            if (accessibilitySetup && !isAccessibilityServiceEnabled()) return false
            // This service's own toggle screen while it is ON and armed:
            // turning it off goes through the PIN route, not Settings.
            // (The accessibility list screen does not say "use ...", so
            // browsing Settings is not blocked.)
            if (text.contains("use self controller") ||
                text.contains("allow self controller")) return true
        }
        if (destructive) return true
        return APP_INFO_MARKERS.any { text.contains(it) }
    }

    private fun isDeviceAdminActive(): Boolean = try {
        val dpm = getSystemService(DEVICE_POLICY_SERVICE)
            as android.app.admin.DevicePolicyManager
        dpm.isAdminActive(
            android.content.ComponentName(this, MyDeviceAdminReceiver::class.java))
    } catch (_: Exception) { false }

    private fun isAccessibilityServiceEnabled(): Boolean = try {
        val expected = android.content.ComponentName(
            this, BlockAccessibilityService::class.java).flattenToString()
        val enabled = android.provider.Settings.Secure.getString(
            contentResolver,
            android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: ""
        enabled.split(":").any { it.equals(expected, ignoreCase = true) }
    } catch (_: Exception) { false }

    private fun blockAppInfoScreen(now: Long) {
        if (now - lastAppInfoBlockAt < 600L) return
        lastAppInfoBlockAt = now
        performGlobalAction(GLOBAL_ACTION_BACK)
        handler.postDelayed({ performGlobalAction(GLOBAL_ACTION_BACK) }, 250L)
    }

    /**
     * Breadth-first text collection: shallow nodes (search bars, titles,
     * suggestion rows) are reached before deep feed subtrees eat the
     * node budget -- depth-first with a 700 cap missed Instagram search.
     */
    private fun collectText(node: AccessibilityNodeInfo?, out: MutableList<Pair<String, Boolean>>,
                            counter: IntArray, depth: Int = 0,
                            area: Rect? = null) {
        if (node == null) return
        val queue = java.util.ArrayDeque<Pair<AccessibilityNodeInfo, Int>>()
        // Children obtained from getChild are ours to recycle; the root
        // passed in is recycled by the caller.
        queue.addLast(node to depth)
        var isRoot = true
        while (queue.isNotEmpty()) {
            val (n, d) = queue.removeFirst()
            try {
                if (counter[0]++ > MAX_NODES || out.size > 400) {
                    if (!isRoot) n.recycle()
                    // Drain/recycle the rest of the queue.
                    while (queue.isNotEmpty()) queue.removeFirst().first.recycle()
                    return
                }
                // STRICT visible-only (3.3): on-screen text nodes
                // only. No contentDescription, no hintText, no
                // off-screen/preloaded list items (bounds check),
                // no hidden/collapsed nodes.
                if (!n.isPassword && isOnScreen(n)) {
                    val txt = n.text
                    if (!txt.isNullOrBlank()) {
                        if (area != null && !n.isEditable) {
                            // 9.4 keyword path: only text actually
                            // visible inside the computed area.
                            val vis = visibleTextInArea(n, txt.toString(), area)
                            if (vis.isNotBlank()) {
                                out.add(vis to isDraftPreviewText(vis))
                                rememberMeta(vis, nodeMeta(
                                    n, txt.length, vis.length, "collectText", area))
                            }
                        } else {
                        // Judge ONLY the portion of this node that
                        // is actually on screen. A long Telegram
                        // message bubble taller than the screen
                        // used to be scanned top-to-bottom, so a
                        // word above/below the visible part (not
                        // shown to the user) still blocked.
                        val visible = visiblePortion(n, txt.toString())
                        if (visible.isNotBlank()) {
                            out.add(visible to isDraftPreviewText(visible))
                            rememberMeta(visible,
                                nodeMeta(n, txt.length, visible.length, "collectText"))
                        }
                        }
                    }
                }
                // Chat-list draft previews (5.2): Telegram draws
                // its rows itself and WhatsApp summarises the row,
                // so "Draft: Xxx" may exist ONLY in the row node's
                // contentDescription, never as a text node -- that
                // is why the preview was not detected. Extract
                // ONLY the part from the visible "Draft:" label
                // onward, and only for a node whose bounds are on
                // screen; other contentDescriptions (hidden
                // labels) stay unscanned, as before.
                if (!n.isPassword && boundsOnScreen(n) &&
                    (area == null || run {
                        val db = Rect(); n.getBoundsInScreen(db)
                        Rect.intersects(db, area)
                    })) {
                    draftPreviewSegment(n)?.let { out.add(it to true) }
                }
                if (d <= 60) {
                    for (i in 0 until n.childCount) {
                        val child = try { n.getChild(i) } catch (_: Exception) { null }
                        if (child != null) queue.addLast(child to d + 1)
                    }
                }
            } catch (_: Exception) {
            } finally {
                if (!isRoot) try { n.recycle() } catch (_: Exception) { }
                isRoot = false
            }
        }
    }

    /**
     * Clip a text node's text to the part inside the screen.
     * Fully on-screen nodes return their whole text. For a node
     * extending above/below the screen (long message bubble),
     * select only the lines whose share of the node height falls
     * inside the screen; a single wrapped paragraph is clipped
     * by character proportion instead.
     */
    private fun visiblePortion(node: AccessibilityNodeInfo, text: String): String {
        val bounds = Rect()
        node.getBoundsInScreen(bounds)
        val screenH = resources.displayMetrics.heightPixels
        if (bounds.height() <= 0 || screenH <= 0) return text
        if (bounds.top >= 0 && bounds.bottom <= screenH) return text
        val topFrac = ((0 - bounds.top).toFloat() / bounds.height())
            .coerceIn(0f, 1f)
        val bottomFrac = ((screenH - bounds.top).toFloat() / bounds.height())
            .coerceIn(0f, 1f)
        if (bottomFrac <= topFrac) return ""
        val lines = text.split("\n")
        if (lines.size >= 3) {
            val start = (topFrac * lines.size).toInt()
                .coerceIn(0, lines.size - 1)
            val end = kotlin.math.ceil(bottomFrac * lines.size).toInt()
                .coerceIn(start + 1, lines.size)
            return lines.subList(start, end).joinToString("\n")
        }
        if (text.length < 120) return text
        val start = (topFrac * text.length).toInt()
            .coerceIn(0, text.length - 1)
        val end = kotlin.math.ceil(bottomFrac * text.length).toInt()
            .coerceIn(start + 1, text.length)
        return text.substring(start, end)
    }

    /**
     * Pass 1 of the keyword scan: text of editable, focused, and
     * search-like nodes only (the search box and what was typed in it),
     * wherever they sit in the tree.
     */
    private fun collectPriorityText(node: AccessibilityNodeInfo?, out: MutableList<Pair<String, Boolean>>,
                                    counter: IntArray, area: Rect? = null) {
        if (node == null) return
        val queue = java.util.ArrayDeque<AccessibilityNodeInfo>()
        queue.addLast(node)
        var isRoot = true
        var visited = 0
        while (queue.isNotEmpty()) {
            val n = queue.removeFirst()
            try {
                if (visited++ > MAX_NODES) {
                    if (!isRoot) n.recycle()
                    while (queue.isNotEmpty()) queue.removeFirst().recycle()
                    return
                }
                val viewId = n.viewIdResourceName?.lowercase() ?: ""
                val className = n.className?.toString()?.lowercase() ?: ""
                val priority = n.isEditable || n.isFocused ||
                    className.contains("edittext") || className.contains("search") ||
                    viewId.contains("search") || viewId.contains("query") ||
                    viewId.contains("input")
                if (priority && !n.isPassword && isOnScreen(n)) {
                    n.text?.let {
                        if (it.isNotBlank()) {
                            // Editable/search text the user typed or
                            // sees in the box: whole text, as before.
                            // Non-editable priority nodes go through
                            // the same visibility rule as collectText.
                            val seg = if (area != null && !n.isEditable)
                                visibleTextInArea(n, it.toString(), area)
                            else it.toString()
                            if (seg.isNotBlank()) {
                                out.add(seg to false)
                                rememberMeta(seg, nodeMeta(
                                    n, it.length, seg.length,
                                    "collectPriorityText", area))
                            }
                        }
                    }
                }
                for (i in 0 until n.childCount) {
                    val child = try { n.getChild(i) } catch (_: Exception) { null }
                    if (child != null) queue.addLast(child)
                }
            } catch (_: Exception) {
            } finally {
                if (!isRoot) try { n.recycle() } catch (_: Exception) { }
                isRoot = false
            }
        }
    }

    private fun appLabel(packageName: String): String = try {
        val pm = packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
    } catch (_: Exception) { packageName }

    private fun showOverlay(
        suspiciousWord: String? = null, snippet: String? = null
    ) {
        if (overlayShowing) return
        overlayShowing = true
        val intent = Intent(this, BlockOverlayActivity::class.java)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        if (!suspiciousWord.isNullOrBlank()) {
            intent.putExtra(BlockOverlayActivity.EXTRA_SUSPICIOUS_WORD, suspiciousWord)
        }
        // 4.7: no matched-text snippet anywhere, by request.
        startActivity(intent)
    }

    /** Timer block: bounce home every open; notify once per block period. */
    private fun triggerTimerBlock(packageName: String, blockedUntil: Long, now: Long) {
        performGlobalAction(GLOBAL_ACTION_HOME)
        if (lastTimerNotifiedUntil[packageName] != blockedUntil) {
            lastTimerNotifiedUntil[packageName] = blockedUntil
            NotificationHelper.showBlockedNotification(
                this, appLabel(packageName), packageName,
                reason = "App blocked by timer")
        }
        showOverlay()
    }

    /**
     * One-time 3.2 migration: the removed 3-strike rule stored its
     * 1-hour auto-blocks in the same BlockTimerStore map as manual
     * timers, with no marker telling them apart. A strike block
     * always expires within 60 minutes of being set, so on first
     * run of 3.2 clear every finite timer expiring within the next
     * 65 minutes (currently auto-blocked apps are freed at once)
     * and all strike counters. Permanent (MAX_VALUE) and longer
     * manual timers stay. A manual timer with under 65 minutes
     * left at upgrade time is cleared once too -- unavoidable
     * without a marker, and the user asked for auto-blocks off.
     */
    private fun clearLegacyStrikeBlocks(prefs: SharedPreferences) {
        if (prefs.getBoolean("strike_escalation_removed_v32", false)) return
        val now = System.currentTimeMillis()
        val editor = prefs.edit()
        for (key in prefs.all.keys) {
            if (key.startsWith("strike_")) editor.remove(key)
        }
        val kept = BlockTimerStore.getAllBlocked(prefs).filter {
            it.value == Long.MAX_VALUE || it.value > now + 65L * 60_000L
        }
        val encoded = kept.entries.joinToString(";") { "${it.key}=${it.value}" }
        editor.putString("block_until_map", encoded)
        editor.putBoolean("strike_escalation_removed_v32", true)
        editor.apply()
    }

    private fun triggerBlock(
        packageName: String, prefs: SharedPreferences, now: Long,
        suspiciousWord: String? = null, snippet: String? = null,
        typed: Boolean = false, bypassGrace: Boolean = false
    ) {
        // Draft-word grace (5.2). See the state fields above.
        val word = suspiciousWord?.lowercase() ?: ""
        if (!bypassGrace && word.isNotEmpty()) {
            if (now < graceUntil && packageName == gracePackage) {
                if (word == graceWord) {
                    // The graced draft word itself, including
                    // text-change events while deleting it.
                    return
                }
                // A different adult word during grace: no grace.
                handler.removeCallbacks(graceCheck)
                graceWord = ""; gracePackage = ""; graceUntil = 0L
            } else if (!typed &&
                word == lastKeywordBlockWord &&
                packageName == lastKeywordBlockPackage &&
                (draftPreviewArmed ||
                    (draftGraceLeftApp &&
                        now - lastKeywordBlockAt >= 3_000L)) &&
                !(word == graceCooldownWord &&
                    packageName == graceCooldownPackage &&
                    now < graceCooldownUntil)) {
                // Same word, same app, detected again after a
                // first block (or a list-preview warning):
                // 3 seconds to delete the draft or leave.
                startDraftGrace(packageName, word, now)
                return
            }
        }
        if (word.isNotEmpty()) {
            appendKeywordLog(packageName, suspiciousWord ?: word, snippet, typed)
            lastKeywordBlockWord = word
            lastKeywordBlockPackage = packageName
            lastKeywordBlockAt = now
            draftGraceLeftApp = false
            draftPreviewArmed = false
        }
        val lastNotified = lastNotifiedAt[packageName] ?: 0L
        if (now - lastNotified > NOTIFY_COOLDOWN_MS) {
            lastNotifiedAt[packageName] = now
            NotificationHelper.showBlockedNotification(
                this, appLabel(packageName), packageName, suspiciousWord)
            // NO strike escalation (removed in 3.2 at the user's
            // order): repeated keyword blocks must never turn into
            // a timed auto-block of the app. A block is only the
            // overlay/notification for that moment. The manual
            // Block Apps timer the user sets themselves is a
            // separate feature and is untouched.
        }
        if (now - lastOverlayAt < OVERLAY_COOLDOWN_MS && !overlayShowing) {
            // Re-check shortly instead of dropping the block: a static
            // screen may produce no further accessibility events.
            handler.postDelayed({
                if (lastForegroundPackage == packageName) {
                    lastOverlayAt = System.currentTimeMillis()
                    performGlobalAction(GLOBAL_ACTION_HOME)
                    showOverlay(suspiciousWord, snippet)
                }
            }, OVERLAY_COOLDOWN_MS)
            return
        }
        lastOverlayAt = now
        performGlobalAction(GLOBAL_ACTION_HOME)
        showOverlay(suspiciousWord, snippet)
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        if (instance === this) instance = null
        try {
            cameraManager?.unregisterAvailabilityCallback(cameraAvailabilityCallback)
        } catch (_: Throwable) { }
        cameraManager = null
        synchronized(unavailableCameras) {
            unavailableCameras.clear()
            cameraInUse = false
        }
        ImageScanning.setRunning(this, false)
        screenOffReceiver?.let { try { unregisterReceiver(it) } catch (_: Exception) {} }
        handler.removeCallbacksAndMessages(null)
        try { imageExecutor.shutdownNow() } catch (_: Throwable) { }
        try { screenshotExecutor.shutdownNow() } catch (_: Throwable) { }
        super.onDestroy()
    }
}
