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

    companion object {
        // Single source of truth for ranks: card, rank list and progress
        // all read this, so thresholds can never disagree (the old card
        // said "Next: Private (Reach 1 days)" while the screenshot/spec
        // says Private is reached at 3 days).
        val RANKS: List<Pair<Long, String>> = listOf(
            0L to "Scout", 3L to "Private", 7L to "Corporal",
            14L to "Sergeant", 21L to "Lieutenant", 30L to "Captain",
            45L to "Major", 60L to "Colonel", 90L to "Brigadier",
            120L to "Major General", 180L to "Lieutenant General",
            365L to "General"
        )
    }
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
            pickStreakStart()
        }
        // "Start" (red) shows ONLY the very first time ever. Tapping
        // it begins the timer + red wheel and sets streak_ever_started
        // so Start never appears again; after a reset the timer
        // auto-starts from zero instead.
        findViewById<Button>(R.id.streakStartButton).setOnClickListener {
            val prefs = getSharedPreferences("guardian_prefs", MODE_PRIVATE)
            prefs.edit()
                .putLong("streak_start", System.currentTimeMillis())
                .putBoolean("streak_ever_started", true)
                .apply()
            handler.removeCallbacksAndMessages(null); tick()
        }
        findViewById<android.view.View>(R.id.rankCard).setOnClickListener {
            showRank()
        }
    }

    /** Set streak start: date first, then hour/minute of that day. */
    private fun pickStreakStart() {
        val prefs = getSharedPreferences("guardian_prefs", MODE_PRIVATE)
        val stored = prefs.getLong("streak_start", 0L)
        val start = if (stored == 0L) System.currentTimeMillis() else stored
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = start }
        android.app.DatePickerDialog(this, { _, year, month, day ->
            val is24 = android.text.format.DateFormat.is24HourFormat(this)
            android.app.TimePickerDialog(this, { _, hour, minute ->
                val chosen = java.util.Calendar.getInstance().apply {
                    set(year, month, day, hour, minute, 0)
                    set(java.util.Calendar.MILLISECOND, 0)
                }
                if (chosen.timeInMillis > System.currentTimeMillis()) {
                    android.widget.Toast.makeText(
                        this, "Start date/time cannot be in the future.",
                        android.widget.Toast.LENGTH_SHORT).show()
                } else {
                    prefs.edit().putLong("streak_start", chosen.timeInMillis)
                        .putBoolean("streak_ever_started", true).apply()
                    val fmt = java.text.SimpleDateFormat(
                        "d MMM yyyy, HH:mm", java.util.Locale.getDefault())
                    android.widget.Toast.makeText(
                        this, "Streak start set to ${fmt.format(chosen.time)}",
                        android.widget.Toast.LENGTH_SHORT).show()
                    handler.removeCallbacksAndMessages(null); tick()
                }
            }, cal.get(java.util.Calendar.HOUR_OF_DAY),
                cal.get(java.util.Calendar.MINUTE), is24).show()
        }, cal.get(java.util.Calendar.YEAR), cal.get(java.util.Calendar.MONTH),
            cal.get(java.util.Calendar.DAY_OF_MONTH)).show()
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

    /** True once the timer has ever been started (first Start tap,
     *  Set, or a streak/history from before this flag existed). */
    private fun everStarted(prefs: android.content.SharedPreferences): Boolean {
        if (prefs.getBoolean("streak_ever_started", false)) return true
        val existing = prefs.getLong("streak_start", 0L) != 0L ||
            !(prefs.getString("streak_history", "") ?: "").isEmpty()
        if (existing) {
            prefs.edit().putBoolean("streak_ever_started", true).apply()
        }
        return existing
    }

    private fun tick() {
        if (!ticking) return
        val prefs = getSharedPreferences("guardian_prefs", MODE_PRIVATE)
        var start = prefs.getLong("streak_start", 0L)
        if ((start == 0L || start > System.currentTimeMillis()) &&
            everStarted(prefs)) {
            // Already started once before (e.g. reset under 1.7 left
            // streak_start=0): never show Start again, count from now.
            start = System.currentTimeMillis()
            prefs.edit().putLong("streak_start", start).apply()
        }
        val startButton = findViewById<Button>(R.id.streakStartButton)
        if (start == 0L || start > System.currentTimeMillis()) {
            // Very first time only: opening this screen must NOT start
            // the timer. Show red "Start" in the centre, 0 Days /
            // 00:00:00, and an empty wheel until Start is tapped.
            daysText.text = "0 Days"
            timeText.text = "00:00:00"
            findViewById<StreakRingView>(R.id.streakRing).fraction = 0f
            startButton.visibility = android.view.View.VISIBLE
            updateRankCard(0L)
            handler.postDelayed({ tick() }, 1000)
            return
        }
        startButton.visibility = android.view.View.GONE
        val elapsed = maxOf(0L, System.currentTimeMillis() - start)
        val days = elapsed / 86_400_000L
        val hours = (elapsed / 3_600_000L) % 24
        val minutes = (elapsed / 60_000L) % 60
        val seconds = (elapsed / 1000L) % 60

        daysText.text = "$days Days"
        // Red wheel = progress through the current 24-hour cycle
        // counted from the streak start moment: at Start it is 0
        // (nothing red visible), it grows minute by minute, fills
        // over 24 hours, then restarts from empty for the next day
        // ((elapsed mod 24h) / 24h). Quantised to whole minutes so
        // the first minute shows no red and each minute adds a step.
        val elapsedInDayMs = elapsed % 86_400_000L
        val wholeMinutes = elapsedInDayMs / 60_000L
        findViewById<StreakRingView>(R.id.streakRing).fraction =
            (wholeMinutes.toFloat() / 1440f).coerceIn(0f, 1f)
        updateRankCard(elapsed)
        timeText.text = String.format("%02d:%02d:%02d", hours, minutes, seconds)

        handler.postDelayed({ tick() }, 1000)
    }

    private fun updateRankCard(elapsedMs: Long) {
        val days = elapsedMs / 86_400_000L
        val tiers = RANKS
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
        val prefs = getSharedPreferences("guardian_prefs", MODE_PRIVATE)
        if (prefs.getLong("streak_start", 0L) == 0L) {
            android.widget.Toast.makeText(
                this, "Timer not started yet — tap Start first.",
                android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        // A written reason is required: Reset stays disabled until the
        // user writes why, and the reason is saved into History.
        val pad = (20 * resources.displayMetrics.density).toInt()
        val reasonInput = android.widget.EditText(this).apply {
            hint = "Why are you resetting? (required)"
            inputType = android.text.InputType.TYPE_CLASS_TEXT or
                android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
            minLines = 2
            setPadding(pad, pad / 2, pad, pad / 2)
        }
        val container = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(pad, pad / 2, pad, 0)
            addView(android.widget.TextView(this@StreakActivity).apply {
                text = "This starts your counter over from zero and saves " +
                    "the old streak, with your reason, to History."
            })
            addView(reasonInput)
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Reset streak?")
            .setView(container)
            .setPositiveButton("Reset") { _, _ ->
                val reason = reasonInput.text.toString().trim()
                if (reason.isEmpty()) {
                    android.widget.Toast.makeText(
                        this, "Write a reason first — reset cancelled.",
                        android.widget.Toast.LENGTH_SHORT).show()
                } else {
                    doReset(reason)
                }
            }
            .setNegativeButton("Cancel", null)
            .create()
        dialog.setOnShowListener {
            val resetButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            resetButton.isEnabled = false
            reasonInput.addTextChangedListener(object : android.text.TextWatcher {
                override fun afterTextChanged(e: android.text.Editable?) {
                    resetButton.isEnabled = !e.isNullOrBlank()
                }
                override fun beforeTextChanged(
                    c: CharSequence?, a: Int, b: Int, d: Int) {}
                override fun onTextChanged(
                    c: CharSequence?, a: Int, b: Int, d: Int) {}
            })
        }
        dialog.show()
    }

    private fun doReset(reason: String) {
        val prefs = getSharedPreferences("guardian_prefs", MODE_PRIVATE)
        val oldStart = prefs.getLong("streak_start", System.currentTimeMillis())
        val history = prefs.getString("streak_history", "") ?: ""
        // Reason is URL-encoded so ':' and ',' inside it cannot corrupt
        // the entry format. Old entries (start:end) still parse.
        val encodedReason = java.net.URLEncoder.encode(reason, "UTF-8")
        val entry = "$oldStart:${System.currentTimeMillis()}:$encodedReason"
        val updated = if (history.isEmpty()) entry else "$history,$entry"
        // After reset the timer auto-starts counting from the
        // beginning right away (00:00:00, empty wheel growing per
        // minute). "Start" never appears again.
        prefs.edit()
            .putString("streak_history", updated)
            .putLong("streak_start", System.currentTimeMillis())
            .putBoolean("streak_ever_started", true)
            .apply()
        handler.removeCallbacksAndMessages(null); tick()
    }

    private fun showRank() {
        val prefs = getSharedPreferences("guardian_prefs", MODE_PRIVATE)
        val start = prefs.getLong("streak_start", 0L)
        val days = if (start == 0L) 0L
            else maxOf(0L, System.currentTimeMillis() - start) / 86_400_000L
        val current = RANKS.last { days >= it.first }
        val sb = StringBuilder()
        sb.append("Your streak: $days day(s)\n\n")
        for ((required, name) in RANKS) {
            val marker = if (name == current.second) "▶ " else "   "
            val suffix = when {
                name == current.second -> "  ← you are here"
                days >= required -> "  ✓"
                else -> ""
            }
            sb.append("$marker$name — reach $required day" +
                (if (required == 1L) "" else "s") + suffix + "\n")
        }
        AlertDialog.Builder(this)
            .setTitle("🏅 All Ranks")
            .setMessage(sb.toString().trim())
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
            val parts = entry.split(":", limit = 3)
            if (parts.size >= 2) {
                val startMs = parts[0].toLongOrNull() ?: return@forEach
                val endMs = parts[1].toLongOrNull() ?: return@forEach
                val lengthDays = (endMs - startMs) / 86_400_000L
                sb.append(fmt.format(java.util.Date(endMs)))
                sb.append(" — ran $lengthDays day(s)\n")
                if (parts.size == 3 && parts[2].isNotEmpty()) {
                    val reason = try {
                        java.net.URLDecoder.decode(parts[2], "UTF-8")
                    } catch (_: Exception) { parts[2] }
                    sb.append("   Reason: $reason\n")
                }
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
