package com.selfblock.guardian

/**
 * App Lock unlock session: after a correct password the app stays unlocked
 * while it is in use, and for [GRACE_MS] after it leaves the foreground.
 * Screen-off clears everything. Keyboard/SystemUI/recents window events
 * never end the session (the old code removed the unlock on ANY package
 * change, so the prompt reappeared seconds after unlocking).
 */
object UnlockGrace {
    const val GRACE_MS = 60_000L

    // package -> last time it was seen in the foreground while unlocked
    private val lastSeenAt = mutableMapOf<String, Long>()

    @Synchronized
    fun markUnlocked(packageName: String) {
        if (packageName.isNotEmpty()) lastSeenAt[packageName] = System.currentTimeMillis()
    }

    @Synchronized
    fun touch(packageName: String) {
        if (lastSeenAt.containsKey(packageName)) {
            lastSeenAt[packageName] = System.currentTimeMillis()
        }
    }

    @Synchronized
    fun isUnlocked(packageName: String): Boolean {
        val seen = lastSeenAt[packageName] ?: return false
        if (System.currentTimeMillis() - seen > GRACE_MS) {
            lastSeenAt.remove(packageName)
            return false
        }
        return true
    }

    @Synchronized
    fun relock(packageName: String) { lastSeenAt.remove(packageName) }

    @Synchronized
    fun clearAll() { lastSeenAt.clear() }
}
