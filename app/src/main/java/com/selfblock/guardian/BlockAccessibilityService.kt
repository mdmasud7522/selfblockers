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
        private val lastNotifiedAt = mutableMapOf<String, Long>()
        private const val NOTIFY_COOLDOWN_MS = 8_000L
        private const val SCAN_INTERVAL_MS = 350L
        private const val OVERLAY_COOLDOWN_MS = 3_000L
        private const val MAX_NODES = 700
        private const val MAX_CHARS = 24_000

        private val SETTINGS_PACKAGES = setOf(
            "com.android.settings", "com.samsung.android.settings",
            "com.miui.securitycenter", "com.coloros.safecenter",
            "com.oppo.safecenter", "com.vivo.permissionmanager",
            "com.huawei.systemmanager", "com.oneplus.settings",
            "com.google.android.packageinstaller", "com.android.packageinstaller",
            "com.miui.packageinstaller", "com.samsung.android.packageinstaller"
        )

        private val APP_INFO_MARKERS = listOf(
            "app info", "uninstall", "force stop", "deactivate",
            "device admin", "storage & cache", "mobile data & wi-fi",
            "অ্যাপের তথ্য", "আনইনস্টল", "জোর করে বন্ধ"
        )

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
    }

    private fun isTransientPackage(pkg: String): Boolean {
        // Keyboard, SystemUI, recents etc. must never end an unlock session
        // or count as "leaving" the locked app.
        val p = pkg.lowercase()
        return p == "com.android.systemui" || p.contains("inputmethod") ||
            p.contains("keyboard") || p.contains("gboard") || p.contains("swiftkey") ||
            p == this.packageName
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        val packageName = event.packageName?.toString() ?: ""
        if (packageName.isEmpty() || isTransientPackage(packageName)) return
        val prefs = getSharedPreferences("guardian_prefs", MODE_PRIVATE)
        val now = System.currentTimeMillis()

        if (packageName != lastForegroundPackage) {
            // Leaving an unlocked app only starts its 60s grace clock;
            // returning within that window does not re-prompt.
            if (lastForegroundPackage.isNotEmpty()) UnlockGrace.touch(lastForegroundPackage)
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
        if (ExcludedApps.isExcluded(this, packageName)) return

        val lockedApps = prefs.getStringSet("applock_enabled_packages", emptySet()) ?: emptySet()
        if (lockedApps.contains(packageName) && !UnlockGrace.isUnlocked(packageName)) {
            if (promptingForPackage != packageName) {
                promptingForPackage = packageName
                val intent = Intent(this, AppLockPromptActivity::class.java)
                intent.putExtra(AppLockPromptActivity.EXTRA_PACKAGE, packageName)
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                startActivity(intent)
            }
            return
        }
        if (promptingForPackage == packageName) promptingForPackage = ""

        val blockedUntil = BlockTimerStore.getBlockedUntil(prefs, packageName)
        if (blockedUntil == Long.MAX_VALUE || blockedUntil > now) {
            triggerBlock(packageName, prefs, now); return
        }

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
        if (text.contains(this.packageName)) return true
        if (!text.contains("self controller")) return false
        return APP_INFO_MARKERS.any { text.contains(it) }
    }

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

    private fun triggerBlock(packageName: String, prefs: SharedPreferences, now: Long) {
        val lastNotified = lastNotifiedAt[packageName] ?: 0L
        if (now - lastNotified > NOTIFY_COOLDOWN_MS) {
            lastNotifiedAt[packageName] = now
            val label = try {
                val pm = packageManager
                pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
            } catch (_: Exception) { packageName }
            NotificationHelper.showBlockedNotification(this, label)
            val strikeKey = "strike_$packageName"
            val strikes = prefs.getInt(strikeKey, 0) + 1
            if (strikes >= 3) {
                BlockTimerStore.setBlockedUntil(prefs, packageName, now + 60L * 60_000L)
                prefs.edit().putInt(strikeKey, 0).apply()
            } else {
                prefs.edit().putInt(strikeKey, strikes).apply()
            }
        }
        if (now - lastOverlayAt < OVERLAY_COOLDOWN_MS) return
        lastOverlayAt = now
        val intent = Intent(this, BlockOverlayActivity::class.java)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        startActivity(intent)
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        screenOffReceiver?.let { try { unregisterReceiver(it) } catch (_: Exception) {} }
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}
