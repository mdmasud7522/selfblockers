package com.selfblock.guardian

import android.app.Activity
import android.app.Application
import android.os.Bundle

class SelfControllerApp : Application() {

    private var startedActivityCount = 0

    override fun onCreate() {
        super.onCreate()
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
                    if (AppOpenLock.verifiedThisSession) {
                        AppOpenLock.backgroundedAt = System.currentTimeMillis()
                    }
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