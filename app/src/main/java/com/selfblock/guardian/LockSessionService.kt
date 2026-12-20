package com.selfblock.guardian

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder

/**
 * Exact task-removal detection for THIS app.
 *
 * The accessibility service keeps our process alive after the user
 * swipes Self Controller away from Recents, so in-memory unlock flags
 * would otherwise survive the swipe. A started service gets
 * [onTaskRemoved] when its app's task is removed from Recents, which
 * is exactly the user's rule: swipe away -> next open prompts;
 * task still in Recents -> no prompt, however long.
 *
 * This is a plain started service (no foreground notification, no
 * extra permission). It does nothing while running.
 */
class LockSessionService : Service() {

    companion object {
        fun start(context: Context) {
            try {
                context.startService(Intent(context, LockSessionService::class.java))
            } catch (_: Exception) {
                // Background-start restrictions on some OEMs: the
                // screen-off re-lock still applies, and if the process
                // dies with the task the flags reset anyway.
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int =
        START_STICKY

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Our task was swiped away from Recents: App Open Lock prompts
        // on next open, and our own App Lock session (if any) ends.
        AppOpenLock.resetSession()
        UnlockGrace.relock(packageName)
        stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
