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
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.graphics.Bitmap
import android.os.Build
import android.view.Display
import android.widget.Toast
import java.util.concurrent.Executors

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
    // Recents task-removal watch (best-effort, see watchRecents).
    private var recentsBaseline: Set<String> = emptySet()
    private var recentsEnteredAt = 0L
    private var inRecents = false

    // --- Image scanning via Accessibility screenshot (3.5) ---
    // No screencast/MediaProjection: takeScreenshot() needs no
    // consent dialog, shows no cast icon or capture notification,
    // and keeps working while the phone screen-records.
    private val imageExecutor = Executors.newSingleThreadExecutor()
    @Volatile private var nsfwClassifier: NsfwClassifier? = null
    @Volatile private var nsfwLoading = false
    @Volatile private var screenshotInFlight = false
    private var lastImageBlockAt = 0L
    private var nextScreenshotDelayMs = 2_000L
    @Volatile private var screenshotAccessErrorShown = false

    // --- Lock-icon auto-hide during camera / permission (3.8) ---
    // Identity-verification flows in websites/apps refuse to open
    // the camera, or ignore taps, while any overlay is on screen.
    // So while another app holds a camera, a permission dialog is
    // foreground, or a camera app is foreground, the scanning lock
    // icon hides itself and classification pauses (a face/ID being
    // verified is never screenshot-classified). Scanning stays ON;
    // the icon returns at its saved draggable position afterwards.
    // Our own app never opens the camera (accessibility screenshot
    // is not camera use), so an unavailable camera means another
    // app is using it.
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
                updateIconSuppression()
            }
            override fun onCameraAvailable(cameraId: String) {
                synchronized(unavailableCameras) {
                    unavailableCameras.remove(cameraId)
                    cameraInUse = unavailableCameras.isNotEmpty()
                }
                updateIconSuppression()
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
            // loop still hides the icon for camera/permission apps.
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

    // --- In-app site-permission dialogs (3.9) ---
    // Chrome shows its OWN site-permission dialog (foreground stays
    // Chrome, camera not yet opened), so neither the camera callback
    // nor the permissioncontroller check above ever fires -- and
    // Chrome refuses to even ask while an overlay exists: "This site
    // can't ask for your permission. Close any bubbles or overlays
    // from other apps. Then, try again." (user video, online-
    // camera.com). The lock icon is now a trusted accessibility
    // overlay, which should not trigger that refusal; as a second
    // layer, when visible dialog text like that appears we hide the
    // icon at once so "Try again" / Allow works, and restore it
    // shortly after the dialog text is gone. Strong dialog phrases
    // only, so an ordinary page mentioning a camera never hides it.
    @Volatile private var permissionDialogVisible = false
    @Volatile private var permissionDialogSeenAt = 0L

    private fun isPermissionDialogText(raw: String): Boolean {
        val t = raw.lowercase()
        if (t.contains("can't ask for your permission") ||
            t.contains("can’t ask for your permission") ||
            t.contains("close any bubbles or overlays") ||
            t.contains("allow while visiting the site") ||
            t.contains("wants to use your camera") ||
            t.contains("wants to use your microphone") ||
            t.contains("wants to know your location") ||
            t.contains("আপনার ক্যামেরা ব্যবহার করতে চায়") ||
            t.contains("ক্যামেরা ব্যবহারের অনুমতি") ||
            t.contains("অনুমতি চাইতে পারছে না")) return true
        return t.contains("wants to") &&
            (t.contains("camera") || t.contains("microphone")) &&
            (t.contains("allow") || t.contains("permission"))
    }

    /** Feed visible segments here; returns true if dialog seen. */
    private fun notePermissionDialogText(segments: List<String>): Boolean {
        val seen = segments.any { isPermissionDialogText(it) } ||
            isPermissionDialogText(segments.joinToString(" "))
        if (seen) {
            permissionDialogSeenAt = System.currentTimeMillis()
            if (!permissionDialogVisible) {
                permissionDialogVisible = true
                updateIconSuppression()
            }
        }
        return seen
    }

    /** Recompute whether the lock icon must step aside right now. */
    private fun updateIconSuppression() {
        val fg = lastForegroundPackage
        val suppressed = cameraInUse ||
            permissionDialogVisible ||
            isPermissionOrInstallerPackage(fg) ||
            isCameraAppPackage(fg)
        ImageScanning.setIconSuppressed(this, suppressed)
    }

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
        if (!ImageScanning.isEnabled(this)) {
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
        imageExecutor.execute {
            try {
                val c = NsfwClassifier(applicationContext)
                if (c.isReady()) {
                    nsfwClassifier = c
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
                ImageScanning.recordError(this, "model: ${t.javaClass.simpleName}: ${t.message}")
                handler.post { ImageScanning.setRunning(this, false) }
            } finally {
                nsfwLoading = false
            }
        }
    }

    private fun imageScanTick() {
        // Fallback recompute every tick, in case a camera callback or
        // a foreground event was missed.
        if (permissionDialogVisible &&
            System.currentTimeMillis() - permissionDialogSeenAt > 1_000L) {
            // Dialog may be gone with no further events: re-read the
            // visible text; restore only if it really disappeared.
            val segs = collectVisibleSegments(lastForegroundPackage)
            if (!notePermissionDialogText(segs)) {
                permissionDialogVisible = false
            }
        }
        updateIconSuppression()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        // Camera in use (e.g. identity verification): pause
        // classification entirely, resume when it is released.
        if (cameraInUse) return
        if (!ImageScanning.isEnabled(this)) {
            if (ImageScanning.isRunning) ImageScanning.setRunning(this, false)
            return
        }
        val model = nsfwClassifier
        if (model == null || !model.isReady()) {
            loadNsfwModelAsync()
            return
        }
        if (!ImageScanning.isRunning && !screenshotAccessErrorShown) refreshImageScanning()
        if (screenshotInFlight || overlayShowing || promptShowing) return
        // Never scan banking/financial/crypto, our own app, SystemUI,
        // Settings or the launcher: no screenshot is even taken.
        val fg = lastForegroundPackage
        if (fg.isEmpty() || fg == packageName || fg == "com.android.systemui" ||
            fg in SETTINGS_PACKAGES || ExcludedApps.isScanExcluded(this, fg) ||
            isPermissionOrInstallerPackage(fg) || isCameraAppPackage(fg)) return
        screenshotInFlight = true
        try {
            takeScreenshot(
                Display.DEFAULT_DISPLAY, imageExecutor,
                object : TakeScreenshotCallback {
                    override fun onSuccess(result: ScreenshotResult) {
                        try { classifyScreenshot(result, model, fg) }
                        catch (_: Throwable) { }
                        finally { screenshotInFlight = false }
                    }
                    override fun onFailure(errorCode: Int) {
                        screenshotInFlight = false
                        // 3 = interval too short: Android rate-limits
                        // accessibility screenshots, so back off.
                        // 6 = secure window: skip quietly, next tick
                        // may be a normal screen again.
                        nextScreenshotDelayMs =
                            if (errorCode == 3) 3_500L else 2_000L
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
        nextScreenshotDelayMs = 2_000L
        val hardware = Bitmap.wrapHardwareBuffer(result.hardwareBuffer, result.colorSpace)
        try {
            // Hardware bitmaps cannot be read pixel-by-pixel; copy to
            // a software bitmap first. This also drops any secure
            // content Android blanked out.
            val bitmap = hardware?.copy(Bitmap.Config.ARGB_8888, false) ?: return
            try {
                if (isMostlyBlack(bitmap)) return
                val score = model.classifyScreen(bitmap) ?: return
                val now = System.currentTimeMillis()
                if (score >= NsfwClassifier.BLOCK_THRESHOLD &&
                    now - lastImageBlockAt > 10_000L &&
                    fg == lastForegroundPackage) {
                    lastImageBlockAt = now
                    handler.post {
                        try {
                            val label = try {
                                val info = packageManager.getApplicationInfo(fg, 0)
                                packageManager.getApplicationLabel(info).toString()
                            } catch (_: Throwable) { fg }
                            NotificationHelper.showBlockedNotification(
                                this, label, fg)
                        } catch (_: Throwable) { }
                        val intent = Intent(this, BlockOverlayActivity::class.java)
                        intent.putExtra(BlockOverlayActivity.EXTRA_BLOCK_REASON,
                            "Adult image blocked by Self Controller.")
                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        startActivity(intent)
                    }
                }
            } finally {
                bitmap.recycle()
            }
        } finally {
            try { result.hardwareBuffer.close() } catch (_: Throwable) { }
            try { hardware?.recycle() } catch (_: Throwable) { }
        }
    }

    private fun isMostlyBlack(bitmap: Bitmap): Boolean {
        // Secure/blank frames come back black; classifying them only
        // wastes battery and can score oddly.
        var sum = 0L; var count = 0
        val stepX = (bitmap.width / 16).coerceAtLeast(1)
        val stepY = (bitmap.height / 16).coerceAtLeast(1)
        var y = stepY / 2
        while (y < bitmap.height) {
            var x = stepX / 2
            while (x < bitmap.width) {
                val px = bitmap.getPixel(x, y)
                sum += ((px shr 16) and 0xFF) + ((px shr 8) and 0xFF) + (px and 0xFF)
                count++
                x += stepX
            }
            y += stepY
        }
        return count == 0 || sum / count < 6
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
        ImageScanning.registerOverlayHost(this)
        // Scanning preference persists across reboot/service restart:
        // if it was on, it resumes here with no consent dialog.
        refreshImageScanning()
        handler.postDelayed(imageScanLoop, 2_000L)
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
            if (promptingForPackage.isNotEmpty() && promptingForPackage != packageName &&
                !UnlockGrace.isUnlocked(promptingForPackage)) {
                promptingForPackage = ""
            }
            lastForegroundPackage = packageName
            lastScanTime = 0L
            prefs.edit().putString("foreground_package", packageName).apply()
            // Permission dialog / camera app came or went: hide or
            // restore the scanning lock icon right away.
            updateIconSuppression()
        }

        if (packageName == this.packageName) return // never scan/prompt ourselves

        // App info / uninstall guard (unchanged).
        if (packageName in SETTINGS_PACKAGES) {
            if (isProtectionArmed(prefs) && isSelfAppInfoScreen(event)) {
                blockAppInfoScreen(now)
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

        // SCANNING exclusion (banking/financial/crypto/notes/launcher):
        // no keyword scan at all while such an app is foreground. This
        // is checked AFTER timer+lock enforcement above, on purpose.
        if (ExcludedApps.isScanExcluded(this, packageName)) return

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
        val immediateSegments = mutableListOf<String>()
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED) {
            event.text?.forEach { t ->
                if (t.isNotBlank()) immediateSegments.add(t.toString())
            }
        }
        val source = try { event.source } catch (_: Exception) { null }
        if (source != null) {
            try {
                if (!source.isPassword && source.isEditable &&
                    isOnScreen(source)) {
                    source.text?.let {
                        if (it.isNotBlank()) immediateSegments.add(it.toString())
                    }
                }
            } catch (_: Exception) {
            } finally { source.recycle() }
        }
        // Site-permission dialog appearing (Chrome's own dialog):
        // hide the lock icon immediately, before any keyword scan.
        event.text?.let { texts ->
            notePermissionDialogText(texts.map { it.toString() })
        }
        for (segment in immediateSegments) {
            val term = KeywordBlocklist.matchedTerm(segment)
                ?: CustomBlocklist.matchedTerm(prefs, segment)
            if (term != null) {
                triggerBlock(packageName, prefs, now, term, segment); return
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
        // Permission dialog on screen: step the lock icon aside so
        // Allow / Try again is not refused for an overlay.
        notePermissionDialogText(segments)
        // Match per visible node segment, never across nodes, and
        // remember the exact segment for the overlay/notification
        // diagnostic (on-device only).
        for (segment in segments.distinct()) {
            val term = KeywordBlocklist.matchedTerm(segment)
                ?: CustomBlocklist.matchedTerm(prefs, segment)
            if (term != null) {
                triggerBlock(packageName, prefs, now, term, segment)
                return
            }
        }
    }

    /** Visible text segments of the foreground app's active window. */
    private fun collectVisibleSegments(packageName: String): List<String> {
        val segments = mutableListOf<String>()
        val counter = intArrayOf(0)
        val roots = mutableListOf<AccessibilityNodeInfo>()
        try {
            val wins = try { windows } catch (_: Exception) { null }
            if (!wins.isNullOrEmpty()) {
                for (w in wins) {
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
                    roots.add(root)
                }
            }
            if (roots.isEmpty()) {
                val active = rootInActiveWindow
                if (active != null &&
                    active.packageName?.toString() == packageName) {
                    roots.add(active)
                } else {
                    active?.recycle()
                }
            }
            for (root in roots) collectPriorityText(root, segments, counter)
            for (root in roots) collectText(root, segments, counter)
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
        val segs = mutableListOf<String>()
        val root = try { rootInActiveWindow } catch (_: Exception) { null }
        if (root != null) {
            try { collectText(root, segs, intArrayOf(0)) } catch (_: Exception) {
            } finally { root.recycle() }
        }
        val text = segs.joinToString(" ").lowercase()
        return labels.filterValues { it.isNotEmpty() && text.contains(it) }.keys
    }

    private fun isProtectionArmed(prefs: SharedPreferences): Boolean =
        prefs.getString("pin_hash", null) != null

    private fun isSelfAppInfoScreen(event: AccessibilityEvent): Boolean {
        val sb = StringBuilder()
        event.text?.forEach { sb.append(it).append(' ') }
        event.contentDescription?.let { sb.append(it).append(' ') }
        val root = rootInActiveWindow
        if (root != null) {
            val segs = mutableListOf<String>()
            try {
                collectText(root, segs, intArrayOf(0))
                sb.append(segs.joinToString(" "))
            } catch (_: Exception) {
            } finally { root.recycle() }
        }
        val text = sb.toString().lowercase()
        val className = event.className?.toString()?.lowercase() ?: ""
        val mentionsSelf = text.contains(this.packageName) ||
            text.contains("self controller")
        if (!mentionsSelf) return false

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
    private fun collectText(node: AccessibilityNodeInfo?, out: MutableList<String>,
                            counter: IntArray, depth: Int = 0) {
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
                    if (!txt.isNullOrBlank()) out.add(txt.toString())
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
     * Pass 1 of the keyword scan: text of editable, focused, and
     * search-like nodes only (the search box and what was typed in it),
     * wherever they sit in the tree.
     */
    private fun collectPriorityText(node: AccessibilityNodeInfo?, out: MutableList<String>,
                                    counter: IntArray) {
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
                        if (it.isNotBlank()) out.add(it.toString())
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
        if (!snippet.isNullOrBlank()) {
            intent.putExtra(
                BlockOverlayActivity.EXTRA_MATCHED_SNIPPET,
                snippet.trim().take(80))
        }
        startActivity(intent)
    }

    /** Timer block: bounce home every open; notify once per block period. */
    private fun triggerTimerBlock(packageName: String, blockedUntil: Long, now: Long) {
        performGlobalAction(GLOBAL_ACTION_HOME)
        if (lastTimerNotifiedUntil[packageName] != blockedUntil) {
            lastTimerNotifiedUntil[packageName] = blockedUntil
            NotificationHelper.showBlockedNotification(
                this, appLabel(packageName), packageName)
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
        suspiciousWord: String? = null, snippet: String? = null
    ) {
        val lastNotified = lastNotifiedAt[packageName] ?: 0L
        if (now - lastNotified > NOTIFY_COOLDOWN_MS) {
            lastNotifiedAt[packageName] = now
            NotificationHelper.showBlockedNotification(
                this, appLabel(packageName), packageName, suspiciousWord, snippet)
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
        super.onDestroy()
    }
}
