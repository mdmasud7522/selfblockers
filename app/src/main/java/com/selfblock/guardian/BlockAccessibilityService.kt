package com.selfblock.guardian

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.SharedPreferences
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class BlockAccessibilityService : AccessibilityService() {

    companion object {
        private val unlockedApps = mutableSetOf<String>()

        fun markUnlocked(packageName: String) {
            unlockedApps.add(packageName)
        }
    }

    private var lastForegroundPackage: String = ""
    private var promptingForPackage: String = ""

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

        if (ExcludedApps.isExcluded(this, packageName)) return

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

        val blockedUntil = BlockTimerStore.getBlockedUntil(prefs, packageName)
        val now = System.currentTimeMillis()
        if (blockedUntil == Long.MAX_VALUE || blockedUntil > now) {
            triggerBlock(packageName, prefs)
            return
        }

        val root: AccessibilityNodeInfo = rootInActiveWindow ?: return
        try {
            val screenText = StringBuilder()
            collectText(root, screenText)
            val combined = "$packageName ${screenText}"
            if (KeywordBlocklist.textContainsBlockedTerm(combined) ||
                CustomBlocklist.containsBlocked(prefs, combined)
            ) {
                triggerBlock(packageName, prefs)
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

    private fun triggerBlock(packageName: String, prefs: SharedPreferences) {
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
            BlockTimerStore.setBlockedUntil(prefs, packageName, System.currentTimeMillis() + 60L * 60_000L)
            prefs.edit().putInt(strikeKey, 0).apply()
        } else {
            prefs.edit().putInt(strikeKey, strikes).apply()
        }

        val intent = Intent(this, BlockOverlayActivity::class.java)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        startActivity(intent)
    }

    override fun onInterrupt() {}
}
