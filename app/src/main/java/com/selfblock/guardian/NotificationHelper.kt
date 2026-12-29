package com.selfblock.guardian

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

object NotificationHelper {

    private const val CHANNEL_ID = "self_controller_block_channel"
    private const val CHANNEL_NAME = "Blocked content alerts"
    private const val PERM_CHANNEL_ID = "self_controller_permission_channel"
    private const val PERM_CHANNEL_NAME = "Protection warnings"

    // Scanning status (4.0, compacted 4.1 to a single line): permanent lock icon in the status bar
    // (left notification-icon area, like a speed meter) while image
    // scanning runs, replacing the old floating overlay icon.
    // IMPORTANCE_DEFAULT (4.2): the old IMPORTANCE_LOW channel put
    // this under the shade's separate "Silent" heading, away from
    // other ongoing notifications like a speed meter. DEFAULT
    // keeps it in the main list beside them, while the channel
    // itself has no sound/vibration and the notification is
    // silent + onlyAlertOnce, so it does not ring or buzz; it may
    // peek briefly the first time scanning is turned on.
    // No badge, not shown on the lock screen. New channel id:
    // channel settings stick after creation.
    private const val SCAN_CHANNEL_ID = "guardian_scanning_status_main"
    private const val SCAN_CHANNEL_NAME = "Image scanning status"
    private const val ID_SCAN_STATUS = 3005
    // Channels from the screencast era, deleted so they do not
    // linger in system notification settings.
    private val OLD_CAPTURE_CHANNELS = listOf(
        "guardian_capture_min", "guardian_capture",
        "self_controller_capture_channel",
        // 4.0/4.1 low-importance channel (Silent section), replaced
        // by the DEFAULT channel above.
        "guardian_scanning_status")

    // One fixed ID per missing permission: re-checking updates the same
    // notification instead of stacking new ones, and fixing the
    // permission cancels it.
    private const val ID_ACCESSIBILITY = 3001
    private const val ID_OVERLAY = 3002
    private const val ID_ADMIN = 3003
    private const val ID_SCANNING = 3004

    /**
     * Stable per-app ID so repeat blocks replace, not duplicate.
     * Swipe-dismissible (never ongoing) and auto-cancels on tap.
     * Short by the user's request (4.7): one line naming the
     * reason only, no matched-text snippet. Every block path
     * must pass its reason: a keyword passes [suspiciousWord]
     * ("Suspicious word detected — Matches 'porn'"), image and
     * timer blocks pass [reason] ("Suspicious image detected",
     * "App blocked by timer"). The old generic text with no
     * reason ('"Lite" was blocked...') is gone: it was the
     * image path, which passed no word, so the user could not
     * tell why Facebook Lite had blocked.
     */
    fun showBlockedNotification(
        context: Context, appLabel: String,
        packageName: String = appLabel, suspiciousWord: String? = null,
        reason: String? = null
    ) {
        ensureChannel(context, CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_DEFAULT)
        val text = when {
            !suspiciousWord.isNullOrBlank() ->
                "Suspicious word detected \u2014 Matches '$suspiciousWord'"
            !reason.isNullOrBlank() -> reason
            else -> "Blocked by Self Controller"
        }
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentTitle("Blocked by Self Controller")
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setOngoing(false)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
        try {
            NotificationManagerCompat.from(context)
                .notify(2000 + (packageName.hashCode() and 0x3FF), builder.build())
        } catch (_: SecurityException) {
            // Notification permission not granted; fail silently.
        }
    }

    /**
     * Chat-list draft preview (5.2): warning only, the list is
     * never hard-blocked for a draft preview. Opening the chat
     * gives the 3-second grace to delete it.
     */
    fun showDraftWarning(context: Context, word: String) {
        ensureChannel(context, CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_DEFAULT)
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentTitle("Draft-এ সন্দেহজনক শব্দ আছে")
            .setContentText("চ্যাট খুলে '$word' মুছে ফেলো \u2014 3 সেকেন্ড সময় পাবে")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setOngoing(false)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
        try {
            NotificationManagerCompat.from(context).notify(2100, builder.build())
        } catch (_: SecurityException) { }
    }

    /** Draft grace running (5.2): delete the word or leave, 3s. */
    fun showGraceWarning(context: Context, word: String) {
        ensureChannel(context, CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_DEFAULT)
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentTitle("Draft word detected")
            .setContentText("Remove '$word' or leave this screen \u2014 3s")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setOngoing(false)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
        try {
            NotificationManagerCompat.from(context).notify(2101, builder.build())
        } catch (_: SecurityException) { }
    }

    fun isAccessibilityEnabled(context: Context): Boolean {
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        val full = ComponentName(context, BlockAccessibilityService::class.java)
        // OEMs store either the full flattened form
        // (pkg/com.selfblock...Service) or the short form (pkg/.Service);
        // comparing only one form reported "off" while it was on.
        val forms = setOf(
            full.flattenToString().lowercase(),
            full.flattenToShortString().lowercase()
        )
        return enabled.split(":").any { it.trim().lowercase() in forms }
    }

    fun isAdminActive(context: Context): Boolean = try {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE)
            as android.app.admin.DevicePolicyManager
        dpm.isAdminActive(ComponentName(context, MyDeviceAdminReceiver::class.java))
    } catch (_: Exception) { false }

    /**
     * Warn (once each) about every protection permission that is off;
     * cancel the warning as soon as it is fixed. Called on app
     * open/resume, service connect, boot, and periodically by the
     * accessibility service. Tapping opens the relevant settings.
     * Warnings are swipe-dismissible (NOT ongoing): swiping one away
     * removes it, and the next periodic check re-posts it only if the
     * permission is still off. Image scanning shows a permanent status-bar
     * lock icon while it runs (4.0, see showScanningStatus).
     */
    fun checkPermissionWarnings(context: Context) {
        val prefs = context.getSharedPreferences("guardian_prefs", Context.MODE_PRIVATE)
        val armed = Protection.isArmed(context)

        updateWarning(
            context, ID_ACCESSIBILITY, missing = armed && !isAccessibilityEnabled(context),
            title = "Accessibility is off",
            text = "Self Controller cannot block anything. Tap to turn Accessibility on.",
            intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        )
        updateWarning(
            context, ID_OVERLAY, missing = armed && !Settings.canDrawOverlays(context),
            title = "Display over other apps is off",
            text = "Block screens cannot appear. Tap to allow display over other apps.",
            intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}"))
        )
        updateWarning(
            context, ID_ADMIN, missing = armed && !isAdminActive(context),
            title = "Device admin protection is off",
            text = "The app can be uninstalled easily. Tap to open Self Controller.",
            intent = Intent(context, MainActivity::class.java)
        )
        // Status-bar icon tells the truth about live scanning and
        // is re-posted here (boot / periodic check / app open) if
        // it ever went missing while scanning runs.
        if (ImageScanning.isRunning) showScanningStatus(context)
        else cancelScanningStatus(context)
        val scanWanted = prefs.getBoolean(
            ImageScanning.KEY_IMAGE_SCAN_ENABLED, true)
        updateWarning(
            context, ID_SCANNING,
            missing = armed && scanWanted && !ImageScanning.isRunning,
            title = "Image scanning is not running",
            text = "Keyword blocking still works. Tap to start image scanning.",
            intent = Intent(context, MainActivity::class.java)
        )
    }

    /**
     * Post the ongoing scanning status notification: small lock
     * icon in the status bar, one silent line in the main shade
     * list ("Guardian — scanning on"), not
     * swipe-dismissible while scanning runs, tap opens the app.
     * If POST_NOTIFICATIONS is denied (Android 13+) this silently
     * does nothing and scanning itself keeps working; MainActivity
     * asks for the permission and warns on the tile tap.
     */
    fun showScanningStatus(context: Context) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.getSystemService(
                    Context.NOTIFICATION_SERVICE) as NotificationManager
                for (old in OLD_CAPTURE_CHANNELS) {
                    try { manager.deleteNotificationChannel(old) }
                    catch (_: Throwable) { }
                }
                if (manager.getNotificationChannel(SCAN_CHANNEL_ID) == null) {
                    val channel = NotificationChannel(
                        SCAN_CHANNEL_ID, SCAN_CHANNEL_NAME,
                        NotificationManager.IMPORTANCE_DEFAULT).apply {
                        setSound(null, null)
                        enableVibration(false)
                        setShowBadge(false)
                        lockscreenVisibility =
                            android.app.Notification.VISIBILITY_SECRET
                    }
                    manager.createNotificationChannel(channel)
                }
            }
            val intent = Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            val pending = PendingIntent.getActivity(
                context, ID_SCAN_STATUS, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or
                    PendingIntent.FLAG_IMMUTABLE)
            val builder = NotificationCompat.Builder(context, SCAN_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_lock_lock)
                .setContentTitle("Guardian — scanning on")
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setOngoing(true)
                .setAutoCancel(false)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setShowWhen(false)
                .setVisibility(NotificationCompat.VISIBILITY_SECRET)
                .setContentIntent(pending)
            NotificationManagerCompat.from(context)
                .notify(ID_SCAN_STATUS, builder.build())
        } catch (_: SecurityException) {
            // Notification permission not granted; scanning still runs.
        } catch (_: Throwable) {
        }
    }

    /** Scanning stopped: status-bar lock icon goes away. */
    fun cancelScanningStatus(context: Context) {
        try {
            NotificationManagerCompat.from(context).cancel(ID_SCAN_STATUS)
        } catch (_: Throwable) {
        }
    }

    /** Scanning just started: its warning goes away immediately. */
    fun cancelScanningWarning(context: Context) {
        try {
            NotificationManagerCompat.from(context).cancel(ID_SCANNING)
        } catch (_: Exception) {
        }
    }

    private fun updateWarning(
        context: Context, id: Int, missing: Boolean,
        title: String, text: String, intent: Intent
    ) {
        val manager = NotificationManagerCompat.from(context)
        if (!missing) {
            manager.cancel(id)
            return
        }
        ensureChannel(
            context, PERM_CHANNEL_ID, PERM_CHANNEL_NAME,
            NotificationManager.IMPORTANCE_HIGH)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pending = PendingIntent.getActivity(
            context, id, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val builder = NotificationCompat.Builder(context, PERM_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setOngoing(false)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pending)
        try {
            manager.notify(id, builder.build())
        } catch (_: SecurityException) {
        }
    }

    private fun ensureChannel(
        context: Context, id: String, name: String, importance: Int
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE)
                as NotificationManager
            if (manager.getNotificationChannel(id) == null) {
                manager.createNotificationChannel(
                    NotificationChannel(id, name, importance))
            }
        }
    }
}
