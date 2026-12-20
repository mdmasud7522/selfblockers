package com.selfblock.guardian

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager

object ExcludedApps {

    val EXACT_PACKAGES: Set<String> = setOf(
        "com.bKash.customerapp",
        "com.konasl.nagad",
        "com.dbbl.mbs.apps.main",
        "com.google.android.keep",
        "com.okinc.okex.gp",
        "io.metamask",
        "app.phantom",
        "com.coinbase.android",
        "com.bitkeep.wallet",
        "com.ton_keeper",
        "com.binance.dev"
    )

    val NAME_KEYWORDS: Set<String> = setOf(
        "bkash", "nagad", "rocket", "upay", "tap", "firstpay", "surecash",
        "cellfin", "astha", "citytouch", "nexuspay", "skybanking", "mtb neo",
        "unet", "mygp", "myrobi", "myairtel", "mybl", "myteletalk",
        "keep notes", "google keep",
        "binance", "bybit", "okx", "kucoin", "bitget", "gate.io", "gate io",
        "mexc", "weex", "coinbase", "bingx",
        "metamask", "phantom", "tonkeeper", "solflare"
    )

    // Settings / package-installer screens are never App-Lock targets:
    // BlockAccessibilityService returns early for them (App-info guard
    // handles them separately), so offering them in the picker would
    // create a lock that never prompts.
    val SETTINGS_PACKAGES: Set<String> = setOf(
        "com.android.settings", "com.samsung.android.settings",
        "com.miui.securitycenter", "com.coloros.safecenter",
        "com.oppo.safecenter", "com.vivo.permissionmanager",
        "com.huawei.systemmanager", "com.oneplus.settings",
        "com.google.android.packageinstaller", "com.android.packageinstaller",
        "com.miui.packageinstaller", "com.samsung.android.packageinstaller"
    )

    /**
     * App Lock / Block Timer exclusion (1.6): ONLY Settings/package
     * installer screens and the launcher cannot be locked -- the
     * accessibility service must let Settings through for the App-info
     * guard, and locking the home screen makes no sense.
     *
     * Banking/financial/crypto apps ARE lockable and timer-blockable
     * now (user request). Their exclusion below applies to SCANNING
     * only, never to locking/blocking.
     */
    fun isExcludedFromAppLock(context: Context, packageName: String): Boolean =
        packageName in SETTINGS_PACKAGES || isDefaultLauncher(context, packageName)

    /**
     * Scanning exclusion: while a banking/financial/crypto (or notes /
     * launcher) app is in the foreground, NO keyword scan and NO image
     * scan runs on it at all. This must never be used to skip App Lock
     * or Block Timer enforcement.
     */
    fun isScanExcluded(context: Context, packageName: String): Boolean =
        isExcluded(context, packageName)

    /** The phone's default launcher package, if known (Recents watch). */
    fun launcherPackage(context: Context): String? {
        // Reuse the cached lookup.
        isDefaultLauncher(context, "")
        return cachedLauncherPackage
    }

    private val excludedCache = mutableMapOf<String, Boolean>()
    private var cachedLauncherPackage: String? = null
    private var launcherCached = false

    fun isExcluded(context: Context, packageName: String): Boolean {
        if (EXACT_PACKAGES.contains(packageName)) return true
        if (isDefaultLauncher(context, packageName)) return true
        excludedCache[packageName]?.let { return it }
        val result = try {
            val pm = context.packageManager
            val appInfo = pm.getApplicationInfo(packageName, 0)
            val label = pm.getApplicationLabel(appInfo).toString().lowercase()
            // Word-boundary match so e.g. "tap" does not exclude every app
            // whose name merely contains those letters.
            NAME_KEYWORDS.any { kw ->
                Regex("(?<![a-z0-9])" + Regex.escape(kw) + "(?![a-z0-9])").containsMatchIn(label)
            }
        } catch (_: Exception) {
            false
        }
        excludedCache[packageName] = result
        return result
    }

    /**
     * Finds whichever app is set as the phone's own home screen/launcher
     * (e.g. "Quickstep", a OEM launcher, etc.) and excludes it, so the
     * home screen itself is never scanned or blocked. Cached since the
     * default launcher rarely changes.
     */
    private fun isDefaultLauncher(context: Context, packageName: String): Boolean {
        if (!launcherCached) {
            cachedLauncherPackage = try {
                val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                val resolveInfo = context.packageManager.resolveActivity(
                    intent, PackageManager.MATCH_DEFAULT_ONLY
                )
                resolveInfo?.activityInfo?.packageName
            } catch (_: Exception) {
                null
            }
            launcherCached = true
        }
        return cachedLauncherPackage == packageName
    }

    fun isSystemApp(context: Context, packageName: String): Boolean {
        return try {
            val appInfo = context.packageManager.getApplicationInfo(packageName, 0)
            (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 ||
                (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
        } catch (_: Exception) {
            false
        }
    }
}