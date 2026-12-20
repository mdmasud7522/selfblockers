package com.selfblock.guardian

/**
 * App Lock unlock session: after a correct password the app stays unlocked
 * while it is in use, and for [GRACE_MS] after it leaves the foreground.
 * Screen-off clears everything. Keyboard/SystemUI/recents window events
 * never end the session (the old code removed the unlock on ANY package
 * change, so the prompt reappeared seconds after unlocking).
 *
 * Expiry is by elapsed time since the locked app was LEFT, no matter which
 * app is in front meanwhile -- including this app itself. The old code
 * treated this app as "transient" and refreshed the timestamp when the
 * locked app reappeared, so staying in Self Controller for any length of
 * time and then returning never re-prompted. [onLeave] therefore stamps
 * the leave time once and nothing except actually returning to the locked
 * app within the window ([onForeground], after an [isUnlocked] check) or
 * unlocking again clears it.
 */
object UnlockGrace {
    const val GRACE_MS = 60_000L

    private class Session(var lastForegroundAt: Long, var leftAt: Long = 0L)

    // package -> unlock session
    private val sessions = mutableMapOf<String, Session>()

    @Synchronized
    fun markUnlocked(packageName: String) {
        if (packageName.isNotEmpty()) {
            sessions[packageName] = Session(System.currentTimeMillis())
        }
    }

    /** Locked app left the foreground: start (once) its 60s expiry clock. */
    @Synchronized
    fun onLeave(packageName: String) {
        val session = sessions[packageName] ?: return
        if (session.leftAt == 0L) session.leftAt = System.currentTimeMillis()
    }

    /**
     * Locked app is in the foreground again. Call only after [isUnlocked]
     * returned true; clears the leave stamp so active use stays unlocked.
     */
    @Synchronized
    fun onForeground(packageName: String) {
        val session = sessions[packageName] ?: return
        if (isExpired(session)) {
            sessions.remove(packageName)
            return
        }
        session.leftAt = 0L
        session.lastForegroundAt = System.currentTimeMillis()
    }

    /**
     * Same-package foreground event. Only refreshes a session that is
     * currently in the foreground; never resurrects or extends a session
     * whose app was left, however long ago.
     */
    @Synchronized
    fun touch(packageName: String) {
        val session = sessions[packageName] ?: return
        if (session.leftAt == 0L) {
            session.lastForegroundAt = System.currentTimeMillis()
        }
    }

    @Synchronized
    fun isUnlocked(packageName: String): Boolean {
        val session = sessions[packageName] ?: return false
        if (isExpired(session)) {
            sessions.remove(packageName)
            return false
        }
        return true
    }

    private fun isExpired(session: Session): Boolean =
        session.leftAt != 0L &&
            System.currentTimeMillis() - session.leftAt > GRACE_MS

    @Synchronized
    fun relock(packageName: String) { sessions.remove(packageName) }

    @Synchronized
    fun clearAll() { sessions.clear() }
}
