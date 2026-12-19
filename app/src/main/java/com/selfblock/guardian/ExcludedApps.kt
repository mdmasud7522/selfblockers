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

    private var cachedLauncherPackage: String? = null
    private var launcherCached = false

    fun isExcluded(context: Context, packageName: String): Boolean {
        if (EXACT_PACKAGES.contains(packageName)) return true
        if (isDefaultLauncher(context, packageName)) return true
        return try {
            val pm = context.packageManager
            val appInfo = pm.getApplicationInfo(packageName, 0)
            val label = pm.getApplicationLabel(appInfo).toString().lowercase()
            NAME_KEYWORDS.any { label.contains(it) }
        } catch (_: Exception) {
            false
        }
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