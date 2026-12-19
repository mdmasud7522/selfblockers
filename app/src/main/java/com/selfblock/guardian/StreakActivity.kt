package com.selfblock.guardian

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Button
import android.widget.TextView
import kotlin.random.Random

class StreakActivity : Activity() {

    private lateinit var daysText: TextView
    private lateinit var timeText: TextView
    private val handler = Handler(Looper.getMainLooper())
    private var ticking = true

    private val quotes = listOf(
        "The urge is temporary. Your reasons are not." to "Heraclitus",
        "Every hour you hold firm makes the next one easier." to "Self Controller",
        "You are not starting over — you are starting stronger." to "Self Controller",
        "Discipline today is peace tomorrow." to "Self Controller",
        "One small win right now is worth more than a perfect plan later." to "Self Controller",
        "Every day you choose yourself is a day you win." to "Self Controller",
        "Small, steady steps build an iron will." to "Self Controller",
        "You don't have to see the whole staircase, just take the next step." to "Martin Luther King Jr."
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_streak)

        daysText = findViewById(R.id.streakDaysText)
        timeText = findViewById(R.id.streakTimeText)
        val quoteText = findViewById<TextView>(R.id.streakQuoteText)
        val (quote, author) = quotes[Random.nextInt(quotes.size)]
        quoteText.text = "\u201C$quote\u201D"
        findViewById<TextView>(R.id.streakQuoteAuthor).text = "- $author"

        findViewById<Button>(R.id.streakResetButton).setOnClickListener {
            confirmReset()
        }
        findViewById<android.view.View>(R.id.streakRankButton).setOnClickListener {
            showRank()
        }
        findViewById<android.view.View>(R.id.streakHistoryButton).setOnClickListener {
            showHistory()
        }
        findViewById<Button>(R.id.streakSetButton).setOnClickListener {
            val prefs = getSharedPreferences("guardian_prefs", MODE_PRIVATE)
            val start = prefs.getLong("streak_start", System.currentTimeMillis())
            val cal = java.util.Calendar.getInstance().apply { timeInMillis = start }
            android.app.DatePickerDialog(this, { _, year, month, day ->
                val chosen = java.util.Calendar.getInstance().apply {
                    set(year, month, day, 0, 0, 0); set(java.util.Calendar.MILLISECOND, 0)
                }
                if (chosen.timeInMillis > System.currentTimeMillis()) {
                    android.widget.Toast.makeText(this, "Start date cannot be in the future.", android.widget.Toast.LENGTH_SHORT).show()
                } else {
                    prefs.edit().putLong("streak_start", chosen.timeInMillis).apply()
                }
            }, cal.get(java.util.Calendar.YEAR), cal.get(java.util.Calendar.MONTH),
                cal.get(java.util.Calendar.DAY_OF_MONTH)).show()
        }
    }

    override fun onResume() {
        super.onResume()
        ticking = true
        handler.removeCallbacksAndMessages(null)
        tick()
    }

    override fun onPause() {
        super.onPause()
        ticking = false
    }

    private fun tick() {
        if (!ticking) return
        val prefs = getSharedPreferences("guardian_prefs", MODE_PRIVATE)
        var start = prefs.getLong("streak_start", 0L)
        if (start == 0L) {
            start = System.currentTimeMillis()
            prefs.edit().putLong("streak_start", start).apply()
        }
        val elapsed = maxOf(0L, System.currentTimeMillis() - start)
        val days = elapsed / 86_400_000L
        val hours = (elapsed / 3_600_000L) % 24
        val minutes = (elapsed / 60_000L) % 60
        val seconds = (elapsed / 1000L) % 60

        daysText.text = "$days Days"
        // Ring = progress inside the current day: empty at day start,
        // full at 24h, then the next day starts from the beginning again.
        val dayFraction = (elapsed % 86_400_000L).toFloat() / 86_400_000f
        findViewById<StreakRingView>(R.id.streakRing).fraction = dayFraction
        updateRankCard(elapsed)
        timeText.text = String.format("%02d:%02d:%02d", hours, minutes, seconds)

        handler.postDelayed({ tick() }, 1000)
    }

    private fun updateRankCard(elapsedMs: Long) {
        val days = elapsedMs / 86_400_000L
        val tiers = listOf(0L to "Scout", 1L to "Private", 3L to "Corporal",
            7L to "Sergeant", 14L to "Lieutenant", 30L to "Captain",
            60L to "Major", 90L to "General")
        val current = tiers.last { days >= it.first }
        val next = tiers.firstOrNull { days < it.first }
        findViewById<TextView>(R.id.rankTitleText).text =
            "CURRENT RANK: ${current.second.uppercase()}"
        val nextText = findViewById<TextView>(R.id.rankNextText)
        val nextLine = findViewById<TextView>(R.id.rankNextLineText)
        val progress = findViewById<android.widget.ProgressBar>(R.id.rankProgress)
        if (next == null) {
            nextText.text = "Highest rank reached"
            nextLine.text = ""
            progress.progress = 1000
        } else {
            val remaining = next.first - days
            nextText.text = "Reach $remaining day${if (remaining == 1L) "" else "s"} to level up"
            nextLine.text = "Next: ${next.second} (Reach ${next.first} days)"
            val spanMs = (next.first - current.first).coerceAtLeast(1) * 86_400_000L
            val doneMs = elapsedMs - current.first * 86_400_000L
            progress.progress = ((doneMs * 1000) / spanMs).toInt().coerceIn(0, 1000)
        }
    }

    private fun confirmReset() {
        AlertDialog.Builder(this)
            .setTitle("Reset streak?")
            .setMessage("This starts your counter over from zero and saves the old one to History.")
            .setPositiveButton("Reset") { _, _ -> doReset() }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun doReset() {
        val prefs = getSharedPreferences("guardian_prefs", MODE_PRIVATE)
        val oldStart = prefs.getLong("streak_start", System.currentTimeMillis())
        val history = prefs.getString("streak_history", "") ?: ""
        val entry = "$oldStart:${System.currentTimeMillis()}"
        val updated = if (history.isEmpty()) entry else "$history,$entry"
        prefs.edit()
            .putString("streak_history", updated)
            .putLong("streak_start", System.currentTimeMillis())
            .apply()
    }

    private fun showRank() {
        val prefs = getSharedPreferences("guardian_prefs", MODE_PRIVATE)
        val start = prefs.getLong("streak_start", System.currentTimeMillis())
        val days = (System.currentTimeMillis() - start) / 86_400_000L
        val (badge, label) = when {
            days >= 90 -> "🏆" to "General"
            days >= 30 -> "🥇" to "Captain"
            days >= 7 -> "🥈" to "Sergeant"
            days >= 3 -> "🎖" to "Private"
            else -> "🥉" to "Scout"
        }
        AlertDialog.Builder(this)
            .setTitle("$badge $label")
            .setMessage("Based on your current streak of $days day(s) on this device. This is a local badge, not an online leaderboard.")
            .setPositiveButton("OK", null)
            .show()
    }

    private fun showHistory() {
        val prefs = getSharedPreferences("guardian_prefs", MODE_PRIVATE)
        val history = prefs.getString("streak_history", "") ?: ""
        if (history.isEmpty()) {
            AlertDialog.Builder(this)
                .setTitle("History")
                .setMessage("No resets yet — your current streak is your first.")
                .setPositiveButton("OK", null)
                .show()
            return
        }
        val sb = StringBuilder()
        val fmt = java.text.SimpleDateFormat("d MMM yyyy, HH:mm", java.util.Locale.getDefault())
        history.split(",").reversed().forEach { entry ->
            val parts = entry.split(":")
            if (parts.size == 2) {
                val startMs = parts[0].toLongOrNull() ?: return@forEach
                val endMs = parts[1].toLongOrNull() ?: return@forEach
                val lengthDays = (endMs - startMs) / 86_400_000L
                sb.append(fmt.format(java.util.Date(endMs)))
                sb.append(" — ran $lengthDays day(s)\n")
            }
        }
        AlertDialog.Builder(this)
            .setTitle("History")
            .setMessage(sb.toString().trim())
            .setPositiveButton("OK", null)
            .show()
    }

    fun goBack(view: android.view.View) { finish() }
}
