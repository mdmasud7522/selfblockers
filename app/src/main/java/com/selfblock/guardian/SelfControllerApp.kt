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
                    // Prompt-cancel suppression ends once the app is
                    // fully backgrounded; next open prompts again.
                    AppOpenLock.suppressPromptUntilBackground = false
                    AppOpenLock.promptShowing = false
                }
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
            override fun onActivityResumed(activity: Activity) {
                enforceAppOpenLock(activity)
            }
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })
    }

    /**
     * App Open Lock enforcement for EVERY own-app screen, not just
     * MainActivity (which keeps its own startActivityForResult flow).
     * Before this, sitting on an inner screen (App Lock setup, Block
     * Apps, Streak, Custom Block, App Open Lock setup...) while the
     * screen turned off returned straight inside after unlocking the
     * phone, with no App Open Lock password -- lock/timer could be
     * changed freely. Now any inner screen resuming with an expired
     * session (screen off / task removed) prompts first; unlocking
     * returns to that same inner screen.
     *
     * Exempt: the prompt itself, the PIN protection-off screen (it
     * demands the PIN itself), the block overlay and the other-app
     * App Lock prompt (not own-app content), and MainActivity (own
     * flow). No App Open Lock configured yet -> no prompt, so first
     * setup is never blocked. Session still valid (normal in-app
     * navigation, returning from Settings/permission flows) -> no
     * re-prompt.
     */
    private fun enforceAppOpenLock(activity: Activity) {
        if (activity.isFinishing) return
        when (activity) {
            is MainActivity,
            is AppOpenLockPromptActivity,
            is PinUnlockActivity,
            is ChangePinActivity,
            is BlockOverlayActivity,
            is AppLockPromptActivity -> return
        }
        if (AppOpenLock.promptShowing ||
            AppOpenLock.suppressPromptUntilBackground) return
        if (!AppOpenLock.isConfigured(activity)) return
        if (AppOpenLock.isVerifiedNow()) return
        AppOpenLock.promptShowing = true
        activity.startActivity(
            android.content.Intent(activity, AppOpenLockPromptActivity::class.java)
        )
    }
}
