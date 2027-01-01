package com.selfblock.guardian

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.biometric.BiometricManager
import kotlin.random.Random

class StreakActivity : Activity() {

    private lateinit var daysText: TextView
    private lateinit var timeText: TextView
    private val handler = Handler(Looper.getMainLooper())

    // IRON WILL lock (7.8, user): a lock icon at the top-right of
    // this screen sets the lock once; the icon then vanishes and
    // the lock can never be removed. From then on, every fresh
    // entry asks fingerprint/PIN first (like Custom Block),
    // before any streak content is set or shown. Leaving this
    // screen (Back, Home, Recents, screen off) ends the session;
    // internal dialogs (History, All Ranks, Reset, Set) do not
    // pause the activity, so they never re-prompt.
    private var contentShown = false
    private var ironUnlocked = false
    private var ironPromptShowing = false
    private var rootView: View? = null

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
            365L to "General", 500L to "The Immortal"
        )

        private const val REQ_IRON_LOCK = 7002
        const val KEY_IRON_LOCK_SET = "iron_will_lock_set"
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
        // Lock set: authenticate BEFORE any content is set, so
        // there is no flash of the streak behind the prompt.
        // Cancel/Back finishes without showing IRON WILL.
        if (isIronLockSet()) {
            launchIronGate()
        } else {
            setupContent()
        }
    }

    private fun isIronLockSet(): Boolean =
        getSharedPreferences("guardian_prefs", MODE_PRIVATE)
            .getBoolean(KEY_IRON_LOCK_SET, false)

    private fun launchIronGate() {
        if (ironPromptShowing || isFinishing) return
        // App-wide enforcement prompt already up (e.g. screen-off
        // expired the app session too): let it finish first; this
        // gate runs on the next resume, no stacked prompts.
        if (AppOpenLock.promptShowing) return
        ironPromptShowing = true
        // Keep the app-wide enforcement from stacking its own
        // prompt over this one (same guard Custom Block uses).
        AppOpenLock.promptShowing = true
        val intent = Intent(this, AppOpenLockPromptActivity::class.java)
        intent.putExtra(AppOpenLockPromptActivity.EXTRA_ACCEPT_MASTER_PIN, true)
        intent.putExtra(AppOpenLockPromptActivity.EXTRA_CANCEL_RETURNS, true)
        intent.putExtra(AppOpenLockPromptActivity.EXTRA_TITLE, "Unlock IRON WILL")
        startActivityForResult(intent, REQ_IRON_LOCK)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_IRON_LOCK) {
            ironPromptShowing = false
            if (resultCode == Activity.RESULT_OK) {
                ironUnlocked = true
                if (!contentShown) {
                    setupContent()
                } else {
                    rootView?.visibility = View.VISIBLE
                }
            } else {
                finish()
            }
        }
    }

    /** True if fingerprint or PIN can actually unlock right now. */
    private fun hasUsableCredential(): Boolean {
        val prefs = getSharedPreferences("guardian_prefs", MODE_PRIVATE)
        if (Protection.hasPin(this)) return true
        if (prefs.getString(AppOpenLock.KEY_PIN_HASH, null) != null) return true
        return BiometricManager.from(this)
            .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
            BiometricManager.BIOMETRIC_SUCCESS
    }

    private fun confirmSetIronLock() {
        if (isIronLockSet()) return
        // Never set a lock nobody can open.
        if (!hasUsableCredential()) {
            Toast.makeText(
                this, "Set a PIN or fingerprint first, then lock IRON WILL.",
                Toast.LENGTH_LONG).show()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Lock IRON WILL?")
            .setMessage(
                "Every time you open IRON WILL after leaving it, " +
                    "fingerprint or PIN will be asked first.\n\n" +
                    "Once set, this lock cannot be removed.")
            .setPositiveButton("Lock it") { _, _ ->
                getSharedPreferences("guardian_prefs", MODE_PRIVATE)
                    .edit().putBoolean(KEY_IRON_LOCK_SET, true).apply()
                // Icon vanishes for good; this session stays open,
                // leaving the screen starts the lock.
                findViewById<View>(R.id.ironLockButton).visibility = View.GONE
                ironUnlocked = true
                Toast.makeText(this, "IRON WILL locked", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun setupContent() {
        if (contentShown) return
        contentShown = true
        setContentView(R.layout.activity_streak)
        rootView = findViewById(R.id.streakRoot)

        val lockButton = findViewById<View>(R.id.ironLockButton)
        lockButton.visibility = if (isIronLockSet()) View.GONE else View.VISIBLE
        lockButton.setOnClickListener { confirmSetIronLock() }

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
        // CURRENT RANK card opens the previous position page
        // (8.6); My Rank button keeps the pure list.
        findViewById<android.view.View>(R.id.rankCard).setOnClickListener {
            showCurrentRank()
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
        // Returned after leaving (Home / Recents / screen off):
        // session ended in onPause, ask again before showing.
        if (isIronLockSet() && contentShown && !ironUnlocked &&
            !ironPromptShowing) {
            rootView?.visibility = View.INVISIBLE
            launchIronGate()
            return
        }
        if (!contentShown) return
        ticking = true
        handler.removeCallbacksAndMessages(null)
        tick()
    }

    override fun onPause() {
        super.onPause()
        ticking = false
        // Leaving ends the IRON WILL session. Internal dialogs
        // do not pause the activity, and the auth prompt itself
        // is exempt, so neither re-prompts in a loop. Content is
        // hidden at once so the Recents card / return shows
        // nothing before authentication.
        if (isIronLockSet() && contentShown && !ironPromptShowing &&
            !isFinishing) {
            ironUnlocked = false
            rootView?.visibility = View.INVISIBLE
        }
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
            daysText.text = "0"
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

        daysText.text = "$days"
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

    // All Ranks screen (UI redesign 8.1): pure rank list only, per
    // user. No current-rank card, no status, no streak, no locks --
    // only which rank takes how many days. Thresholds still come
    // from the single RANKS list; subtitles are display-only text
    // from the supplied design, in the same order.
    private fun showRank() {
        val subtitles = listOf(
            "Initial milestone", "Basic level", "Junior level",
            "Senior non-commissioned", "Commissioned officer",
            "Company commander", "Field officer", "Regimental officer",
            "Senior commander", "Division commander",
            "Corps commander", "Highest military rank",
            "The final milestone"
        )

        val root = layoutInflater.inflate(R.layout.dialog_ranks, null)
        val density = resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()
        val list = root.findViewById<android.widget.LinearLayout>(R.id.ranksList)

        RANKS.forEachIndexed { index, (required, name) ->
            val row = android.widget.LinearLayout(this).apply {
                orientation = android.widget.LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                setBackgroundResource(R.drawable.bg_ranks_row)
                setPadding(dp(14), dp(13), dp(14), dp(16))
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { if (index > 0) topMargin = dp(10) }
            }

            row.addView(android.widget.ImageView(this).apply {
                setImageResource(R.drawable.ic_medal)
                setBackgroundResource(R.drawable.bg_ranks_icon_chip)
                setColorFilter(0xFF334155.toInt())
                setPadding(dp(9), dp(9), dp(9), dp(9))
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    dp(38), dp(38))
            })

            val texts = android.widget.LinearLayout(this).apply {
                orientation = android.widget.LinearLayout.VERTICAL
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    0, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,
                    1f).apply { marginStart = dp(12) }
            }
            texts.addView(TextView(this).apply {
                text = name
                setTextColor(0xFF0F172A.toInt())
                textSize = 15.5f
                typeface = android.graphics.Typeface.create(
                    "sans-serif-medium", android.graphics.Typeface.NORMAL)
            })
            texts.addView(TextView(this).apply {
                text = subtitles.getOrElse(index) { "" }
                setTextColor(0xFF64748B.toInt())
                textSize = 12.5f
            })
            row.addView(texts)

            val pill = android.widget.LinearLayout(this).apply {
                orientation = android.widget.LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                setBackgroundResource(R.drawable.bg_ranks_days_pill)
                setPadding(dp(10), dp(6), dp(10), dp(6))
            }
            pill.addView(android.widget.ImageView(this).apply {
                setImageResource(R.drawable.ic_calendar)
                setColorFilter(0xFF475569.toInt())
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    dp(13), dp(13))
            })
            pill.addView(TextView(this).apply {
                text = "$required Days"
                setTextColor(0xFF1E293B.toInt())
                textSize = 12.5f
                typeface = android.graphics.Typeface.create(
                    "sans-serif-medium", android.graphics.Typeface.NORMAL)
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginStart = dp(5) }
            })
            row.addView(pill)
            list.addView(row)
        }

        val dialog = android.app.Dialog(
            this, android.R.style.Theme_Light_NoTitleBar_Fullscreen)
        dialog.setContentView(root)
        dialog.window?.setLayout(
            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
            android.view.ViewGroup.LayoutParams.MATCH_PARENT)
        root.findViewById<android.view.View>(R.id.ranksBackButton)
            .setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    // Current Rank page (8.6): tapping the CURRENT RANK card opens
    // the previous 7.6 page showing the user's current position --
    // current-rank card with ACTIVE badge, streak days, progress to
    // next rank, all 13 ranks with current highlighted. My Rank
    // (showRank above) stays the pure list only, per user. Real
    // streak data only. Internal dialog: IRON WILL lock session is
    // unaffected, no re-prompt.
    private fun showCurrentRank() {
        val prefs = getSharedPreferences("guardian_prefs", MODE_PRIVATE)
        val start = prefs.getLong("streak_start", 0L)
        val days = if (start == 0L) 0L
            else maxOf(0L, System.currentTimeMillis() - start) / 86_400_000L
        val current = RANKS.last { days >= it.first }
        val next = RANKS.firstOrNull { days < it.first }

        val root = layoutInflater.inflate(R.layout.dialog_current_rank, null)
        root.findViewById<TextView>(R.id.currentRankStreakSubtitle).text =
            "Your streak: $days day(s)"
        root.findViewById<TextView>(R.id.currentRankName).text = current.second
        val progressText = root.findViewById<TextView>(R.id.currentRankProgressText)
        val progressBar =
            root.findViewById<android.widget.ProgressBar>(R.id.currentRankProgressBar)
        val nextText = root.findViewById<TextView>(R.id.currentRankNextText)
        if (next == null) {
            progressText.text = "100% / Highest rank reached"
            progressBar.progress = 100
            nextText.text = "You are at the top rank"
        } else {
            val span = (next.first - current.first).coerceAtLeast(1L)
            val pct = (((days - current.first) * 100) / span)
                .toInt().coerceIn(0, 100)
            val daysLeft = next.first - days
            progressText.text = "$pct% / Reach ${next.first} days to level up"
            progressBar.progress = pct
            nextText.text = "Next: ${next.second} (Reach ${next.first} days" +
                " • $daysLeft day${if (daysLeft == 1L) "" else "s"} left) →"
        }

        val density = resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()
        val list = root.findViewById<android.widget.LinearLayout>(R.id.currentRankList)

        RANKS.forEachIndexed { index, (required, name) ->
            val isCurrent = name == current.second
            val unlocked = days >= required
            val row = android.widget.LinearLayout(this).apply {
                orientation = android.widget.LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                setBackgroundResource(
                    if (isCurrent) R.drawable.bg_rank_row_current
                    else R.drawable.bg_history_record)
                setPadding(dp(16), dp(14), dp(16), dp(14))
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { if (index > 0) topMargin = dp(12) }
            }

            row.addView(android.widget.ImageView(this).apply {
                setImageResource(when {
                    isCurrent -> R.drawable.ic_badge
                    unlocked -> R.drawable.ic_medal
                    else -> R.drawable.ic_lock
                })
                setBackgroundResource(when {
                    isCurrent -> R.drawable.bg_rank_chip_blue
                    unlocked -> R.drawable.bg_rank_chip_green
                    else -> R.drawable.bg_rank_chip_gray
                })
                setColorFilter(when {
                    isCurrent -> 0xFFFFFFFF.toInt()
                    unlocked -> 0xFF059669.toInt()
                    else -> 0xFF94A3B8.toInt()
                })
                setPadding(dp(12), dp(12), dp(12), dp(12))
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    dp(48), dp(48))
            })

            val texts = android.widget.LinearLayout(this).apply {
                orientation = android.widget.LinearLayout.VERTICAL
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    0, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,
                    1f).apply { marginStart = dp(14) }
            }
            texts.addView(TextView(this).apply {
                text = name
                setTextColor(
                    if (unlocked || isCurrent) 0xFF0F172A.toInt()
                    else 0xFF475569.toInt())
                textSize = 17f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            })
            texts.addView(TextView(this).apply {
                text = "Reach $required day${if (required == 1L) "" else "s"}"
                setTextColor(0xFF64748B.toInt())
                textSize = 13f
            })
            row.addView(texts)

            when {
                isCurrent -> row.addView(TextView(this).apply {
                    text = "🏅 You are here"
                    setTextColor(0xFFFFFFFF.toInt())
                    textSize = 12f
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                    setBackgroundResource(R.drawable.bg_rank_pill_here)
                    setPadding(dp(12), dp(6), dp(12), dp(6))
                })
                unlocked -> row.addView(TextView(this).apply {
                    text = "✓"
                    setTextColor(0xFF059669.toInt())
                    textSize = 18f
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                })
                else -> row.addView(android.widget.ImageView(this).apply {
                    setImageResource(R.drawable.ic_lock)
                    setColorFilter(0xFF94A3B8.toInt())
                    layoutParams = android.widget.LinearLayout.LayoutParams(
                        dp(20), dp(20))
                })
            }
            list.addView(row)
        }

        val dialog = android.app.Dialog(
            this, android.R.style.Theme_Light_NoTitleBar_Fullscreen)
        dialog.setContentView(root)
        dialog.window?.setLayout(
            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
            android.view.ViewGroup.LayoutParams.MATCH_PARENT)
        root.findViewById<android.view.View>(R.id.currentRankBackButton)
            .setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    // History screen (UI redesign 7.6): same stored entries, same
    // parsing as before — only the presentation changed from a plain
    // text dialog to the card design (gradient background, white glass
    // cards, stats summary, status/reason chips; no yellow spots).
    // Past entries have no stored status field: every one ended by a
    // reset, so the display-only badge is "Streak Broken" for all.
    private fun showHistory() {
        val prefs = getSharedPreferences("guardian_prefs", MODE_PRIVATE)
        val history = prefs.getString("streak_history", "") ?: ""
        val fmt = java.text.SimpleDateFormat(
            "d MMM yyyy, HH:mm", java.util.Locale.getDefault())

        data class Record(val endMs: Long, val days: Long, val reason: String)
        val records = mutableListOf<Record>()
        if (history.isNotEmpty()) {
            history.split(",").reversed().forEach { entry ->
                val parts = entry.split(":", limit = 3)
                if (parts.size >= 2) {
                    val startMs = parts[0].toLongOrNull() ?: return@forEach
                    val endMs = parts[1].toLongOrNull() ?: return@forEach
                    val reason = if (parts.size == 3 && parts[2].isNotEmpty()) {
                        try {
                            java.net.URLDecoder.decode(parts[2], "UTF-8")
                        } catch (_: Exception) { parts[2] }
                    } else ""
                    records.add(Record(
                        endMs, (endMs - startMs) / 86_400_000L, reason))
                }
            }
        }

        // Display-only stats from the same data: total runs counts the
        // past attempts plus the current one once it has ever started;
        // best streak is the longest past or current run.
        val start = prefs.getLong("streak_start", 0L)
        val currentDays = if (start == 0L) 0L else
            maxOf(0L, System.currentTimeMillis() - start) / 86_400_000L
        val totalRuns = records.size + if (everStarted(prefs)) 1 else 0
        val bestDays = maxOf(currentDays, records.maxOfOrNull { it.days } ?: 0L)
        fun dayLabel(days: Long) = "$days Day${if (days == 1L) "" else "s"}"

        val root = layoutInflater.inflate(R.layout.dialog_history, null)
        root.findViewById<TextView>(R.id.historyTotalRuns).text = "$totalRuns"
        root.findViewById<TextView>(R.id.historyBestStreak).text =
            dayLabel(bestDays)
        root.findViewById<TextView>(R.id.historyCurrentAttempt).text =
            dayLabel(currentDays)

        val density = resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()
        val list = root.findViewById<android.widget.LinearLayout>(
            R.id.historyList)

        if (records.isEmpty()) {
            list.addView(TextView(this).apply {
                text = "No resets yet — your current streak is your first."
                setTextColor(0xFF64748B.toInt())
                textSize = 14f
                gravity = android.view.Gravity.CENTER
                setBackgroundResource(R.drawable.bg_history_record)
                setPadding(dp(16), dp(20), dp(16), dp(20))
            })
        }

        records.forEachIndexed { index, record ->
            val card = android.widget.LinearLayout(this).apply {
                orientation = android.widget.LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_history_record)
                setPadding(dp(16), dp(16), dp(16), dp(16))
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { if (index > 0) topMargin = dp(14) }
            }

            // Date row with clock icon.
            val dateRow = android.widget.LinearLayout(this).apply {
                orientation = android.widget.LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
            }
            dateRow.addView(android.widget.ImageView(this).apply {
                setImageResource(R.drawable.ic_history)
                setColorFilter(0xFF64748B.toInt())
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    dp(15), dp(15))
            })
            dateRow.addView(TextView(this).apply {
                text = fmt.format(java.util.Date(record.endMs))
                setTextColor(0xFF64748B.toInt())
                textSize = 13f
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginStart = dp(6) }
            })
            card.addView(dateRow)

            // Big days + status badge row.
            val daysRow = android.widget.LinearLayout(this).apply {
                orientation = android.widget.LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(10) }
            }
            daysRow.addView(TextView(this).apply {
                text = dayLabel(record.days)
                setTextColor(0xFF0F172A.toInt())
                textSize = 20f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            })
            daysRow.addView(TextView(this).apply {
                text = "Streak Broken"
                setTextColor(0xFFDC2626.toInt())
                textSize = 12f
                setBackgroundResource(R.drawable.bg_history_chip_broken)
                setPadding(dp(10), dp(4), dp(10), dp(4))
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginStart = dp(10) }
            })
            card.addView(daysRow)

            // Reason chip (only when a reason was saved).
            if (record.reason.isNotEmpty()) {
                card.addView(TextView(this).apply {
                    text = "Reason: ${record.reason}"
                    setTextColor(0xFF334155.toInt())
                    textSize = 13f
                    setBackgroundResource(R.drawable.bg_history_reason)
                    setPadding(dp(10), dp(6), dp(10), dp(6))
                    layoutParams = android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,
                        android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(10) }
                })
            }
            list.addView(card)
        }

        val dialog = android.app.Dialog(
            this, android.R.style.Theme_Light_NoTitleBar_Fullscreen)
        dialog.setContentView(root)
        dialog.window?.setLayout(
            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
            android.view.ViewGroup.LayoutParams.MATCH_PARENT)
        root.findViewById<android.view.View>(R.id.historyBackButton)
            .setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    fun goBack(view: android.view.View) { finish() }
}
