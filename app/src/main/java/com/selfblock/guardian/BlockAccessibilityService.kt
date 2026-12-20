package com.selfblock.guardian

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class BlockAccessibilityService : AccessibilityService() {

    companion object {
        // Unlock session lives in UnlockGrace (60s after leaving foreground,
        // cleared on screen off) so unlocking actually sticks.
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
        @Volatile var overlayShowing = false
        private val lastNotifiedAt = mutableMapOf<String, Long>()
        private val lastTimerNotifiedUntil = mutableMapOf<String, Long>()
        private const val NOTIFY_COOLDOWN_MS = 60_000L
        private const val SCAN_INTERVAL_MS = 350L
        private const val OVERLAY_COOLDOWN_MS = 1_500L
        private const val MAX_NODES = 700
        private const val MAX_CHARS = 24_000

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
    private var promptingForPackage: String
        get() = promptingForPackageStatic
        set(v) { promptingForPackageStatic = v }
    private var screenOffReceiver: android.content.BroadcastReceiver? = null
    private var lastScanTime = 0L
    private var lastOverlayAt = 0L
    private var lastAppInfoBlockAt = 0L
    private val handler = Handler(Looper.getMainLooper())

    override fun onServiceConnected() {
        super.onServiceConnected()
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: android.content.Context?, i: android.content.Intent?) {
                // Screen off ends every App Lock unlock session.
                UnlockGrace.clearAll()
                promptingForPackage = ""
            }
        }
        screenOffReceiver = receiver
        registerReceiver(receiver, android.content.IntentFilter(android.content.Intent.ACTION_SCREEN_OFF))
        NotificationHelper.checkPermissionWarnings(this)
        handler.postDelayed(permissionCheckLoop, 5 * 60_000L)
    }

    private val permissionCheckLoop = object : Runnable {
        override fun run() {
            NotificationHelper.checkPermissionWarnings(this@BlockAccessibilityService)
            handler.postDelayed(this, 5 * 60_000L)
        }
    }

    private fun isTransientPackage(pkg: String): Boolean {
        // Keyboard, SystemUI, recents etc. must never end an unlock session
        // or count as "leaving" the locked app.
        val p = pkg.lowercase()
        // NOTE: this app itself is deliberately NOT transient. Going into
        // Self Controller is leaving the locked app, so its 60s unlock
        // session must start expiring then (old bug: it never expired).
        return p == "com.android.systemui" || p.contains("inputmethod") ||
            p.contains("keyboard") || p.contains("gboard") || p.contains("swiftkey")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        val packageName = event.packageName?.toString() ?: ""
        if (packageName.isEmpty() || isTransientPackage(packageName)) return
        val prefs = getSharedPreferences("guardian_prefs", MODE_PRIVATE)
        val now = System.currentTimeMillis()

        if (packageName != lastForegroundPackage) {
            // Leaving an unlocked app starts its 60s grace clock (stamped
            // once in onLeave); returning within that window does not
            // re-prompt, returning after it does -- even if the time away
            // was spent inside this app itself.
            if (lastForegroundPackage.isNotEmpty()) UnlockGrace.onLeave(lastForegroundPackage)
            if (promptingForPackage.isNotEmpty() && promptingForPackage != packageName &&
                !UnlockGrace.isUnlocked(promptingForPackage)) {
                // user went elsewhere without unlocking: allow a fresh prompt later
                promptingForPackage = ""
            }
            lastForegroundPackage = packageName
            lastScanTime = 0L
            prefs.edit().putString("foreground_package", packageName).apply()
        } else {
            UnlockGrace.touch(packageName)
        }

        if (packageName == this.packageName) return // never scan/prompt ourselves

        // App info / uninstall guard. Only while protection is armed (setup
        // PIN set); PinUnlockActivity removes the PIN before opening
        // Settings, which disarms this guard for the legitimate flow.
        if (packageName in SETTINGS_PACKAGES) {
            if (isProtectionArmed(prefs) && isSelfAppInfoScreen(event)) {
                blockAppInfoScreen(now)
            }
            return // never keyword-scan Settings; other screens untouched
        }

        if (packageName == "com.android.systemui") return

        // Timer block first, and for every app the picker offers
        // (including banking/crypto): picker and enforcement must agree.
        // No grace, no cooldown on a window switch: every open until
        // expiry bounces home, from launcher or Recents alike.
        val blockedUntil = BlockTimerStore.getBlockedUntil(prefs, packageName)
        if (blockedUntil == Long.MAX_VALUE || blockedUntil > now) {
            triggerTimerBlock(packageName, blockedUntil, now); return
        }

        if (ExcludedApps.isExcludedFromAppLock(this, packageName)) {
            // Clean any stale saved lock for an excluded app so the picker
            // state and enforcement agree even before the picker is opened.
            val saved = prefs.getStringSet("applock_enabled_packages", emptySet()) ?: emptySet()
            if (saved.contains(packageName)) {
                prefs.edit().putStringSet(
                    "applock_enabled_packages", saved - packageName).apply()
            }
            return
        }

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
        // In the locked app and still within grace: active use again.
        if (lockedApps.contains(packageName)) UnlockGrace.onForeground(packageName)

        // Keyword scan. System apps are NOT skipped: browsers are usually
        // system/updated-system apps, skipping them broke detection.
        val isWindowSwitch = event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        val eventText = buildString {
            event.text?.forEach { append(it).append(' ') }
            event.contentDescription?.let { append(it) }
        }
        if (eventText.isNotBlank() &&
            (KeywordBlocklist.textContainsBlockedTerm(eventText) ||
                CustomBlocklist.containsBlocked(prefs, eventText))) {
            triggerBlock(packageName, prefs, now); return
        }
        if (!isWindowSwitch && now - lastScanTime < SCAN_INTERVAL_MS) return
        lastScanTime = now

        val root: AccessibilityNodeInfo = rootInActiveWindow ?: return
        try {
            val rootPkg = root.packageName?.toString()
            if (rootPkg != null && rootPkg != packageName) return
            val screenText = StringBuilder()
            collectText(root, screenText, intArrayOf(0))
            val combined = "$packageName $screenText"
            if (KeywordBlocklist.textContainsBlockedTerm(combined) ||
                CustomBlocklist.containsBlocked(prefs, combined)) {
                triggerBlock(packageName, prefs, now)
            }
        } catch (_: Exception) {
        } finally { root.recycle() }
    }

    private fun isProtectionArmed(prefs: SharedPreferences): Boolean =
        prefs.getString("pin_hash", null) != null

    private fun isSelfAppInfoScreen(event: AccessibilityEvent): Boolean {
        val sb = StringBuilder()
        event.text?.forEach { sb.append(it).append(' ') }
        event.contentDescription?.let { sb.append(it).append(' ') }
        val root = rootInActiveWindow
        if (root != null) {
            try { collectText(root, sb, intArrayOf(0)) } catch (_: Exception) {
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

    private fun collectText(node: AccessibilityNodeInfo?, out: StringBuilder,
                            counter: IntArray, depth: Int = 0) {
        if (node == null || depth > 40) return
        if (counter[0]++ > MAX_NODES || out.length > MAX_CHARS) return
        try {
            if (!node.isPassword) {
                node.text?.let { out.append(it).append(' ') }
                node.contentDescription?.let { out.append(it).append(' ') }
                node.hintText?.let { out.append(it).append(' ') }
                node.viewIdResourceName?.substringAfter('/')?.let { out.append(it).append(' ') }
            }
            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                try { collectText(child, out, counter, depth + 1) }
                finally { child.recycle() }
                if (counter[0] > MAX_NODES || out.length > MAX_CHARS) return
            }
        } catch (_: Exception) { }
    }

    private fun appLabel(packageName: String): String = try {
        val pm = packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
    } catch (_: Exception) { packageName }

    private fun showOverlay() {
        if (overlayShowing) return
        overlayShowing = true
        val intent = Intent(this, BlockOverlayActivity::class.java)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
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

    private fun triggerBlock(packageName: String, prefs: SharedPreferences, now: Long) {
        val lastNotified = lastNotifiedAt[packageName] ?: 0L
        if (now - lastNotified > NOTIFY_COOLDOWN_MS) {
            lastNotifiedAt[packageName] = now
            NotificationHelper.showBlockedNotification(
                this, appLabel(packageName), packageName)
            val strikeKey = "strike_$packageName"
            val strikes = prefs.getInt(strikeKey, 0) + 1
            if (strikes >= 3) {
                BlockTimerStore.setBlockedUntil(prefs, packageName, now + 60L * 60_000L)
                prefs.edit().putInt(strikeKey, 0).apply()
            } else {
                prefs.edit().putInt(strikeKey, strikes).apply()
            }
        }
        if (now - lastOverlayAt < OVERLAY_COOLDOWN_MS && !overlayShowing) {
            // Re-check shortly instead of dropping the block: a static
            // screen may produce no further accessibility events.
            handler.postDelayed({
                if (lastForegroundPackage == packageName) {
                    lastOverlayAt = System.currentTimeMillis()
                    performGlobalAction(GLOBAL_ACTION_HOME)
                    showOverlay()
                }
            }, OVERLAY_COOLDOWN_MS)
            return
        }
        lastOverlayAt = now
        performGlobalAction(GLOBAL_ACTION_HOME)
        showOverlay()
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        screenOffReceiver?.let { try { unregisterReceiver(it) } catch (_: Exception) {} }
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}
