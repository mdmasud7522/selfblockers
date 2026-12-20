package com.selfblock.guardian

/**
 * App Lock unlock session (1.6 semantics, per user request):
 *
 * There is NO time limit any more. Once an app is unlocked it stays
 * unlocked for as long as its task remains alive -- switching to other
 * apps, Home, or Recents and coming back does NOT re-prompt, however
 * long the gap.
 *
 * The session ends only when:
 *  - the screen turns off ([clearAll], called from the screen-off
 *    receivers), or
 *  - the app's task is removed from Recents (swiped away / Clear all).
 *    Android gives no direct "other app's task removed" callback to a
 *    normal app, so BlockAccessibilityService detects this best-effort
 *    from the Recents screen (the unlocked app's card disappearing)
 *    and calls [relock]. For THIS app, LockSessionService.onTaskRemoved
 *    is exact.
 *
 * If detection misses a swipe-away on some OEM Recents UI, the app
 * simply stays unlocked until screen-off -- it never re-locks early.
 */
object UnlockGrace {

    // Packages with a live unlock session. No timestamps: time does not
    // expire a session any more.
    private val sessions = mutableSetOf<String>()

    @Synchronized
    fun markUnlocked(packageName: String) {
        if (packageName.isNotEmpty()) sessions.add(packageName)
    }

    /** Leaving the foreground no longer starts any clock. Kept for callers. */
    @Synchronized
    fun onLeave(packageName: String) { /* no-op: background time never re-locks */ }

    /** Returning to the app: session simply continues. Kept for callers. */
    @Synchronized
    fun onForeground(packageName: String) { /* no-op */ }

    /** Same-package foreground event. Kept for callers. */
    @Synchronized
    fun touch(packageName: String) { /* no-op */ }

    @Synchronized
    fun isUnlocked(packageName: String): Boolean = packageName in sessions

    /** Snapshot of currently unlocked packages (Recents task-removal watch). */
    @Synchronized
    fun unlockedPackages(): Set<String> = sessions.toSet()

    /** Task removed from Recents (or otherwise force re-lock). */
    @Synchronized
    fun relock(packageName: String) { sessions.remove(packageName) }

    /** Screen off: every unlock session ends. */
    @Synchronized
    fun clearAll() { sessions.clear() }
}
