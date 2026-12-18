package com.selfblock.guardian

import android.app.Activity
import android.app.AlertDialog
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
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.security.MessageDigest

class AppLockActivity : Activity() {

    private lateinit var prefs: android.content.SharedPreferences
    private val lockedPackages = mutableSetOf<String>()
    private var allApps: List<ApplicationInfo> = emptyList()
    private lateinit var listView: ListView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_app_lock)

        prefs = getSharedPreferences("guardian_prefs", MODE_PRIVATE)
        lockedPackages.addAll(prefs.getStringSet("applock_enabled_packages", emptySet()) ?: emptySet())

        val passwordInput = findViewById<EditText>(R.id.lockPasswordInput)
        val setPasswordButton = findViewById<Button>(R.id.setPasswordButton)
        val passwordLockedText = findViewById<TextView>(R.id.passwordLockedText)
        val changePasswordButton = findViewById<Button>(R.id.changePasswordButton)
        val appsSection = findViewById<LinearLayout>(R.id.appsSection)
        val searchInput = findViewById<EditText>(R.id.lockSearchInput)
        listView = findViewById(R.id.lockAppListView)

        fun refreshPasswordState() {
            val hasPassword = prefs.getString("applock_pin_hash", null) != null
            passwordInput.visibility = if (hasPassword) View.GONE else View.VISIBLE
            setPasswordButton.visibility = if (hasPassword) View.GONE else View.VISIBLE
            passwordLockedText.visibility = if (hasPassword) View.VISIBLE else View.GONE
            changePasswordButton.visibility = if (hasPassword) View.VISIBLE else View.GONE
            appsSection.visibility = if (hasPassword) View.VISIBLE else View.GONE
        }

        setPasswordButton.setOnClickListener {
            val pin = passwordInput.text.toString()
            if (pin.length < 4) {
                Toast.makeText(this, "Use at least 4 digits", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            prefs.edit().putString("applock_pin_hash", hash(pin)).apply()
            passwordInput.text.clear()
            Toast.makeText(this, "App Lock password set.", Toast.LENGTH_SHORT).show()
            refreshPasswordState()
        }

        changePasswordButton.setOnClickListener { showChangePasswordDialog() }

        searchInput.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) { applyFilter(s?.toString() ?: "") }
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })

        allApps = loadLaunchableApps()
        listView.adapter = LockAppAdapter(allApps)

        refreshPasswordState()
    }

    private fun showChangePasswordDialog() {
        val layout = LinearLayout(this)
        layout.orientation = LinearLayout.VERTICAL
        val pad = (20 * resources.displayMetrics.density).toInt()
        layout.setPadding(pad, pad, pad, pad)

        val oldInput = EditText(this)
        oldInput.hint = "Current password"
        oldInput.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        layout.addView(oldInput)

        val newInput = EditText(this)
        newInput.hint = "New password"
        newInput.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        layout.addView(newInput)

        AlertDialog.Builder(this)
            .setTitle("Change App Lock password")
            .setView(layout)
            .setPositiveButton("Change") { _, _ ->
                val oldPin = oldInput.text.toString()
                val newPin = newInput.text.toString()
                val storedHash = prefs.getString("applock_pin_hash", null)
                if (storedHash == null || hash(oldPin) != storedHash) {
                    Toast.makeText(this, "Current password is wrong.", Toast.LENGTH_SHORT).show()
                } else if (newPin.length < 4) {
                    Toast.makeText(this, "New password must be at least 4 digits.", Toast.LENGTH_SHORT).show()
                } else {
                    prefs.edit().putString("applock_pin_hash", hash(newPin)).apply()
                    Toast.makeText(this, "Password changed.", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun applyFilter(query: String) {
        val pm = packageManager
        val filtered = if (query.isBlank()) allApps else allApps.filter {
            pm.getApplicationLabel(it).toString().contains(query, ignoreCase = true)
        }
        listView.adapter = LockAppAdapter(filtered)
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

    private fun saveLockedPackages() {
        prefs.edit().putStringSet("applock_enabled_packages", lockedPackages.toSet()).apply()
    }

    private fun hash(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private inner class LockAppAdapter(apps: List<ApplicationInfo>) :
        ArrayAdapter<ApplicationInfo>(this@AppLockActivity, 0, apps) {

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val info = getItem(position)!!
            val pm = packageManager
            val label = pm.getApplicationLabel(info).toString()
            val icon: Drawable = try { pm.getApplicationIcon(info) } catch (_: Exception) {
                resources.getDrawable(android.R.drawable.sym_def_app_icon, theme)
            }

            val row = LinearLayout(context)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            val pad = (12 * resources.displayMetrics.density).toInt()
            row.setPadding(pad, pad, pad, pad)

            val iconView = ImageView(context)
            val iconSize = (36 * resources.displayMetrics.density).toInt()
            iconView.layoutParams = LinearLayout.LayoutParams(iconSize, iconSize)
            iconView.setImageDrawable(icon)
            row.addView(iconView)

            val labelView = TextView(context)
            val labelParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            labelParams.marginStart = pad
            labelView.layoutParams = labelParams
            labelView.text = label
            labelView.setTextColor(resources.getColor(R.color.premium_text, theme))
            row.addView(labelView)

            val toggle = Switch(context)
            toggle.isChecked = lockedPackages.contains(info.packageName)
            toggle.setOnCheckedChangeListener { _, isChecked ->
                if (isChecked) lockedPackages.add(info.packageName)
                else lockedPackages.remove(info.packageName)
                saveLockedPackages()
            }
            row.addView(toggle)

            return row
        }
    }
}