package com.selfblock.guardian

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.provider.Telephony
import java.util.Locale

/**
 * Permanent Block (8.0): apps blocked forever by exact app name.
 *
 * A name is saved whether or not the app is installed. The first
 * time an installed app's label matches a saved name exactly
 * (case and extra spaces ignored, so "Facebook" never matches
 * "Facebook Lite"), its package name is saved too, so a later
 * rename or reinstall of that package stays blocked.
 *
 * There is deliberately no remove/edit/undo here or anywhere in
 * the UI. The list lives in this app's own storage, so
 * uninstalling Self Controller or clearing its data removes it,
 * and enforcement needs the Accessibility service running.
 */
object PermanentBlockStore {

    private const val PREFS = "permanent_block_prefs"
    private const val KEY_NAMES = "blocked_names"
    private const val KEY_PACKAGES = "matched_packages"

    /** Trim, collapse inner whitespace, lowercase. */
    fun normalize(name: String): String =
        name.trim().replace(Regex("\\s+"), " ").lowercase(Locale.ROOT)

    /** Blocked names as entered (trimmed), in the order added. */
    fun names(context: Context): List<String> {
        val raw = prefs(context).getString(KEY_NAMES, "") ?: ""
        if (raw.isEmpty()) return emptyList()
        return raw.split("\n").filter { it.isNotEmpty() }
    }

    fun hasAny(context: Context): Boolean =
        names(context).isNotEmpty() || matchedPackages(context).isNotEmpty()

    /**
     * Saves a name permanently. Returns false (saving nothing)
     * for an empty or already-blocked name.
     */
    fun addName(context: Context, rawName: String): Boolean {
        val display = rawName.trim().replace(Regex("\\s+"), " ")
        if (display.isEmpty()) return false
        val existing = names(context)
        if (existing.any { normalize(it) == normalize(display) }) return false
        prefs(context).edit()
            .putString(KEY_NAMES, (existing + display).joinToString("\n"))
            .apply()
        return true
    }

    private fun matchedPackages(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_PACKAGES, emptySet()) ?: emptySet()

    private fun rememberPackage(context: Context, pkg: String) {
        val updated = matchedPackages(context).toMutableSet()
        if (updated.add(pkg)) {
            prefs(context).edit().putStringSet(KEY_PACKAGES, updated).apply()
        }
    }

    /**
     * True when [pkg] is permanently blocked, by saved package
     * name or by exact label match (which then saves the package
     * name). Exempt apps are never blocked, even if their name
     * was added.
     */
    fun isBlocked(context: Context, pkg: String): Boolean {
        if (pkg.isEmpty() || !hasAny(context)) return false
        if (isExempt(context, pkg)) return false
        if (pkg in matchedPackages(context)) return true
        val blockedNames = names(context)
        if (blockedNames.isEmpty()) return false
        // Label lookups are binder calls and this runs on
        // accessibility events, so cache the normalized label
        // per package for the life of the process. A rename
        // after a match does not matter (package is saved); a
        // rename into a blocked name is picked up on the next
        // process start or picker refresh after restart.
        val normalizedLabel = labelCache[pkg] ?: try {
            val pm = context.packageManager
            normalize(
                pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
            ).also { labelCache[pkg] = it }
        } catch (_: Exception) {
            return false
        }
        if (blockedNames.none { normalize(it) == normalizedLabel }) return false
        rememberPackage(context, pkg)
        return true
    }

    // Resolved once per process, like ExcludedApps' launcher cache:
    // the default dialer/SMS/keyboard rarely change, and this check
    // runs on accessibility events.
    private var cachedExempt: Set<String>? = null
    private val labelCache = mutableMapOf<String, String>()

    private fun isExempt(context: Context, pkg: String): Boolean {
        if (pkg == context.packageName) return true
        if (pkg in ExcludedApps.SETTINGS_PACKAGES) return true
        val lower = pkg.lowercase(Locale.ROOT)
        if (lower.contains("inputmethod") || lower.contains("keyboard") ||
            lower.contains("gboard") || lower.contains("swiftkey") ||
            lower.contains("packageinstaller")) return true
        if (pkg == ExcludedApps.launcherPackage(context)) return true
        return pkg in exemptPackages(context)
    }

    private fun exemptPackages(context: Context): Set<String> {
        cachedExempt?.let { return it }
        val result = mutableSetOf(
            // Phone / dialer / in-call UI.
            "com.android.dialer", "com.google.android.dialer",
            "com.samsung.android.dialer", "com.android.server.telecom",
            "com.android.incallui", "com.google.android.incallui",
            // SMS / messaging.
            "com.android.mms", "com.google.android.apps.messaging",
            "com.samsung.android.messaging",
            // Package installer variants not in SETTINGS_PACKAGES.
            "com.google.android.packageinstaller",
            "com.android.packageinstaller",
            "com.miui.packageinstaller",
            "com.samsung.android.packageinstaller"
        )
        val pm = context.packageManager
        // Whatever handles dialling on this phone.
        try {
            val dial = Intent(Intent.ACTION_DIAL)
            pm.resolveActivity(dial, PackageManager.MATCH_DEFAULT_ONLY)
                ?.activityInfo?.packageName?.let { result.add(it) }
            pm.queryIntentActivities(dial, 0).forEach {
                result.add(it.activityInfo.packageName)
            }
        } catch (_: Exception) { }
        // Default SMS app.
        try {
            Telephony.Sms.getDefaultSmsPackage(context)?.let { result.add(it) }
        } catch (_: Exception) { }
        // Current keyboard (IME).
        try {
            val ime = Settings.Secure.getString(
                context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            if (!ime.isNullOrEmpty()) {
                ComponentName.unflattenFromString(ime)?.packageName
                    ?.let { result.add(it) }
            }
        } catch (_: Exception) { }
        cachedExempt = result
        return result
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
