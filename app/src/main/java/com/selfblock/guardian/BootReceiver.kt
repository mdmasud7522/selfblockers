package com.selfblock.guardian

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * After a reboot, warn about any protection permission that is off
 * (accessibility / overlay / admin / image scanning). Image scanning
 * itself cannot auto-restart: Android requires fresh screen-capture
 * consent, so the warning notification is the prompt to restart it.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == Intent.ACTION_BOOT_COMPLETED) {
            NotificationHelper.checkPermissionWarnings(context)
        }
    }
}
