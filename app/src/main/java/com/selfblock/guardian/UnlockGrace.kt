/**
 * App Lock unlock session (2.7 semantics, per user request):
 *
 * There is NO time limit and NO timer. An unlocked app stays
 * unlocked only while the user stays inside it (in-app screens,
 * keyboard, permission/biometric dialogs, notification shade and
 * the lock prompt itself do not count as leaving).
 *
 * The session ends the moment the user leaves the app:
 *  - Home or Recents (BlockAccessibilityService clears all
 *    sessions there, so reopening from the icon, from the Recents
 *    card, or fresh after swiping the card away always prompts),
 *  - switching to any other app, including Self Controller,
 *  - Back-exiting the app (lands on Home or the previous app),
 *  - the screen turning off ([clearAll]).
 *
 * Before 2.7 a session ended only on screen-off or when a
 * best-effort Recents card-disappearance guess fired within 4s of
 * entering Recents; on the user's phone that guess never fired, so
 * a once-unlocked app effectively never re-locked. Leaving-based
 * relock needs no such guess: the foreground switch itself is the
 * signal, the same way App Open Lock re-locks after Self
 * Controller's task is removed.
 */
object UnlockGrace {

    // Packages with a live unlock session. No timestamps: time does not
    // expire a session any more.
    private val sessions = mutableSetOf<String>()

    @Synchronized
    fun markUnlocked(packageName: String) {
        if (packageName.isNotEmpty()) sessions.add(packageName)
    }

    /** Kept for callers; leaving is handled by the accessibility service. */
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
