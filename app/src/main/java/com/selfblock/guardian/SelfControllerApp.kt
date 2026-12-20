package com.selfblock.guardian

import android.app.Activity
import android.app.Application
import android.os.Bundle

class SelfControllerApp : Application() {

    private var startedActivityCount = 0

    override fun onCreate() {
        super.onCreate()
        // Watch for our task being swiped from Recents (re-lock rule).
        LockSessionService.start(this)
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
                    // Whole app went to background. 1.6 rule: that alone
                    // NEVER re-locks, however long. Re-lock only on
                    // Recents swipe-away (LockSessionService) or
                    // screen-off.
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