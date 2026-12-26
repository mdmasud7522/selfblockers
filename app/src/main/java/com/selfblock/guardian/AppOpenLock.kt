package com.selfblock.guardian

import android.content.Context

/**
 * App Open Lock session (1.6 semantics, per user request):
 *
 * NO 60-second timer. Once verified, Self Controller stays unlocked
 * while its task remains in Recents/background -- returning after any
 * length of time does NOT re-prompt.
 *
 * Re-lock happens only when:
 *  - the task is swiped away from Recents (LockSessionService
 *    .onTaskRemoved -> [resetSession]; if the process dies with the
 *    task, this in-memory flag is gone anyway), or
 *  - the screen turns off ([onScreenOff]).
 */
object AppOpenLock {
    const val PREFS = "guardian_prefs"
    const val KEY_PIN_HASH = "applaunch_pin_hash"
    const val KEY_FINGERPRINT_ENABLED = "applaunch_fingerprint_enabled"

    @Volatile
    var verifiedThisSession: Boolean = false

    /** Kept for callers; background time no longer expires anything. */
    @Volatile
    var backgroundedAt: Long = 0L

    /** True while AppOpenLockPromptActivity is on screen (no stacking). */
    @Volatile
    var promptShowing: Boolean = false

    /**
     * Set when the user cancels the prompt with Back (sent Home).
     * The inner activity underneath resumes briefly as the prompt
     * finishes; without this, enforcement would relaunch the prompt
     * in a loop. Cleared when the whole app has gone to background,
     * so reopening from Recents/launcher prompts again.
     */
    @Volatile
    var suppressPromptUntilBackground: Boolean = false

    fun isVerifiedNow(): Boolean = verifiedThisSession

    fun isConfigured(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getString(KEY_PIN_HASH, null) != null ||
            prefs.getBoolean(KEY_FINGERPRINT_ENABLED, false)
    }

    /** Task removed from Recents: next open prompts immediately. */
    fun resetSession() {
        verifiedThisSession = false
        backgroundedAt = 0L
    }

    /** Screen off always re-locks, however brief. */
    fun onScreenOff() {
        verifiedThisSession = false
        backgroundedAt = 0L
    }

    /** Backgrounding alone never re-locks any more. Kept for callers. */
    fun onBackgrounded() { /* no-op */ }

    fun markVerified() {
        verifiedThisSession = true
        backgroundedAt = 0L
        // Make sure the task-removal watcher is running so a Recents
        // swipe-away re-locks even though the accessibility service
        // keeps this process (and this flag) alive.
    }
}
