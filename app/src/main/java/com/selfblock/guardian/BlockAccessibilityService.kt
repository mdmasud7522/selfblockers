package com.selfblock.guardian

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.SharedPreferences
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class BlockAccessibilityService : AccessibilityService() {

    companion object {
        private val unlockedApps = mutableSetOf<String>()
        private val lastNotifiedAt = mutableMapOf<String, Long>()
        private const val NOTIFY_COOLDOWN_MS = 8_000L
        private const val SCAN_INTERVAL_MS = 1_200L

        fun markUnlocked(packageName: String) {
            unlockedApps.add(packageName)
        }
    }

    private var lastForegroundPackage: String = ""
    private var promptingForPackage: String = ""
    private var lastScanTime: Long = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        val packageName = event.packageName?.toString() ?: ""
        if (packageName.isEmpty() || packageName == this.packageName) return

        val prefs = getSharedPreferences("guardian_prefs", MODE_PRIVATE)

        if (packageName != lastForegroundPackage) {
            if (lastForegroundPackage.isNotEmpty()) {
                unlockedApps.remove(lastForegroundPackage)
            }
            lastForegroundPackage = packageName
        }

        // Never scan or block the home launcher, or the fixed excluded-apps list.
        if (ExcludedApps.isExcluded(this, packageName)) return

        // --- App Lock check (cheap, runs on every event) ---
        val lockedApps = prefs.getStringSet("applock_enabled_packages", emptySet()) ?: emptySet()
        if (lockedApps.contains(packageName) && !unlockedApps.contains(packageName)) {
            if (promptingForPackage != packageName) {
                promptingForPackage = packageName
                val intent = Intent(this, AppLockPromptActivity::class.java)
                intent.putExtra(AppLockPromptActivity.EXTRA_PACKAGE, packageName)
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                startActivity(intent)
            }
            return
        }
        if (promptingForPackage == packageName) {
            promptingForPackage = ""
        }

        // --- Block-for-timer check (cheap, runs on every event) ---
        val blockedUntil = BlockTimerStore.getBlockedUntil(prefs, packageName)
        val now = System.currentTimeMillis()
        if (blockedUntil == Long.MAX_VALUE || blockedUntil > now) {
            triggerBlock(packageName, prefs, now)
            return
        }
        // System apps (launcher, System UI, etc.) never carry adult content — skip them entirely.
        if (ExcludedApps.isSystemApp(this, packageName)) return
        // --- Keyword/content scan (expensive — throttled) ---
        // Window-state-changed (actual app/screen switch) always scans right away.
        // Other event types (scrolling, text changing) are throttled so the
        // phone doesn't lag from scanning dozens of times per second.
        val isWindowSwitch = event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        if (!isWindowSwitch && now - lastScanTime < SCAN_INTERVAL_MS) return
        lastScanTime = now

        val root: AccessibilityNodeInfo = rootInActiveWindow ?: return
        try {
            val screenText = StringBuilder()
            collectText(root, screenText)
            val combined = "$packageName ${screenText}"
            if (KeywordBlocklist.textContainsBlockedTerm(combined) ||
                CustomBlocklist.containsBlocked(prefs, combined)
            ) {
                triggerBlock(packageName, prefs, now)
            }
        } finally {
            root.recycle()
        }
    }

    private fun collectText(node: AccessibilityNodeInfo?, out: StringBuilder, depth: Int = 0) {
        if (node == null || depth > 40) return
        node.text?.let { out.append(it).append(' ') }
        node.contentDescription?.let { out.append(it).append(' ') }
        for (i in 0 until node.childCount) {
            collectText(node.getChild(i), out, depth + 1)
        }
    }

    private fun triggerBlock(packageName: String, prefs: SharedPreferences, now: Long) {
        val lastNotified = lastNotifiedAt[packageName] ?: 0L
        if (now - lastNotified > NOTIFY_COOLDOWN_MS) {
            lastNotifiedAt[packageName] = now
            val label = try {
                val pm = packageManager
                val appInfo = pm.getApplicationInfo(packageName, 0)
                pm.getApplicationLabel(appInfo).toString()
            } catch (_: Exception) {
                packageName
            }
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

        val intent = Intent(this, BlockOverlayActivity::class.java)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        startActivity(intent)
    }

    override fun onInterrupt() {}
}