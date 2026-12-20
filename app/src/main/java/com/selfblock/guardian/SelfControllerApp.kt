package com.selfblock.guardian

import android.app.Activity
import android.app.Application
import android.os.Bundle

class SelfControllerApp : Application() {

    private var startedActivityCount = 0

    override fun onCreate() {
        super.onCreate()
        registerReceiver(object : android.content.BroadcastReceiver() {
            override fun onReceive(
                c: android.content.Context?, i: android.content.Intent?
            ) {
                AppOpenLock.onScreenOff()
                UnlockGrace.clearAll()
            }
        }, android.content.IntentFilter(android.content.Intent.ACTION_SCREEN_OFF))
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                startedActivityCount++
            }

            override fun onActivityStopped(activity: Activity) {
                startedActivityCount--
                if (startedActivityCount <= 0) {
                    startedActivityCount = 0
                    // Whole app went to background. Grace: only re-lock if
                    // it stays away >60s (checked in AppOpenLock.isVerifiedNow),
                    // so brief switches don't demand the PIN again instantly.
                    // Stamp unconditionally: the old code only stamped
                    // when verified, and a stale/zero stamp made
                    // isVerifiedNow() return true forever after setup,
                    // so the app opened freely with no prompt.
                    AppOpenLock.onBackgrounded()
                }
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
            override fun onActivityResumed(activity: Activity) {}
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })
    }
}