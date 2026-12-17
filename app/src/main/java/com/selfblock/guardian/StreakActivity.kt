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
        "Every hour you hold firm makes the next one easier.",
        "You are not starting over — you are starting stronger.",
        "Discipline today is peace tomorrow.",
        "One small win right now is worth more than a perfect plan later.",
        "The urge is temporary. Your reasons are not.",
        "Every day you choose yourself is a day you win.",
        "Small, steady steps build an iron will.",
        "You don't have to see the whole staircase, just take the next step."
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_streak)

        daysText = findViewById(R.id.streakDaysText)
        timeText = findViewById(R.id.streakTimeText)
        val quoteText = findViewById<TextView>(R.id.streakQuoteText)
        quoteText.text = quotes[Random.nextInt(quotes.size)]

        findViewById<Button>(R.id.streakResetButton).setOnClickListener {
            confirmReset()
        }
        findViewById<Button>(R.id.streakRankButton).setOnClickListener {
            showRank()
        }
        findViewById<Button>(R.id.streakHistoryButton).setOnClickListener {
            showHistory()
        }
    }

    override fun onResume() {
        super.onResume()
        ticking = true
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
        val elapsed = System.currentTimeMillis() - start
        val days = elapsed / 86_400_000L
        val hours = (elapsed / 3_600_000L) % 24
        val minutes = (elapsed / 60_000L) % 60
        val seconds = (elapsed / 1000L) % 60

        daysText.text = "$days day" + if (days == 1L) "" else "s"
        timeText.text = String.format("%02d:%02d:%02d", hours, minutes, seconds)

        handler.postDelayed({ tick() }, 1000)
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
            days >= 90 -> "🏆" to "Iron Will"
            days >= 30 -> "🥇" to "Unbreakable"
            days >= 7 -> "🥈" to "Builder"
            else -> "🥉" to "Beginner"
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
}