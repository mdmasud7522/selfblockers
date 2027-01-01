package com.selfblock.guardian

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast

class AppPickerActivity : Activity() {

    private lateinit var prefs: android.content.SharedPreferences
    private var allApps: List<ApplicationInfo> = emptyList()
    private lateinit var listView: ListView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_app_picker)

        prefs = getSharedPreferences("guardian_prefs", MODE_PRIVATE)

        val searchInput = findViewById<EditText>(R.id.pickerSearchInput)
        listView = findViewById(R.id.appListView)

        findViewById<Button>(R.id.permanentBlockConfigure).setOnClickListener {
            startActivity(Intent(this, PermanentBlockActivity::class.java))
        }

        allApps = loadLaunchableApps()
        applyFilter("")

        searchInput.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) { applyFilter(s?.toString() ?: "") }
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })
    }

    private var currentQuery: String = ""

    // Packages blocked by Permanent Block (by name or matched
    // package), refreshed whenever the list is rebuilt.
    private var permanentBlockedPkgs: Set<String> = emptySet()

    override fun onResume() {
        super.onResume()
        if (::listView.isInitialized) {
            allApps = loadLaunchableApps()
            applyFilter(currentQuery)
        }
    }

    private fun isBlocked(pkg: String): Boolean {
        if (pkg in permanentBlockedPkgs) return true
        val until = BlockTimerStore.getBlockedUntil(prefs, pkg)
        return until == Long.MAX_VALUE || until > System.currentTimeMillis()
    }

    private fun sortedApps(apps: List<ApplicationInfo>): List<ApplicationInfo> {
        val pm = packageManager
        return apps.sortedWith(compareBy<ApplicationInfo> { if (isBlocked(it.packageName)) 0 else 1 }
            .thenBy { pm.getApplicationLabel(it).toString().lowercase() })
    }

    private fun applyFilter(query: String) {
        currentQuery = query
        permanentBlockedPkgs = allApps
            .filter { PermanentBlockStore.isBlocked(this, it.packageName) }
            .map { it.packageName }
            .toSet()
        val pm = packageManager
        val filtered = if (query.isBlank()) allApps else allApps.filter {
            pm.getApplicationLabel(it).toString().contains(query, ignoreCase = true)
        }
        listView.adapter = BlockAppAdapter(sortedApps(filtered))
    }

    private fun loadLaunchableApps(): List<ApplicationInfo> {
        val pm = packageManager
        val intent = android.content.Intent(android.content.Intent.ACTION_MAIN)
        intent.addCategory(android.content.Intent.CATEGORY_LAUNCHER)
        val resolved = pm.queryIntentActivities(intent, 0)
        val seen = mutableSetOf<String>()
        val infos = mutableListOf<ApplicationInfo>()
        for (r in resolved) {
            val pkg = r.activityInfo.packageName
            if (pkg == packageName || !seen.add(pkg)) continue
            try {
                infos.add(pm.getApplicationInfo(pkg, 0))
            } catch (_: PackageManager.NameNotFoundException) {
            }
        }
        return infos.sortedBy { pm.getApplicationLabel(it).toString().lowercase() }
    }

    private fun statusFor(pkg: String): String {
        if (pkg in permanentBlockedPkgs) return "Blocked permanently"
        val until = BlockTimerStore.getBlockedUntil(prefs, pkg)
        val now = System.currentTimeMillis()
        return when {
            until == Long.MAX_VALUE -> "Blocked permanently"
            until > now -> {
                val minsLeft = (until - now) / 60_000L
                "Blocked — about $minsLeft min left"
            }
            else -> ""
        }
    }

    private fun showSetTimerDialog(pkg: String, label: String, onDone: () -> Unit) {
        val layout = LinearLayout(this)
        layout.orientation = LinearLayout.HORIZONTAL
        val pad = (20 * resources.displayMetrics.density).toInt()
        layout.setPadding(pad, pad, pad, pad)

        val hoursInput = EditText(this)
        hoursInput.hint = "Hours"
        hoursInput.inputType = InputType.TYPE_CLASS_NUMBER
        hoursInput.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        layout.addView(hoursInput)

        val minutesInput = EditText(this)
        minutesInput.hint = "Minutes"
        minutesInput.inputType = InputType.TYPE_CLASS_NUMBER
        minutesInput.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        layout.addView(minutesInput)

        AlertDialog.Builder(this)
            .setTitle("Block \"$label\" for")
            .setView(layout)
            .setPositiveButton("Set") { _, _ ->
                val h = hoursInput.text.toString().toLongOrNull() ?: 0L
                val m = minutesInput.text.toString().toLongOrNull() ?: 0L
                val totalMs = (h * 60L + m) * 60_000L
                if (totalMs <= 0L) {
                    Toast.makeText(this, "Enter hours and/or minutes.", Toast.LENGTH_SHORT).show()
                } else {
                    BlockTimerStore.setBlockedUntil(prefs, pkg, System.currentTimeMillis() + totalMs)
                    Toast.makeText(
                        this,
                        "\"$label\" blocked. It cannot be opened until the timer ends.",
                        Toast.LENGTH_LONG
                    ).show()
                    onDone()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private inner class BlockAppAdapter(apps: List<ApplicationInfo>) :
        ArrayAdapter<ApplicationInfo>(this@AppPickerActivity, 0, apps) {

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val info = getItem(position)!!
            val pm = packageManager
            val label = pm.getApplicationLabel(info).toString()
            val icon: Drawable = try { pm.getApplicationIcon(info) } catch (_: Exception) {
                resources.getDrawable(android.R.drawable.sym_def_app_icon, theme)
            }

            val row = LinearLayout(context)
            row.orientation = LinearLayout.VERTICAL
            val pad = (12 * resources.displayMetrics.density).toInt()
            row.setPadding(pad, pad, pad, pad)
            row.setBackgroundResource(R.drawable.row_card)

            val topRow = LinearLayout(context)
            topRow.orientation = LinearLayout.HORIZONTAL
            topRow.gravity = Gravity.CENTER_VERTICAL

            val iconView = ImageView(context)
            val iconSize = (36 * resources.displayMetrics.density).toInt()
            iconView.layoutParams = LinearLayout.LayoutParams(iconSize, iconSize)
            iconView.setImageDrawable(icon)
            topRow.addView(iconView)

            val labelView = TextView(context)
            val labelParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            labelParams.marginStart = pad
            labelView.layoutParams = labelParams
            labelView.text = label
            labelView.textSize = 16f
            labelView.setTextColor(resources.getColor(R.color.premium_text, theme))
            topRow.addView(labelView)

            val blockForButton = Button(context)
            blockForButton.text = "Block for..."
            blockForButton.isAllCaps = false
            blockForButton.setTextColor(resources.getColor(R.color.premium_text, theme))
            blockForButton.setBackgroundResource(R.drawable.button_premium)
            topRow.addView(blockForButton)

            row.addView(topRow)

            val statusView = TextView(context)
            statusView.setTextColor(resources.getColor(R.color.premium_text, theme))
            statusView.textSize = 12f
            val status = statusFor(info.packageName)
            statusView.text = status
            statusView.visibility = if (status.isEmpty()) View.GONE else View.VISIBLE
            row.addView(statusView)

            val alreadyBlocked = status.isNotEmpty()
            blockForButton.isEnabled = !alreadyBlocked
            blockForButton.alpha = if (alreadyBlocked) 0.5f else 1f

            blockForButton.setOnClickListener {
                showSetTimerDialog(info.packageName, label) {
                    applyFilter(currentQuery)
                    listView.setSelection(0)
                }
            }

            return row
        }
    }

    fun goBack(view: android.view.View) { finish() }
}
