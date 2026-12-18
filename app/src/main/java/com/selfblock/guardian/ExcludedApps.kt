package com.selfblock.guardian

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

    fun isExcluded(context: android.content.Context, packageName: String): Boolean {
        if (EXACT_PACKAGES.contains(packageName)) return true
        return try {
            val pm = context.packageManager
            val appInfo = pm.getApplicationInfo(packageName, 0)
            val label = pm.getApplicationLabel(appInfo).toString().lowercase()
            NAME_KEYWORDS.any { label.contains(it) }
        } catch (_: Exception) {
            false
        }
    }
}